package de.voculupo.historicalcamplayout.update

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

private const val CONNECT_TIMEOUT_MS = 10_000
private const val READ_TIMEOUT_MS = 30_000

/** HTTP for the updater. HttpURLConnection, because the bundled Java runtime does not contain java.net.http. */
internal object ReleaseDownload {
    fun text(url: String): String = open(url).inputStream.use { it.readBytes().decodeToString() }

    /** Downloads [asset] to [target] and checks it against its checksum; throws when it does not match. */
    suspend fun file(
        asset: ReleaseAsset,
        target: File,
        onProgress: (Float) -> Unit,
    ) {
        val sha256 = MessageDigest.getInstance("SHA-256")
        open(asset.url).inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(1 shl 16)
                var done = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    sha256.update(buffer, 0, count)
                    done += count
                    onProgress((done.toFloat() / asset.size).coerceIn(0f, 1f))
                }
            }
        }
        val digest = "sha256:" + sha256.digest().joinToString("") { "%02x".format(it) }
        if (!digest.equals(asset.digest, ignoreCase = true)) throw IOException("Checksum of ${asset.name} does not match")
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.setRequestProperty("User-Agent", "Lagerplaner")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode} for $url")
        return connection
    }
}
