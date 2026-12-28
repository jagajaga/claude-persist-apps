package me.jagajaga.persist.desktop.hands

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.util.concurrent.TimeUnit

/** What is plugged into this Mac: USB devices, serial ports, drives. */
object MacDevices {
    fun describe(name: String, os: String): Done {
        // macOS 26 lists them under a new name and answers the old one with nothing.
        val usb = listOf("SPUSBHostDataType", "SPUSBDataType").firstNotNullOfOrNull { type ->
            usb(out("/usr/sbin/system_profiler", type, "-json")).takeIf { it.isNotEmpty() }
        }.orEmpty()
        val ports = File("/dev").list { _, n -> n.startsWith("cu.") }.orEmpty().sorted().filter { p -> BUILT_IN.none { it in p } }
        val drives = File("/Volumes").listFiles().orEmpty().filter { !java.nio.file.Files.isSymbolicLink(it.toPath()) }
        return Done(
            buildString {
                appendLine("$name, $os")
                section("USB devices", usb)
                section("Serial ports", ports.map { "/dev/$it" })
                section("Drives", drives.map { "${it.path}  ${it.totalSpace / 1_000_000_000} GB, ${it.usableSpace / 1_000_000_000} GB free" })
            }.trimEnd(),
        )
    }

    private fun StringBuilder.section(title: String, lines: List<String>) {
        appendLine("\n$title:" + if (lines.isEmpty()) " none" else "")
        lines.forEach { appendLine("- $it") }
    }

    /** Every device in system_profiler's tree: hubs' own devices too, the Mac's own buses not. */
    fun usb(json: String): List<String> {
        val root = runCatching { Json.parseToJsonElement(json) }.getOrNull() as? JsonObject ?: return emptyList()
        val found = ArrayList<String>()
        fun walk(e: JsonElement) {
            when (e) {
                is JsonArray -> e.forEach(::walk)
                is JsonObject -> {
                    val name = e.text("_name")
                    // A bus names its driver or controller; a device has a product id.
                    val facts = e.entries.filter { (k, v) -> v is JsonPrimitive && FACTS.any { it in k.lowercase() } && "pci" !in k.lowercase() }
                    if (name != null && facts.any { "product" in it.key.lowercase() }) {
                        found += name + facts.joinToString("") { (k, v) -> ", ${label(k)} ${(v as JsonPrimitive).contentOrNull}" }
                    }
                    e.values.forEach(::walk)
                }
                else -> {}
            }
        }
        walk(root)
        return found
    }

    private fun label(key: String) = key.removePrefix("USBDeviceKey").removePrefix("USBKey").replace('_', ' ').replace(Regex("(?<=[a-z])(?=[A-Z])"), " ").lowercase()

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun out(vararg command: String): String = runCatching {
        val p = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val text = java.util.concurrent.CompletableFuture.supplyAsync { p.inputStream.reader().readText() }
        if (!p.waitFor(20, TimeUnit.SECONDS)) p.destroyForcibly()
        text.get(2, TimeUnit.SECONDS)
    }.getOrDefault("")

    private val FACTS = listOf("product_id", "vendor_id", "serial_num", "manufacturer", "productid", "vendorid", "serialnumber", "productname", "vendorname", "linkspeed", "device_speed")
    private val BUILT_IN = listOf("Bluetooth-Incoming-Port", "debug-console", "wlan-debug")
}
