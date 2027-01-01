package de.voculupo.historicalcamplayout.sync.firebase

import android.app.Application
import com.google.firebase.FirebasePlatform
import de.voculupo.historicalcamplayout.isDebug
import de.voculupo.historicalcamplayout.sync.CampCloud
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseApp
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.initialize
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.sync_browser_done
import org.jetbrains.compose.resources.getString
import java.awt.Desktop
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties

/** Keeps the sign-in in [folder], as Android does in the app's own storage. */
private class FirebaseFiles(
    private val folder: File,
) : FirebasePlatform() {
    private val file = File(folder, "sync-account.properties")
    private val values = Properties().apply { if (file.exists()) runCatching { file.inputStream().use(::load) } }

    private fun save() {
        folder.mkdirs()
        // It lets whoever has it act as the user, so only their own system account may read it.
        runCatching {
            if (!file.exists()) {
                Files.createFile(
                    file.toPath(),
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
                )
            }
        }
        file.outputStream().use { values.store(it, null) }
    }

    @Synchronized
    override fun store(
        key: String,
        value: String,
    ) {
        values[key] = value
        save()
    }

    @Synchronized
    override fun retrieve(key: String): String? = values.getProperty(key)

    @Synchronized
    override fun clear(key: String) {
        if (values.remove(key) != null) save()
    }

    override fun log(msg: String) = Unit

    override fun getDatabasePath(name: String) = File(folder, name)
}

/** Once per process, before [firebaseApp]. */
internal fun prepareFirebase(folder: File) = FirebasePlatform.initializeFirebasePlatform(FirebaseFiles(folder))

internal fun firebaseApp(
    options: FirebaseOptions,
    name: String = "sync",
): FirebaseApp = Firebase.initialize(Application(), options, name)

/** For the emulator in the folder firebase; a project that starts with "demo-" never reaches the real servers. */
internal val EMULATOR_OPTIONS = FirebaseOptions(applicationId = "1:1:android:1", apiKey = "emulator", projectId = "demo-lager")

/** The emulator takes this instead of a token from Google. */
internal fun emulatorToken(name: String) = """{"sub":"$name","email":"$name@example.com","email_verified":true,"name":"$name"}"""

/**
 * The server to sync with, or null when the app offers none. For trying it out, LAGERPLANER_SYNC=emulator:Anna uses the
 * local emulator (see the folder firebase) and signs in as Anna without Google.
 */
internal fun desktopCloud(folder: File): CampCloud? {
    val tester = System.getenv("LAGERPLANER_SYNC")?.takeIf { it.startsWith("emulator") }
    if (tester != null) {
        prepareFirebase(folder)
        val name = tester.substringAfter(':', "Anna")
        return FirebaseCloud(firebaseApp(EMULATOR_OPTIONS), { emulatorToken(name) }, emulator = "127.0.0.1")
    }
    val project = (if (isDebug) TEST_PROJECT else RELEASED_PROJECT) ?: return null
    prepareFirebase(folder)
    val login =
        DesktopGoogleLogin(
            project.desktopClientId,
            { if (isDebug) debugClientSecret(project.desktopClientId) else System.getProperty("lagerplaner.googleSecret").orEmpty() },
            goodbye = { getString(Res.string.sync_browser_done) },
            openBrowser = { Desktop.getDesktop().browse(it) },
        )
    val app = firebaseApp(FirebaseOptions(project.desktopAppId, project.apiKey, projectId = project.projectId))
    return FirebaseCloud(app, login, isTest = isDebug)
}
