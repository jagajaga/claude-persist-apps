package me.jagajaga.persist.desktop.hands

import org.tomlj.Toml
import org.tomlj.TomlArray
import org.tomlj.TomlTable
import java.io.File
import java.util.concurrent.TimeUnit

/** The MCP servers set up in Codex: the `[mcp_servers.<name>]` tables of its config.toml. */
internal fun codexServers(file: File): List<McpEntry> {
    val root = runCatching { Toml.parse(file.readText()) }.getOrNull()?.takeIf { !it.hasErrors() } ?: return emptyList()
    val servers = root.at("mcp_servers") as? TomlTable ?: return emptyList()
    return servers.keySet().mapNotNull { name ->
        val t = servers.at(name) as? TomlTable ?: return@mapNotNull null
        if (t.at("enabled") == false) return@mapNotNull null
        McpEntry(
            name, "Codex",
            command = t.text("command"),
            args = t.texts("args").orEmpty(),
            env = t.map("env"),
            folder = t.text("cwd"),
            url = t.text("url"),
            headers = t.map("http_headers"),
            // Each is a name, or a table with one; "remote" ones are for Codex running elsewhere.
            shellEnv = (t.at("env_vars") as? TomlArray)?.toList().orEmpty().mapNotNull { v ->
                v as? String ?: (v as? TomlTable)?.takeIf { it.text("source") != "remote" }?.text("name")
            },
            shellHeaders = t.map("env_http_headers"),
            shellToken = t.text("bearer_token_env_var"),
            onlyTools = t.texts("enabled_tools")?.toSet(),
            neverTools = t.texts("disabled_tools").orEmpty().toSet(),
        ).takeIf { it.command != null || it.url != null }
    }
}

// By a one-part path: a name may have dots in it.
private fun TomlTable.at(key: String): Any? = get(listOf(key))
private fun TomlTable.text(key: String): String? = at(key) as? String
private fun TomlTable.texts(key: String): List<String>? = (at(key) as? TomlArray)?.toList()?.filterIsInstance<String>()
private fun TomlTable.map(key: String): Map<String, String> =
    (at(key) as? TomlTable)?.let { t -> t.keySet().mapNotNull { k -> t.text(k)?.let { k to it } }.toMap() }.orEmpty()

/** With the values its settings leave to the owner's shell filled in. */
internal fun McpEntry.withShell(variables: () -> Map<String, String>): McpEntry {
    if (shellEnv.isEmpty() && shellHeaders.isEmpty() && shellToken == null) return this
    val has = variables()
    val token = shellToken?.let { has[it]?.takeIf(String::isNotEmpty) ?: throw Refusal("$name needs $it, which is not set in this Mac's shell.") }
    return copy(
        env = shellEnv.mapNotNull { k -> has[k]?.let { k to it } }.toMap() + env,
        headers = headers + shellHeaders.mapNotNull { (h, k) -> has[k]?.let { h to it } } + listOfNotNull(token?.let { "Authorization" to "Bearer $it" }),
    )
}

/**
 * The variables of the owner's own shell. An app opened from the Dock has
 * none of what .zprofile and .zshrc set, which is where tokens are.
 */
internal fun shellVariables(shell: List<String> = listOf("/bin/zsh", "-ilc")): Map<String, String> {
    val out = File.createTempFile("env", null)
    try {
        // Into a file: what the shell's own start-up prints must not mix in, nor a full pipe hold it up.
        val b = ProcessBuilder(shell + "/usr/bin/env -0 > \"\$CP_ENV_OUT\"").redirectInput(File("/dev/null"))
            .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD)
        b.environment()["CP_ENV_OUT"] = out.path
        val p = b.start()
        if (!p.waitFor(10, TimeUnit.SECONDS)) {
            p.descendants().forEach { it.destroyForcibly() }
            p.destroyForcibly()
        }
        return System.getenv() + out.readText().split('\u0000').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    } catch (_: java.io.IOException) {
        return System.getenv()
    } finally {
        out.delete()
    }
}
