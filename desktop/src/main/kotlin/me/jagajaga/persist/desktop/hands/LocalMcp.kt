package me.jagajaga.persist.desktop.hands

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

/** An MCP server set up on this Mac: a program to start, or an address. */
data class McpEntry(
    val name: String,
    val from: String,
    val command: String? = null,
    val args: List<String> = emptyList(),
    val env: Map<String, String> = emptyMap(),
    val folder: String? = null,
    val url: String? = null,
    val headers: Map<String, String> = emptyMap(),
    /** Variables of the owner's shell it is given, by name; their values are looked up when it starts. */
    val shellEnv: List<String> = emptyList(),
    /** Headers whose value is in a variable of the owner's shell: header to variable. */
    val shellHeaders: Map<String, String> = emptyMap(),
    /** The variable holding the token it is called with. */
    val shellToken: String? = null,
    /** The only tools the owner lets assistants use, when set, and the ones never. */
    val onlyTools: Set<String>? = null,
    val neverTools: Set<String> = emptySet(),
) {
    fun offers(tool: String) = (onlyTools == null || tool in onlyTools) && tool !in neverTools
}

/** The MCP servers the owner set up for the assistants on this Mac. */
class McpConfig(private val home: File) {
    fun servers(): List<McpEntry> = (SOURCES.flatMap { (from, path, key) -> read(File(home, path), from, key) } + codexServers(File(home, ".codex/config.toml"))).distinctBy { it.name }

    private fun read(file: File, from: String, key: String): List<McpEntry> {
        val root = runCatching { JSON.parseToJsonElement(file.readText()) as JsonObject }.getOrNull() ?: return emptyList()
        return (root[key] as? JsonObject).orEmpty().mapNotNull { (name, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            if ((o["disabled"] as? JsonPrimitive)?.contentOrNull == "true") return@mapNotNull null
            val entry = McpEntry(name, from, o.str("command"), (o["args"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }, o.map("env"), o.str("cwd"), o.str("url"), o.map("headers"))
            entry.takeIf { it.command != null || it.url != null }
        }
    }

    private fun JsonObject.map(key: String) = (this[key] as? JsonObject).orEmpty().mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }.toMap()

    companion object {
        /** VS Code allows comments and trailing commas in its file. */
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        private val JSON = Json { allowComments = true; allowTrailingComma = true }

        private val SOURCES = listOf(
            Triple("Claude Code", ".claude.json", "mcpServers"),
            Triple("Claude", "Library/Application Support/Claude/claude_desktop_config.json", "mcpServers"),
            Triple("Cursor", ".cursor/mcp.json", "mcpServers"),
            Triple("VS Code", "Library/Application Support/Code/User/mcp.json", "servers"),
        )
    }
}

/** One open MCP server. */
interface McpLink {
    val alive: Boolean
    fun request(method: String, params: JsonObject, stopped: () -> Boolean = { false }): JsonObject
    fun close()
}

/**
 * The MCP servers of this Mac, for every chat: started at first use and kept,
 * as a device such as a car's diagnostic cable has room for one program.
 */
class LocalMcp(private val config: McpConfig, private val open: (McpEntry) -> McpLink = ::openMcp) {
    private val links = HashMap<String, Pair<McpEntry, McpLink>>()

    fun list(): Done {
        val servers = config.servers()
        if (servers.isEmpty()) return Done("No MCP servers are set up on this Mac (looked in Claude Code, Claude, Cursor, VS Code and Codex).")
        return Done(servers.joinToString("\n", "MCP servers on this Mac:\n") { "- ${it.name} (set up in ${it.from})" })
    }

    fun tools(name: String): Done {
        val (entry, link) = link(name)
        val tools = ArrayList<JsonElement>()
        var cursor: String? = null
        do {
            val page = link.request("tools/list", buildJsonObject { cursor?.let { put("cursor", it) } })
            tools += (page["tools"] as? JsonArray).orEmpty()
            cursor = page.str("nextCursor")
        } while (cursor != null && tools.size < 500)
        tools.removeAll { t -> (t as? JsonObject)?.str("name")?.let(entry::offers) != true }
        if (tools.isEmpty()) return Done("$name has no tools.")
        return Done(
            tools.filterIsInstance<JsonObject>().joinToString("\n") { t ->
                "- ${t.str("name")}: ${t.str("description").orEmpty().take(1500)}\n  takes ${t["inputSchema"] ?: "{}"}"
            },
        )
    }

