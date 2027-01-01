package de.voculupo.historicalcamplayout.sync

import com.sun.net.httpserver.HttpServer
import de.voculupo.historicalcamplayout.sync.firebase.DesktopGoogleLogin
import de.voculupo.historicalcamplayout.sync.firebase.clientSecretIn
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** With a stand-in for Google's token service, which checks what Google checks. */
class DesktopGoogleLoginTest {
    private var challenge = ""
    private val google =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/token") { exchange ->
                val form = parsed(exchange.requestBody.reader().readText())
                val proof = MessageDigest.getInstance("SHA-256").digest(form.getValue("code_verifier").toByteArray())
                val ok = form["code"] == "c/1" && Base64.getUrlEncoder().withoutPadding().encodeToString(proof) == challenge
                val reply = """{"id_token":"token"}""".toByteArray()
                exchange.sendResponseHeaders(if (ok) 200 else 400, if (ok) reply.size.toLong() else -1)
                if (ok) exchange.responseBody.use { it.write(reply) }
                exchange.close()
            }
            start()
        }

    @AfterTest
    fun stop() = google.stop(0)

    private fun parsed(query: String) =
        query.split("&").associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8") }

    private fun visit(url: String) = runCatching { URI(url).toURL().readText() }.getOrNull()

    /** [answer] gets the address to come back to, and the state. */
    private fun login(answer: (back: String, state: String) -> Unit) =
        runBlocking {
            DesktopGoogleLogin(
                "client",
                { "secret" },
                tokenService = "http://127.0.0.1:${google.address.port}/token",
                goodbye = { "Fertig" },
                openBrowser = { page ->
                    val query = parsed(page.rawQuery)
                    challenge = query.getValue("code_challenge")
                    thread { answer(query.getValue("redirect_uri"), query.getValue("state")) }
                },
            ).idToken()
        }

    @Test
    fun theBrowserBringsTheToken() {
        var shown: String? = null
        assertEquals("token", login { back, state -> shown = visit("$back/?state=$state&code=c%2F1") })
        assertEquals("Fertig", shown)
    }

    @Test
    fun whoeverSaysNoIsNotSignedIn() = assertNull(login { back, state -> visit("$back/?state=$state&error=access_denied") })

    @Test
    fun anAnswerToAnotherRequestDoesNotCount() {
        val token =
            login { back, state ->
                assertNull(visit("$back/?state=wrong&code=evil"))
                visit("$back/?state=$state&code=c%2F1")
            }
        assertEquals("token", token)
    }

    @Test
    fun aRefusedCodeIsAProblem() {
        assertFailsWith<CloudException> { login { back, state -> visit("$back/?state=$state&code=old") } }
    }

    @Test
    fun theTestVersionTakesTheSecretFromTheRightFileOnly() {
        val file = """{"installed":{"client_id":"a","client_secret":"s","redirect_uris":["http://localhost"]}}"""
        assertEquals("s", clientSecretIn(file, "a"))
        assertFailsWith<IllegalArgumentException> { clientSecretIn(file, "b") }
        assertFailsWith<NoSuchElementException> { clientSecretIn("{}", "a") }
    }
}
