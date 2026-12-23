package de.voculupo.historicalcamplayout.update

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.request.get
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.utils.io.readAvailable
import java.io.File
import java.io.IOException
import java.security.MessageDigest

private const val CONNECT_TIMEOUT_MS = 10_000L
private const val READ_TIMEOUT_MS = 30_000L

/** OkHttp, because Ktor's Java engine has no read timeout and needs a module the bundled Java runtime leaves out. */
internal fun releaseHttpClient(): HttpClient =
    HttpClient(OkHttp) {
        expectSuccess = true
        install(UserAgent) { agent = "Lagerplaner" }
        // No limit for the whole request: the installer may take long on a slow line, it must only keep coming.
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            socketTimeoutMillis = READ_TIMEOUT_MS
        }
    }

/** HTTP for the updater. */
internal class ReleaseDownload(
    private val client: HttpClient,
) {
    suspend fun text(url: String): String = client.get(url).bodyAsText()

    /** Downloads [asset] to [target] and checks it against its checksum; throws when it does not match. */
    suspend fun file(
        asset: ReleaseAsset,
        target: File,
        onProgress: (Float) -> Unit,
    ) {
        val sha256 = MessageDigest.getInstance("SHA-256")
        client.prepareGet(asset.url).execute { response ->
            val input = response.bodyAsChannel()
            target.outputStream().use { output ->
                val buffer = ByteArray(1 shl 16)
                var done = 0L
                while (true) {
                    val count = input.readAvailable(buffer)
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
}
