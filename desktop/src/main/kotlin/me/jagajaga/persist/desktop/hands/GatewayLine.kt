package me.jagajaga.persist.desktop.hands

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonElement
import me.jagajaga.persist.Container
import me.jagajaga.persist.net.GatewayException
import me.jagajaga.persist.net.HttpUploader
import java.io.File
import java.util.UUID

/** The app's own connection, with its login. */
class GatewayLine(private val c: Container) : Line {
    override val connected get() = c.gateway.connected
    override val pushes get() = c.gateway.pushes

    override suspend fun request(op: String, params: Map<String, JsonElement>, waitMs: Long) =
        c.gateway.request(op, params, timeoutMs = 60_000, waitForConnectionMs = waitMs)

    private val uploader = HttpUploader({ c.settings.httpBase }, { c.downloads.cookieHeader() })

    override suspend fun upload(chat: String, file: File, onProgress: (Long) -> Unit): String {
        if (file.length() > MAX) throw Refusal("The file is ${file.length()} bytes; up to $MAX can be copied to the server.")
        val id = UUID.randomUUID().toString()
        file.inputStream().use { input ->
            var at = 0L
            while (true) {
                val bytes = input.readNBytes(CHUNK)
                val done = at + bytes.size >= file.length()
                val answer = again { uploader.put(chat, id, file.name, at, bytes, done) }
                at += bytes.size
                onProgress(at)
                if (done) return answer.path ?: throw Refusal("The server did not say where it put the file.")
                if (answer.received != at) throw Refusal("The copy went wrong at $at bytes. Try again.")
            }
        }
    }

    override suspend fun download(serverPath: String, target: File, onProgress: (Long, Long) -> Unit) {
        c.downloads.download(c.settings.fileUrl(serverPath), target, onProgress = onProgress)
    }

    /** A dropped connection is tried again; the server takes a repeated piece once. */
    private suspend fun <T> again(block: suspend () -> T): T {
        repeat(5) { i ->
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: GatewayException) {
                throw e
            } catch (e: java.io.IOException) {
                delay(1000L * (i + 1))
            }
        }
        return block()
    }

    private companion object {
        const val CHUNK = 4 * 1024 * 1024
        const val MAX = 200L * 1024 * 1024
    }
}
