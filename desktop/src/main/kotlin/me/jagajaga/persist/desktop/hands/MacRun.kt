package me.jagajaga.persist.desktop.hands

import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/** What a command printed: all of it while short, its beginning and end once long. */
class Captured(private val head: Int = 10_000, private val tail: Int = 20_000) {
    private val first = StringBuilder()
    private val last = StringBuilder()
    private var dropped = 0L

    @Synchronized
    fun add(text: String) {
        val room = (head - first.length).coerceIn(0, text.length)
        first.append(text, 0, room)
        last.append(text, room, text.length)
        val over = last.length - tail
        if (over > 0) {
            last.delete(0, over)
            dropped += over
        }
    }

    @Synchronized
    fun text(): String = if (dropped == 0L) "$first$last" else "$first\n… $dropped characters left out …\n$last"
}

/** One command on this Mac, with everything it starts. */
class MacRun(line: String, folder: File, keepInput: Boolean) {
    val output = Captured()
    private val process: Process
    private val reader: Thread

    init {
        if (!folder.isDirectory) throw Refusal("There is no folder ${folder.path}.")
        val builder = ProcessBuilder(SHELL, "-lc", "export PATH=\"\$PATH:$MORE_PATH\"\neval \"\$1\"", "zsh", line).directory(folder).redirectErrorStream(true)
        builder.environment().keys.removeIf { it.startsWith("CLAUDE_PERSIST_") }
        if (!keepInput) builder.redirectInput(File("/dev/null"))
        process = builder.start()
        reader = Thread({
            runCatching {
                process.inputStream.reader().use { r ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val n = r.read(buffer)
                        if (n < 0) break
                        output.add(String(buffer, 0, n))
                    }
                }
            }
        }, "mac-run").apply { isDaemon = true; start() }
    }

    private val input: OutputStream? = if (keepInput) process.outputStream else null

    fun send(text: String) {
        val to = input ?: throw Refusal("That command was not started with input: true.")
        runCatching {
            to.write(text.toByteArray())
            to.flush()
        }.onFailure { throw Refusal("The command no longer takes input.") }
    }

    /** Its exit code, or null while it still runs after [ms]. */
    fun waitFor(ms: Long): Int? {
        if (!process.waitFor(ms, TimeUnit.MILLISECONDS)) return null
        // Something it left running may hold the output open: what is here by now is what it said.
        reader.join(1000)
        return process.exitValue()
    }

    /** It and everything it started: asked to end, then made to. */
    fun kill() {
        val all = process.descendants().toList() + process.toHandle()
        all.forEach { it.destroy() }
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (all.any { it.isAlive } && System.nanoTime() < until) Thread.sleep(50)
        all.forEach { if (it.isAlive) it.destroyForcibly() }
    }

    companion object {
        /** An app opened from Finder has a bare PATH; these are where people's tools are. */
        const val MORE_PATH = "/opt/homebrew/bin:/opt/homebrew/sbin:/usr/local/bin:\$HOME/.local/bin:\$HOME/.cargo/bin:\$HOME/Library/Android/sdk/platform-tools"
        private val SHELL = listOf("/bin/zsh", "/bin/bash").first { File(it).canExecute() }
    }
}