    fun call(name: String, tool: String, arguments: JsonObject, stopped: () -> Boolean): Done {
        val (entry, link) = link(name)
        if (!entry.offers(tool)) throw Refusal("The owner switched off \"$tool\" of $name in ${entry.from}.")
        val r = link.request("tools/call", buildJsonObject { put("name", tool); put("arguments", arguments) }, stopped)
        val content = (r["content"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        val text = content.mapNotNull { c ->
            when (c.str("type")) {
                "text" -> c.str("text")
                "image" -> null
                else -> c.toString()
            }
        }.joinToString("\n").ifEmpty { r["structuredContent"]?.toString().orEmpty() }
        val image = content.firstOrNull { it.str("type") == "image" }?.let { c -> Picture(c.str("data") ?: return@let null, c.str("mimeType") ?: "image/png") }
        val capped = Captured(40_000, 40_000).apply { add(text) }.text()
        return Done(capped, error = (r["isError"] as? JsonPrimitive)?.contentOrNull == "true", image = image)
    }

    @Synchronized
    fun closeAll() {
        links.values.forEach { it.second.close() }
        links.clear()
    }

    @Synchronized
    private fun link(name: String): Pair<McpEntry, McpLink> {
        val entry = config.servers().firstOrNull { it.name == name } ?: throw Refusal("No MCP server \"$name\" is set up on this Mac. See mcp_tools.")
        links[name]?.let { (was, link) ->
            if (link.alive && was == entry) return entry to link
            link.close()
            links -= name
        }
        val link = open(entry)
        try {
            link.request("initialize", buildJsonObject {
                put("protocolVersion", "2025-06-18")
                put("capabilities", JsonObject(emptyMap()))
                put("clientInfo", buildJsonObject { put("name", "Claude Persist"); put("version", "1") })
            })
            (link as? Notifies)?.notify("notifications/initialized")
        } catch (e: Exception) {
            link.close()
            throw e
        }
        links[name] = entry to link
        return entry to link
    }
}

interface Notifies { fun notify(method: String) }

private fun openMcp(e: McpEntry): McpLink = e.withShell(::shellVariables).let { if (it.command != null) StdioMcp(it) else HttpMcp(it) }

private fun message(id: Int?, method: String, params: JsonObject) = buildJsonObject {
    put("jsonrpc", "2.0")
    if (id != null) put("id", id)
    put("method", method)
    if (id != null || params.isNotEmpty()) put("params", params)
}

private fun answer(m: JsonObject): JsonObject {
    (m["error"] as? JsonObject)?.let { throw Refusal("The MCP server answered: ${it.str("message") ?: it}") }
    return m["result"] as? JsonObject ?: JsonObject(emptyMap())
}

private const val CALL_MS = 10 * 60_000L

/** A server that is a program, spoken to by lines on its input and output. */
class StdioMcp(private val entry: McpEntry) : McpLink, Notifies {
    private val waiting = ConcurrentHashMap<Int, CompletableFuture<JsonObject>>()
    private val ids = AtomicInteger(1)
    private val errors = Captured(2000, 4000)
    private val process: Process

    init {
        val b = ProcessBuilder(listOf("/usr/bin/env", entry.command!!) + entry.args)
        val home = System.getProperty("user.home")
        b.directory(File(entry.folder?.replaceFirst(Regex("^~(?=/|$)"), Regex.escapeReplacement(home)) ?: home))
        b.environment().keys.removeIf { it.startsWith("CLAUDE_PERSIST_") }
        b.environment()["PATH"] = System.getenv("PATH").orEmpty() + ":" + MacRun.MORE_PATH.replace("\$HOME", home)
        b.environment().putAll(entry.env)
        process = try { b.start() } catch (e: java.io.IOException) { throw Refusal("${entry.name} did not start: ${e.message}") }
        thread {
            process.inputStream.bufferedReader().forEachLine { line ->
                runCatching { Json.parseToJsonElement(line) as? JsonObject }.getOrNull()?.let(::received)
            }
            // It ended: nobody is left waiting for it.
            val why = Refusal("${entry.name} stopped." + errors.text().trim().takeIf { it.isNotEmpty() }?.let { "\n$it" }.orEmpty())
            waiting.values.forEach { it.completeExceptionally(why) }
        }
        thread { process.errorStream.bufferedReader().forEachLine { errors.add(it + "\n") } }
    }

    private fun thread(run: () -> Unit) = Thread({ runCatching(run) }, "mcp-${entry.name}").apply { isDaemon = true; start() }

    private fun received(m: JsonObject) {
        val id = m["id"]
        if (m["method"] == null) {
            (id as? JsonPrimitive)?.intOrNull?.let { waiting.remove(it) }?.complete(m)
        } else if (id != null) {
            // It asks something of us: only whether we are there has an answer.
            val ping = m.str("method") == "ping"
            write(buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", id)
                if (ping) put("result", JsonObject(emptyMap()))
                else put("error", buildJsonObject { put("code", -32601); put("message", "Not supported here") })
            })
        }
    }

    @Synchronized
    private fun write(m: JsonObject) {
        try {
            process.outputStream.write((m.toString() + "\n").toByteArray())
            process.outputStream.flush()
        } catch (e: java.io.IOException) {
            throw Refusal("${entry.name} stopped." + errors.text().trim().takeIf { it.isNotEmpty() }?.let { "\n$it" }.orEmpty())
        }
    }

    override val alive get() = process.isAlive

    override fun notify(method: String) = write(message(null, method, JsonObject(emptyMap())))

    override fun request(method: String, params: JsonObject, stopped: () -> Boolean): JsonObject {
        val id = ids.getAndIncrement()
        val f = CompletableFuture<JsonObject>()
        waiting[id] = f
        write(message(id, method, params))
        if (!alive) f.completeExceptionally(Refusal("${entry.name} stopped."))
        val until = System.currentTimeMillis() + if (method == "tools/call") CALL_MS else 60_000L
        try {
            while (true) {
                try {
                    return answer(f.get(200, TimeUnit.MILLISECONDS))
                } catch (_: TimeoutException) {
                    val late = System.currentTimeMillis() > until
                    if (!late && !stopped()) continue
                    runCatching { write(message(null, "notifications/cancelled", buildJsonObject { put("requestId", id) })) }
                    throw Refusal(if (late) "${entry.name} did not answer in time." else "Stopped.")
                } catch (e: ExecutionException) {
                    throw e.cause ?: e
                }
            }
        } finally {
            waiting -= id
        }
    }

    override fun close() {
        val all = process.descendants().toList() + process.toHandle()
        runCatching { process.outputStream.close() }
        all.forEach { it.destroy() }
    }
}

/** A server at an address on this Mac or its network. */
class HttpMcp(private val entry: McpEntry) : McpLink, Notifies {
    private val http = OkHttpClient.Builder().readTimeout(CALL_MS, TimeUnit.MILLISECONDS).build()
    private val ids = AtomicInteger(1)
    @Volatile private var session: String? = null
    override val alive = true

