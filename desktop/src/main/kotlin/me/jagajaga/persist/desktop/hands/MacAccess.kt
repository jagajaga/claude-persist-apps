package me.jagajaga.persist.desktop.hands

import java.io.File

/** Something a chat wants of this Mac, as far as permission goes. */
sealed interface Wish {
    /** Looking: a folder, a file, a search, what is plugged in. [path] null when it is about no file. */
    data class Look(val path: File?) : Wish
    data class Change(val path: File) : Wish
    /** [folder] is where it runs; null for the home folder. */
    data class Command(val line: String, val folder: File? = null) : Wish
    /** Typing into a command already running. */
    data class Input(val callId: String) : Wish
    data class McpCall(val server: String) : Wish
}

/** What the owner can let a chat do from now on, beside this once. */
sealed interface Grant {
    data object Look : Grant
    data object Changes : Grant
    data class Program(val name: String) : Grant
    data class Input(val callId: String) : Grant
    data class McpServer(val name: String) : Grant
    data object Everything : Grant
}

/**
 * What each chat may do on this Mac. Kept in memory alone: quitting the app
 * takes it all back. Decided here, on the Mac, whatever the server says.
 */
class MacAccess(private val home: File) {
    private val grants = HashMap<String, MutableSet<Grant>>()

    @Synchronized
    fun of(chat: String): Set<Grant> = grants[chat]?.toSet().orEmpty()

    @Synchronized
    fun chats(): Set<String> = grants.keys.toSet()

    @Synchronized
    fun give(chat: String, grant: Grant) {
        grants.getOrPut(chat) { HashSet() } += grant
    }

    @Synchronized
    fun revoke(chat: String) {
        grants -= chat
    }

    @Synchronized
    fun revokeAll() = grants.clear()

    /** Whether [chat] may do it without asking. */
    fun allowed(chat: String, wish: Wish): Boolean {
        val has = of(chat)
        if (Grant.Everything in has) return true
        return when (wish) {
            is Wish.Look -> Grant.Look in has && (wish.path == null || !isPrivate(wish.path))
            is Wish.Change -> Grant.Changes in has && !isPrivate(wish.path) && !isHidden(wish.path)
            is Wish.Command -> alone(wish)?.let { Grant.Program(it) in has } == true
            is Wish.Input -> Grant.Input(wish.callId) in has
            is Wish.McpCall -> Grant.McpServer(wish.server) in has
        }
    }

    /** What can be offered beyond "once" for this, narrowest first. A grant that would not cover it is not offered. */
    fun offers(wish: Wish): List<Grant> = when (wish) {
        is Wish.Look -> if (wish.path == null || !isPrivate(wish.path)) listOf(Grant.Look) else emptyList()
        is Wish.Change -> if (!isPrivate(wish.path) && !isHidden(wish.path)) listOf(Grant.Changes) else emptyList()
        is Wish.Command -> listOfNotNull(alone(wish)?.let(Grant::Program), Grant.Everything)
        is Wish.Input -> listOf(Grant.Input(wish.callId), Grant.Everything)
        is Wish.McpCall -> listOf(Grant.McpServer(wish.server), Grant.Everything)
    }

    /** The program a command runs, unless it is one that must be asked about each time. */
    private fun alone(wish: Wish.Command): String? = program(wish.line)?.takeIf { !namesPrivate(wish.line, wish.folder ?: home) }

    /**
     * Whether a command names a private place, or could: "always allow cat"
     * is not a way round being asked about keys. A pattern can stand for
     * anything, so it counts as one.
     */
    private fun namesPrivate(line: String, folder: File): Boolean {
        if (isPrivate(folder)) return true
        return line.trim().split(Regex("\\s+")).drop(1).map { it.replace("\"", "").replace("'", "") }.any { word ->
            word.any { it in "*?[" } || (word.split('=', ':', ',') + word + word.substring(word.indexOf('/').coerceAtLeast(0))).any { p ->
                when {
                    p.isEmpty() -> false
                    p == "~" || p.startsWith("~/") -> isPrivate(File(home, p.drop(1)))
                    p.startsWith("~") -> true
                    p.startsWith("/") -> isPrivate(File(p))
                    else -> isPrivate(File(folder, p))
                }
            }
        }
    }

