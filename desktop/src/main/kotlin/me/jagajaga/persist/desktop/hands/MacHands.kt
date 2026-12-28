package me.jagajaga.persist.desktop.hands

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import me.jagajaga.persist.net.GatewayException
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** What the Mac's side needs of the connection to the server. */
interface Line {
    val connected: SharedFlow<Unit>
    val pushes: SharedFlow<JsonObject>
    suspend fun request(op: String, params: Map<String, JsonElement>, waitMs: Long = 30_000): JsonElement?
    /** Send a file of this Mac to the server, for [chat]; answers where it is there. */
    suspend fun upload(chat: String, file: File, onProgress: (Long) -> Unit): String
    suspend fun download(serverPath: String, target: File, onProgress: (Long, Long) -> Unit)
}

/** A question on the screen: may this chat do this? */
data class Asking(
    val callId: String,
    val chat: String,
    val title: String,
    /** "run a command", "change a file"… */
    val what: String,
    /** The command, path or call itself, in full. */
    val detail: String,
    /** Why, in the chat's words. */
    val why: String?,
    val offers: List<Grant>,
)

/** A chat that was let in, or is doing something now. */
data class UsingChat(val chat: String, val title: String, val grants: Set<Grant>, val doing: List<String>)

sealed interface Answer {
    data object No : Answer
    /** Yes, this once, and with [grant] from now on. */
    data class Yes(val grant: Grant? = null) : Answer
}

/**
 * This Mac, used by the chats on the server: its files, its commands and the
 * devices plugged into it, its MCP servers. The server passes on what a chat
 * asks for; everything is decided and done here.
 */
