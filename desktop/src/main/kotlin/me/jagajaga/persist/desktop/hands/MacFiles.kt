package me.jagajaga.persist.desktop.hands

import java.io.File
import java.io.IOException
import java.nio.file.FileSystems
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64

/** What a call came to: text for the chat, and a picture if it was one. */
data class Done(val text: String, val error: Boolean = false, val image: Picture? = null)
data class Picture(val base64: String, val mime: String)

/** Said to the chat as it is. */
class Refusal(message: String) : Exception(message)

/** Files on this Mac, for a chat. Whether it may is decided before. */
class MacFiles(private val home: File, private val access: MacAccess) {
    fun path(text: String): File = when {
        text == "~" -> home
        text.startsWith("~/") -> File(home, text.drop(2))
        text.startsWith("/") -> File(text)
        else -> File(home, text)
    }

    fun list(dir: File): Done {
        if (!dir.exists()) throw Refusal("There is no ${dir.path}.")
        if (!dir.isDirectory) throw Refusal("${dir.path} is a file, not a folder.")
        val files = dir.listFiles() ?: throw Refusal("macOS doesn't let Claude Persist open ${dir.path}. $FULL_ACCESS")
        val lines = files.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })).take(MAX_ENTRIES).map { f ->
            val at = f.lastModified().takeIf { it > 0 }?.let { DAY.format(Instant.ofEpochMilli(it)) }.orEmpty()
            if (f.isDirectory) "${f.name}/  $at" else "${f.name}  ${f.length()} bytes  $at"
        }
        val more = if (files.size > MAX_ENTRIES) "\n… and ${files.size - MAX_ENTRIES} more" else ""
        return Done("${dir.path}, ${files.size} items\n" + lines.joinToString("\n") + more)
    }

    fun read(file: File, offset: Int = 1, limit: Int = 2000): Done {
        if (!file.exists()) throw Refusal("There is no ${file.path}.")
        if (file.isDirectory) throw Refusal("${file.path} is a folder: use list.")
        if (!file.isFile) throw Refusal("${file.path} is a device, not a file: use run.")
        IMAGES[file.extension.lowercase()]?.let { mime ->
            if (file.length() > MAX_IMAGE) throw Refusal("The picture is ${file.length()} bytes, too big to look at from here: use copy_to_server.")
            return Done("${file.path}, ${file.length()} bytes", image = Picture(Base64.getEncoder().encodeToString(bytes(file)), mime))
        }
        val head = open(file).use { it.readNBytes(8000) }
        if (head.any { it == 0.toByte() }) throw Refusal("${file.path} is not text (${file.length()} bytes): use copy_to_server.")
        val out = StringBuilder()
        var line = 0
        var cut = false
        open(file).bufferedReader().useLines { lines ->
            for (l in lines) {
                line++
                if (line < offset) continue
                if (line >= offset + limit || out.length > MAX_TEXT) { cut = true; break }
                out.append(line).append('\t').append(l.take(2000)).append('\n')
            }
        }
        if (out.isEmpty()) return Done(if (line == 0) "(empty)" else "The file has $line lines.")
        if (cut) out.append("… more from line $line")
        return Done(out.toString())
    }

    fun write(file: File, content: String): Done {
        if (file.isDirectory) throw Refusal("${file.path} is a folder.")
        val was = file.exists()
        io(file) {
            file.absoluteFile.parentFile?.mkdirs()
            file.writeText(content)
        }
        return Done(if (was) "Replaced ${file.path}." else "Wrote ${file.path}.")
    }

    fun edit(file: File, old: String, new: String): Done {
        if (!file.isFile) throw Refusal("There is no file ${file.path}.")
        val text = String(bytes(file), Charsets.UTF_8)
        // Written back as text, anything that isn't would be spoiled.
        if (!text.toByteArray().contentEquals(bytes(file))) throw Refusal("${file.path} is not plain text.")
        val at = text.indexOf(old)
        if (at < 0) throw Refusal("That text is not in ${file.path}.")
        if (text.indexOf(old, at + 1) >= 0) throw Refusal("That text is in ${file.path} more than once: give more of what is around it.")
        io(file) { file.writeText(text.replaceRange(at, at + old.length, new)) }
        return Done("Changed ${file.path}.")
    }

    /**
     * By name, by text, or both. Private places are left out unless the search
     * starts in one, which was then asked about; so are folders macOS keeps shut.
     */
    fun search(dir: File, name: String?, text: String?, stopped: () -> Boolean): Done {
        if (name.isNullOrBlank() && text.isNullOrEmpty()) throw Refusal("Give a name, a text, or both.")
        if (!dir.isDirectory) throw Refusal("There is no folder ${dir.path}.")
        val matcher = name?.takeIf { it.isNotBlank() }?.let { FileSystems.getDefault().getPathMatcher("glob:" + it.lowercase()) }
        val wantsPrivate = access.isPrivate(dir)
        val found = ArrayList<String>()
        var shut = 0
        var left = 0
        Files.walkFileTree(dir.toPath(), object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(d: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (stopped()) return FileVisitResult.TERMINATE
                if (!wantsPrivate && access.isPrivate(d.toFile())) { left++; return FileVisitResult.SKIP_SUBTREE }
                if (text == null && matcher != null && d != dir.toPath() && matches(d)) hit("$d/")
                return go()
            }

            override fun visitFile(f: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (stopped()) return FileVisitResult.TERMINATE
                if (!attrs.isRegularFile || !matches(f)) return go()
                if (!wantsPrivate && access.isPrivate(f.toFile())) { left++; return go() }
                if (text.isNullOrEmpty()) hit(f.toString())
                else if (attrs.size() <= MAX_SEARCHED) runCatching {
                    Files.newBufferedReader(f, Charsets.ISO_8859_1).useLines { lines ->
                        val wanted = String(text.toByteArray(), Charsets.ISO_8859_1)
                        for ((i, l) in lines.withIndex()) {
                            if ('\u0000' in l) break
                            if (wanted in l) hit("$f:${i + 1}: " + String(l.trim().take(300).toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8))
                            if (found.size >= MAX_FOUND) break
                        }
                    }
                }.onFailure { shut++ }
                return go()
            }

            override fun visitFileFailed(f: Path, e: IOException): FileVisitResult { shut++; return go() }
            override fun postVisitDirectory(d: Path, e: IOException?) = go()
            private fun matches(p: Path) = matcher == null || matcher.matches(FileSystems.getDefault().getPath(p.fileName.toString().lowercase()))
            private fun hit(s: String) { found += s }
            private fun go() = if (found.size >= MAX_FOUND) FileVisitResult.TERMINATE else FileVisitResult.CONTINUE
        })
        val notes = listOfNotNull(
            "Stopped at $MAX_FOUND.".takeIf { found.size >= MAX_FOUND },
            "Left out $left private places (~/Library and hidden ones in the home folder).".takeIf { left > 0 },
            "$shut could not be opened.".takeIf { shut > 0 },
        )
        return Done(((if (found.isEmpty()) listOf("Nothing found.") else found) + notes).joinToString("\n"))
    }

    private fun open(f: File) = io(f) { f.inputStream() }
    private fun bytes(f: File) = io(f) { f.readBytes() }

    private fun <T> io(f: File, block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        val why = e.message.orEmpty()
        throw Refusal(if ("Operation not permitted" in why) "macOS doesn't let Claude Persist use ${f.path}. $FULL_ACCESS" else "Couldn't use ${f.path}: $why")
    }

    companion object {
        const val FULL_ACCESS = "The owner can allow it in System Settings > Privacy & Security, under Files and Folders or Full Disk Access."
        private const val MAX_ENTRIES = 500
        private const val MAX_FOUND = 200
        private const val MAX_TEXT = 60_000
        private const val MAX_IMAGE = 4L * 1024 * 1024
        private const val MAX_SEARCHED = 20L * 1024 * 1024
        private val DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
        private val IMAGES = mapOf("png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif", "webp" to "image/webp")
    }
}