    /**
     * Where logins, keys and what starts by itself live: ~/Library and every
     * hidden thing right in the home folder. iCloud Drive and other cloud
     * folders are in ~/Library too, but hold the owner's documents.
     */
    fun isPrivate(path: File): Boolean {
        val parts = parts(real(path))
        val base = parts(real(home))
        if (parts.size <= base.size || !parts.zip(base).all { (a, b) -> a.equals(b, ignoreCase = true) }) return false
        val inside = parts.drop(base.size)
        if (inside[0].startsWith(".")) return true
        if (!inside[0].equals("Library", ignoreCase = true)) return false
        return inside.getOrNull(1)?.lowercase() !in setOf("mobile documents", "cloudstorage")
    }

    /** In or under something hidden: a repository's hooks, an editor's tasks, which run by themselves. */
    fun isHidden(path: File): Boolean = parts(real(path)).any { it.startsWith(".") }

    private fun parts(f: File) = f.path.split('/').filter { it.isNotEmpty() }

    companion object {
        /** The file a path leads to, links followed, also for one that doesn't exist yet. */
        fun real(path: File): File {
            var there: File? = path.absoluteFile.normalize()
            val rest = ArrayDeque<String>()
            while (there != null && !java.nio.file.Files.exists(there.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                rest.addFirst(there.name)
                there = there.parentFile
            }
            val base = there?.let { runCatching { it.canonicalFile }.getOrDefault(it) } ?: return path.absoluteFile.normalize()
            return rest.fold(base) { at, name -> File(at, name) }
        }

        /** Programs that run whatever they are handed, or go through whole folders: "always allow python3" would be everything, unsaid. */
        private val RUNNERS = setOf(
            "sh", "bash", "zsh", "dash", "ksh", "fish", "csh", "tcsh", "env", "sudo", "su", "doas", "command", "exec", "eval", "builtin", "source", ".",
            "python", "perl", "ruby", "node", "deno", "bun", "php", "lua", "tclsh", "awk", "gawk", "sed", "osascript", "swift", "java",
            "xargs", "find", "nohup", "time", "nice", "timeout", "caffeinate", "script", "expect", "ssh", "open", "launchctl", "crontab",
            "npx", "npm", "yarn", "pnpm", "uv", "uvx", "pipx", "make", "arch", "stdbuf", "setsid", "tee", "git", "vim", "vi", "nano", "ed",
            "pip", "brew", "cp", "mv", "rm", "dd", "ln", "install", "rsync", "tar", "curl", "wget",
            "scp", "ditto", "zip", "grep", "egrep", "fgrep", "rg", "ag", "security", "defaults", "sqlite",
        )

        /**
         * The program a line runs, when it runs that one alone: no second
         * command, substitution, redirection or variable. Null otherwise, and
         * for programs that run others.
         */
        fun program(line: String): String? {
            val l = line.trim()
            if (l.any { it in ";|&$`<>\n\r(){}\\" }) return null
            val word = l.split(Regex("\\s+")).first()
            if (!Regex("[A-Za-z0-9._+-]+").matches(word)) return null
            val plain = word.lowercase().replace(Regex("[0-9.]+$"), "")
            return word.takeIf { word.lowercase() !in RUNNERS && plain !in RUNNERS }
        }

        /** Text as it will be read: what would hide or reorder part of it is spelled out. */
        fun plain(text: String): String = buildString {
            text.codePoints().forEach { c ->
                val type = Character.getType(c)
                val odd = c != '\n'.code && c != '\t'.code &&
                    (type == Character.CONTROL.toInt() || type == Character.FORMAT.toInt() || type == Character.LINE_SEPARATOR.toInt() || type == Character.PARAGRAPH_SEPARATOR.toInt())
                if (odd) append("\\u{%x}".format(c)) else appendCodePoint(c)
            }
        }
    }
}
