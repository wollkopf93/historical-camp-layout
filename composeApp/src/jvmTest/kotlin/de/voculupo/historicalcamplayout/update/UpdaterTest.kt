package de.voculupo.historicalcamplayout.update

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class UpdaterTest {
    private val content = ByteArray(200_000) { it.toByte() }
    private val sha256 = "sha256:" + MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/file") { exchange ->
                exchange.sendResponseHeaders(200, content.size.toLong())
                exchange.responseBody.use { it.write(content) }
            }
            start()
        }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val client = releaseHttpClient()
    private val releases = ReleaseDownload(client)
    private val app = InstalledApp("1.0.3", File("/opt/lagerplaner/bin/Lagerplaner"), DesktopSystem.LINUX)

    // Does nothing and exists on every system the tests run on.
    private val nothing = ProcessBuilder(File(System.getProperty("java.home"), "bin/java").path, "-version")

    @AfterTest
    fun stop() {
        server.stop(0)
        scope.cancel()
        client.close()
    }

    private fun update(digest: String = sha256) =
        Update(
            "1.0.4",
            "https://example.org",
            ReleaseAsset("app.deb", "http://127.0.0.1:${server.address.port}/file", content.size.toLong(), digest),
        )

    private inline fun <reified T : UpdateState> Updater.await(): T = runBlocking { withTimeout(20_000) { state.first { it is T } as T } }

    @Test
    fun downloadsSavesAndExits() {
        var prepared: ByteArray? = null
        val steps = mutableListOf<String>()
        val updater =
            Updater(app, scope, releases, prepare = { _, _, file ->
                prepared = file.readBytes()
                // In the app, the process started at the end deletes the download.
                file.parentFile.deleteRecursively()
                steps += "prepare"
                nothing
            })
        val exited = java.util.concurrent.CountDownLatch(1)
        updater.install(update(), save = { steps.add("save") }, exit = {
            steps += "exit"
            exited.countDown()
        })
        assertTrue(exited.await(20, java.util.concurrent.TimeUnit.SECONDS))
        assertContentEquals(content, assertNotNull(prepared))
        assertEquals(listOf("prepare", "save", "exit"), steps)
    }

    @Test
    fun aDamagedDownloadIsNotInstalled() {
        var installed = false
        val updater =
            Updater(app, scope, releases, prepare = { _, _, _ ->
                installed = true
                nothing
            })
        updater.install(update(digest = "sha256:00"), save = { true }, exit = { installed = true })
        updater.await<UpdateState.Failed>()
        assertFalse(installed)
    }

    @Test
    fun staysOpenWhenTheInstallerFailsOrSavingFails() {
        var exited = false
        val failing = Updater(app, scope, releases, prepare = { _, _, _ -> throw IOException("cancelled") })
        failing.install(update(), save = { true }, exit = { exited = true })
        failing.await<UpdateState.Failed>()

        val unsaved = Updater(app, scope, releases, prepare = { _, _, _ -> nothing })
        unsaved.install(update(), save = { false }, exit = { exited = true })
        unsaved.await<UpdateState.Available>()
        assertFalse(exited)
    }

    @Test
    fun laterStopsTheDownloadAndDeletesIt() {
        var folder: File? = null
        val updater =
            Updater(app, scope, releases, download = { _, file, onProgress ->
                folder = file.parentFile
                onProgress(0.5f)
                try {
                    awaitCancellation()
                } finally {
                    onProgress(0.6f)
                }
            })
        updater.install(update(), save = { true }, exit = {})
        runBlocking { withTimeout(20_000) { updater.state.first { it is UpdateState.Downloading && it.progress == 0.5f } } }
        updater.later()
        runBlocking { withTimeout(20_000) { while (assertNotNull(folder).exists()) kotlinx.coroutines.delay(20) } }
        assertEquals(UpdateState.None, updater.state.value)
    }

    @Test
    fun theCheckIsSilentWhenOffline() {
        val updater = Updater(app, scope, releases, latestRelease = { throw IOException("offline") })
        runBlocking { updater.check() }
        assertEquals(UpdateState.None, updater.state.value)
    }
}