    override fun notify(method: String) { post(message(null, method, JsonObject(emptyMap())), null) { false } }

    override fun request(method: String, params: JsonObject, stopped: () -> Boolean): JsonObject {
        val id = ids.getAndIncrement()
        return answer(post(message(id, method, params), id, stopped) ?: throw Refusal("${entry.name} gave no answer."))
    }

    private fun post(body: JsonObject, id: Int?, stopped: () -> Boolean): JsonObject? {
        val request = try { Request.Builder().url(entry.url!!) } catch (e: IllegalArgumentException) { throw Refusal("${entry.name} has a bad address.") }
        entry.headers.forEach { (k, v) -> request.header(k, v) }
        request.header("Accept", "application/json, text/event-stream")
        session?.let { request.header("Mcp-Session-Id", it) }
        request.post(body.toString().toRequestBody("application/json".toMediaType()))
        val call = http.newCall(request.build())
        val watch = java.util.Timer("mcp-stop", true)
        watch.schedule(object : java.util.TimerTask() { override fun run() { if (stopped()) call.cancel() } }, 200, 200)
        try {
            call.execute().use { r ->
                r.header("Mcp-Session-Id")?.let { session = it }
                if (!r.isSuccessful) throw Refusal("${entry.name} answered ${r.code}" + if (r.code == 401) ": it wants a sign-in, which can't be done from here." else ".")
                if (id == null) return null
                val source = r.body!!.source()
                fun mine(text: String) = (runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject)?.takeIf { it["method"] == null && (it["id"] as? JsonPrimitive)?.intOrNull == id }
                if ("event-stream" !in r.header("Content-Type").orEmpty()) return mine(source.readUtf8())
                val data = StringBuilder()
                while (true) {
                    val line = source.readUtf8Line() ?: return mine(data.toString())
                    if (line.startsWith("data:")) data.append(line.removePrefix("data:").trimStart())
                    else if (line.isEmpty()) { mine(data.toString())?.let { return it }; data.clear() }
                }
                @Suppress("UNREACHABLE_CODE") return null
            }
        } catch (e: java.io.IOException) {
            throw Refusal(if (stopped()) "Stopped." else "Couldn't reach ${entry.name}: ${e.message}")
        } finally {
            watch.cancel()
        }
    }

    override fun close() = Unit
}

internal fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
