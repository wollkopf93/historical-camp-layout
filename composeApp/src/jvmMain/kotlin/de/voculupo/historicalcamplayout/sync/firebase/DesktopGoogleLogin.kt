package de.voculupo.historicalcamplayout.sync.firebase

import com.sun.net.httpserver.HttpServer
import de.voculupo.historicalcamplayout.sync.CloudException
import de.voculupo.historicalcamplayout.sync.CloudProblem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.time.Duration.Companion.minutes

/**
 * Signs in with Google in the system's browser, as Google asks desktop apps to: the browser comes back to a server on
 * this computer that lives only that long, and PKCE ties its answer to this request.
 */
internal class DesktopGoogleLogin(
    private val clientId: String,
    /** Google wants it from desktop apps too, although it can't be secret in them; PKCE is what protects the user. */
    private val clientSecret: () -> String?,
    private val signInPage: String = "https://accounts.google.com/o/oauth2/v2/auth",
    private val tokenService: String = "https://oauth2.googleapis.com/token",
    /** Shown in the browser at the end. */
    private val goodbye: suspend () -> String,
    private val openBrowser: (URI) -> Unit,
) : GoogleLogin {
    override suspend fun idToken(): String? =
        withContext(Dispatchers.IO) {
            val secret =
                try {
                    clientSecret() ?: return@withContext null
                } catch (e: IOException) {
                    throw CloudException(CloudProblem.OTHER, e)
                } catch (e: IllegalArgumentException) {
                    throw CloudException(CloudProblem.OTHER, e)
                } catch (e: NoSuchElementException) {
                    throw CloudException(CloudProblem.OTHER, e)
                }
            val verifier = randomText(48)
            val state = randomText(16)
            val answer = CompletableDeferred<String?>()
            val page = goodbye().toByteArray()
            val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
            server.createContext("/") { exchange ->
                val query = exchange.requestURI.rawQuery.parsed()
                val ours = query["state"] == state
                exchange.responseHeaders.add("Content-Type", "text/plain; charset=utf-8")
                exchange.sendResponseHeaders(if (ours) 200 else 404, if (ours) page.size.toLong() else -1)
                if (ours) exchange.responseBody.use { it.write(page) }
                exchange.close()
                // Without a code the user said no.
                if (ours) answer.complete(query["code"])
            }
            server.start()
            try {
                val back = "http://127.0.0.1:${server.address.port}"
                val question =
                    mapOf(
                        "client_id" to clientId,
                        "response_type" to "code",
                        "scope" to "openid email profile",
                        "redirect_uri" to back,
                        "state" to state,
                        "code_challenge" to base64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())),
                        "code_challenge_method" to "S256",
                    )
                openBrowser(URI("$signInPage?${question.form()}"))
                val code = withTimeoutOrNull(5.minutes) { answer.await() } ?: return@withContext null
                val exchange =
                    mapOf(
                        "client_id" to clientId,
                        "client_secret" to secret,
                        "grant_type" to "authorization_code",
                        "code" to code,
                        "redirect_uri" to back,
                        "code_verifier" to verifier,
                    )
                token(exchange.form())
            } finally {
                server.stop(0)
            }
        }

    private fun token(form: String): String =
        try {
            val connection = URI(tokenService).toURL().openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.outputStream.use { it.write(form.toByteArray()) }
            if (connection.responseCode != 200) throw CloudException(CloudProblem.OTHER)
            val reply = connection.inputStream.use { it.reader().readText() }
            Json
                .parseToJsonElement(reply)
                .jsonObject["id_token"]
                ?.jsonPrimitive
                ?.content ?: throw CloudException(CloudProblem.OTHER)
        } catch (e: IOException) {
            throw CloudException(CloudProblem.OFFLINE, e)
        }

    private fun randomText(bytes: Int) = base64(ByteArray(bytes).also(SecureRandom()::nextBytes))

    private fun base64(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun Map<String, String>.form() = entries.joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, "UTF-8")}" }

    private fun String?.parsed(): Map<String, String> =
        orEmpty().split("&").filter { "=" in it }.associate {
            it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
        }
}
