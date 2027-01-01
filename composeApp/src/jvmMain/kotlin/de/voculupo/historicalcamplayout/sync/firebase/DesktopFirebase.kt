package de.voculupo.historicalcamplayout.sync.firebase

import android.app.Application
import com.google.firebase.FirebasePlatform
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseApp
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.initialize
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
            if (!file.exists()) Files.createFile(file.toPath(), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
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