class MacHands(
    private val scope: CoroutineScope,
    private val line: Line,
    home: File,
    private val log: File,
    private val cache: File,
    private val name: String,
    private val os: String,
    private val version: String,
    on: Boolean,
    private val remember: (Boolean) -> Unit,
    /** Someone may be looking elsewhere: a word that there is a question. */
    private val announce: (Asking) -> Unit = {},
) {
    private val run = UUID.randomUUID().toString()
    private val access = MacAccess(home)
    private val files = MacFiles(home, access)
    private val mcp = LocalMcp(McpConfig(home))

    private class Call(val id: String, val chat: String, val title: String, val tool: String) {
        var job: Job? = null
        @Volatile var command: MacRun? = null
        @Volatile var line: String? = null
        @Volatile var stopped = false
        @Volatile var doing: String? = null
    }

    /** Every call this app run was given, so that none is done twice; the finished ones by id alone. */
    private val calls = ConcurrentHashMap<String, Call>()
    private val seen = ConcurrentHashMap.newKeySet<String>()
    private val titles = ConcurrentHashMap<String, String>()
    private val answers = ConcurrentHashMap<String, CompletableDeferred<Answer>>()

    private val _on = MutableStateFlow(on)
    val on: StateFlow<Boolean> = _on

    /** The server is too old to know a Mac can be used. */
    private val _unsupported = MutableStateFlow(false)
    val unsupported: StateFlow<Boolean> = _unsupported

    private val _asking = MutableStateFlow<List<Asking>>(emptyList())
    /** Questions waiting, oldest first; the first is the one shown. */
    val asking: StateFlow<List<Asking>> = _asking

    private val _using = MutableStateFlow<List<UsingChat>>(emptyList())
    val using: StateFlow<List<UsingChat>> = _using

    /** Before the connection opens, so that its first word is not missed. */
    fun start() {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { line.connected.collect { if (_on.value) scope.launch { hello() } } }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            line.pushes.collect { m ->
                when (m.str("kind")) {
                    "mac_call" -> received(m)
                    "mac_cancel" -> m.str("callId")?.let { calls[it] }?.let(::stop)
                }
            }
        }
    }

    fun turn(on: Boolean) {
        if (_on.value == on) return
        _on.value = on
        remember(on)
        if (on) scope.launch { hello() }
        else {
            stopAll()
            scope.launch { runCatching { line.request("macBye", emptyMap()) } }
        }
    }

    private suspend fun hello() {
        val before = calls.keys.toSet()
        val answer = try {
            line.request("macHello", mapOf("run" to str(run), "name" to str(name), "os" to str(os), "version" to str(version)))
        } catch (e: GatewayException) {
            _unsupported.value = true
            return
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return // the next connect says it again
        }
        _unsupported.value = false
        // Switched off while that was on its way.
        if (!_on.value) {
            runCatching { line.request("macBye", emptyMap()) }
            return
        }
        // What the server no longer waits for must not go on by itself.
        val open = ((answer as? JsonObject)?.get("calls") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()
        calls.values.filter { it.id in before && it.id !in open }.forEach(::stop)
    }

    private fun received(m: JsonObject) {
        val id = m.str("callId") ?: return
        if (!_on.value || !seen.add(id)) return
        val call = Call(id, m.str("sessionId") ?: return, MacAccess.plain(m.str("title") ?: "A chat").replace('\n', ' ').take(80), m.str("tool") ?: return)
        titles[call.chat] = call.title
        calls[id] = call
        call.job = scope.launch(Dispatchers.IO) {
            val done = try {
                work(call, m["args"] as? JsonObject ?: JsonObject(emptyMap()))
            } catch (e: Refusal) {
                Done(e.message!!, error = true)
            } catch (e: CancellationException) {
                Done("Stopped.", error = true)
            } catch (e: Exception) {
                Done("That failed on the Mac: ${e.message ?: e.javaClass.simpleName}", error = true)
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                note(call, if (done.error) "failed: ${done.text.lineSequence().first().take(120)}" else "done")
                calls -= id
                lastProgress -= id
                shown()
                deliver(id, done)
            }
        }
    }

    /** Until the server has it, or has forgotten the call. */
    private suspend fun deliver(id: String, done: Done) {
        val params = buildMap {
            put("callId", str(id))
            put("text", str(done.text))
            if (done.error) put("isError", JsonPrimitive(true))
            done.image?.let { put("image", buildJsonObject { put("data", it.base64); put("mimeType", it.mime) }) }
        }
        val until = System.currentTimeMillis() + 10 * 60_000
        while (System.currentTimeMillis() < until) {
            try {
                line.request("macResult", params, waitMs = 60_000)
                return
            } catch (e: GatewayException) {
                return
            } catch (e: Exception) {
                delay(1000)
            }
        }
    }

    private suspend fun work(call: Call, args: JsonObject): Done {
        fun text(key: String) = args.str(key) ?: throw Refusal("\"$key\" is missing.")
        fun path(key: String = "path") = files.path(text(key))
        val stopped = { call.stopped }
        return when (call.tool) {
            "devices" -> { may(call, Wish.Look(null), "see what is plugged in", "USB devices, serial ports and drives"); MacDevices.describe(name, os) }
            "list" -> path().let { p -> may(call, Wish.Look(p), "look in a folder", p.path); files.list(p) }
            "read" -> path().let { p -> may(call, Wish.Look(p), "read a file", p.path); files.read(p, args.int("offset") ?: 1, args.int("limit") ?: 2000) }
            "search" -> path().let { p ->
                val wanted = listOfNotNull(args.str("name")?.let { "named $it" }, args.str("text")?.let { "with the text “$it”" }).joinToString(" ")
                may(call, Wish.Look(p), "search a folder", "${p.path}\nfor files $wanted")
                files.search(p, args.str("name"), args.str("text"), stopped)
            }
            "write" -> path().let { p ->
                val content = text("content")
                may(call, Wish.Change(p), if (p.exists()) "replace a file" else "write a file", "${p.path}\n\n$content")
                files.write(p, content)
            }
            "edit" -> path().let { p ->
                may(call, Wish.Change(p), "change a file", "${p.path}\n\nTake out:\n${text("old_text")}\n\nPut in:\n${text("new_text")}")
                files.edit(p, text("old_text"), text("new_text"))
            }
            "run" -> command(call, text("command"), args.str("folder")?.let(files::path) ?: files.path("~"), (args.int("timeout_seconds") ?: 600).coerceIn(1, 86_400), args.bool("input"), args.str("why"))
            "send" -> {
                val to = calls[text("id")]?.takeIf { it.chat == call.chat && it.command != null } ?: throw Refusal("No command with that id is running in this chat.")
                may(call, Wish.Input(to.id), "type into a command", "${text("text").trimEnd('\n')}\n\ninto: ${to.line}")
                to.command!!.send(text("text"))
                Done("Sent. Call \"wait\" with id ${to.id} to see what it answers.")
            }
            "mcp_tools" -> {
                val server = args.str("server")
                if (server == null) {
                    may(call, Wish.Look(null), "see this Mac's MCP servers", "Their names only")
                    mcp.list()
                } else {
                    // Asking a server what it can do starts it, and it is a program like any other.
                    may(call, Wish.McpCall(server), "start an MCP server", "$server\n\nand see which tools it has")
                    mcp.tools(server)
                }
            }
            "mcp_call" -> {
                val given = args["arguments"] as? JsonObject ?: JsonObject(emptyMap())
                may(call, Wish.McpCall(text("server")), "use an MCP server", "${text("server")}: ${text("tool")}\n\n${given.entries.joinToString("\n") { (k, v) -> "$k: ${(v as? JsonPrimitive)?.contentOrNull ?: v}" }}")
                mcp.call(text("server"), text("tool"), given, stopped)
            }
            "copy_to_server" -> path().let { p ->
                may(call, Wish.Look(p), "copy a file to the server", p.path)
                if (!p.isFile) throw Refusal("There is no file ${p.path}.")
                val there = line.upload(call.chat, p) { progress(call, "Copied $it of ${p.length()} bytes") }
                Done("Copied to $there on the server.")
            }
            "copy_to_mac" -> path().let { p ->
                val from = text("server_path")
                may(call, Wish.Change(p), if (p.exists()) "replace a file" else "put a file on this Mac", "${p.path}\n\nfrom the server: $from")
                if (p.isDirectory) throw Refusal("${p.path} is a folder: give the file's full path.")
                val part = File(cache, "mac-${call.id}")
                try {
                    line.download(from, part) { done, all -> progress(call, "Copied $done of $all bytes") }
                    p.absoluteFile.parentFile?.mkdirs()
                    java.nio.file.Files.move(part.toPath(), p.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                } finally {
                    part.delete()
                }
                Done("Copied to ${p.path}, ${p.length()} bytes.")
            }
            else -> throw Refusal("This version of the Mac app can't do \"${call.tool}\". The owner can update it.")
        }
    }

    private suspend fun command(call: Call, text: String, folder: File, seconds: Int, input: Boolean, why: String?): Done {
        may(call, Wish.Command(text, folder), "run a command", text + if (folder == files.path("~")) "" else "\n\nin ${folder.path}", why)
        val run = MacRun(text, folder, input)
        call.line = MacAccess.plain(text).lineSequence().first().take(200)
        call.command = run
        shown()
        val until = System.currentTimeMillis() + seconds * 1000L
        var told = ""
        progress(call, "")
        try {
            while (true) {
                run.waitFor(700)?.let { code ->
                    val out = run.output.text()
                    val shut = if ("Operation not permitted" in out) "\n(macOS kept it out of something. ${MacFiles.FULL_ACCESS})" else ""
                    return Done("Exit code $code.\n${out.ifEmpty { "(no output)" }}$shut", error = code != 0)
                }
                if (call.stopped) throw Refusal("Stopped on the Mac or by the chat.\n${run.output.text()}")
                if (System.currentTimeMillis() > until) throw Refusal("Ended after $seconds seconds, as asked.\n${run.output.text()}")
                val now = run.output.text()
                if (now != told) {
                    told = now
                    progress(call, now)
                }
            }
        } finally {
            run.kill()
        }
    }

    /** Returns when the owner allows it, by an earlier word or now. */
    private suspend fun may(call: Call, wish: Wish, what: String, detail: String, why: String? = null) {
        val shownDetail = MacAccess.plain(detail)
        call.doing = shownDetail.lineSequence().first().take(120)
        if (access.allowed(call.chat, wish)) {
            note(call, "allowed before: $what: ${call.doing}")
            shown()
            return
        }
        val question = Asking(call.id, call.chat, call.title, what, shownDetail, why?.let(MacAccess::plain)?.replace('\n', ' ')?.take(300)?.ifBlank { null }, access.offers(wish))
        val answer = CompletableDeferred<Answer>()
        answers[call.id] = answer
        _asking.update { it + question }
        announce(question)
        scope.launch { runCatching { line.request("macProgress", mapOf("callId" to str(call.id), "state" to str("asking"))) } }
        val said = try {
            // A stop from the chat or the owner takes the question away.
            if (call.stopped || !_on.value) Answer.No else answer.await()
        } finally {
            answers -= call.id
            _asking.update { list -> list.filter { it.callId != call.id } }
        }
        if (call.stopped) throw Refusal("Stopped.")
        when (said) {
            Answer.No -> {
                note(call, "refused: $what: ${call.doing}")
                throw Refusal("The owner said no on the Mac.")
            }
            is Answer.Yes -> {
                said.grant?.takeIf { it in question.offers }?.let { access.give(call.chat, it) }
                note(call, "allowed: $what: ${call.doing}")
                shown()
                // One word can answer the questions already behind it.
                if (said.grant != null) recheck()
            }
        }
    }

    private fun recheck() {
        for (q in _asking.value) {
            val everything = Grant.Everything in access.of(q.chat)
            if (everything || q.offers.any { it in access.of(q.chat) }) answers[q.callId]?.complete(Answer.Yes())
        }
    }

    fun answer(callId: String, answer: Answer) {
        answers[callId]?.complete(answer)
    }

    /** End what a chat is doing and take back what it was allowed. */
    fun stopChat(chat: String) {
        access.revoke(chat)
        calls.values.filter { it.chat == chat }.forEach(::stop)
        shown()
    }

    /** Every chat out, everything they started ended. */
    fun stopAll() {
        access.revokeAll()
        calls.values.forEach(::stop)
        scope.launch(Dispatchers.IO) { mcp.closeAll() }
        shown()
    }

    /** The app is closing: nothing it started stays behind. */
    fun close() {
        calls.values.forEach { it.command?.kill() }
        mcp.closeAll()
    }

    private fun stop(call: Call) {
        call.stopped = true
        answers[call.id]?.complete(Answer.No)
        // A command and an MCP call see the flag; a copy is cut off.
        if (call.tool.startsWith("copy_")) call.job?.cancel()
    }

    private val lastProgress = ConcurrentHashMap<String, Long>()

    private fun progress(call: Call, output: String) {
        val now = System.currentTimeMillis()
        if (now - (lastProgress[call.id] ?: 0) < 500 && output.isNotEmpty()) return
        lastProgress[call.id] = now
        scope.launch { runCatching { line.request("macProgress", mapOf("callId" to str(call.id), "state" to str("running"), "output" to str(output)), waitMs = 5000) } }
    }

    private fun shown() {
        val doing = calls.values.filter { it.doing != null }.groupBy { it.chat }
        _using.value = (access.chats() + doing.keys).map { chat ->
            UsingChat(chat, titles[chat] ?: "A chat", access.of(chat), doing[chat].orEmpty().mapNotNull { it.doing })
        }.sortedBy { it.title }
    }

    /** What was done, when and for whom, for the owner to read. */
    @Synchronized
    private fun note(call: Call, what: String) {
        runCatching {
            log.parentFile?.mkdirs()
            if (log.length() > MAX_LOG) log.renameTo(File(log.path + ".old").also { it.delete() })
            val new = !log.exists()
            log.appendText("${LocalDateTime.now().format(TIME)}  ${call.title}  ${call.tool}  ${what.replace('\n', ' ')}\n")
            if (new) runCatching { java.nio.file.Files.setPosixFilePermissions(log.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")) }
        }
    }

    private fun str(s: String) = JsonPrimitive(s)
    private fun JsonObject.int(key: String) = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.bool(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull == true

    private companion object {
        const val MAX_LOG = 1_000_000L
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}
