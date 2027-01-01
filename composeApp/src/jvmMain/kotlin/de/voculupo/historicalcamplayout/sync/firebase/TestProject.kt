package de.voculupo.historicalcamplayout.sync.firebase

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** For the test version only, see firebase/README.md. */
internal val TEST_PROJECT =
    FirebaseProject(
        projectId = "lagerplaner-ece98",
        apiKey = "AIzaSyDl6Dl-kHKDM_O0-cvKgIcBILCFWfSG1CU",
        androidAppId = "1:576801294848:android:afa780938e431b64e426e5",
        desktopAppId = "1:576801294848:web:4ee3c080c153e0b7e426e5",
        webClientId = "576801294848-ghh3bq2m97q91q5ecjagegvub0mnhqi4.apps.googleusercontent.com",
        desktopClientId = "576801294848-g883bha1idgkkaren1g40hhphktu6o15.apps.googleusercontent.com",
        desktopClientSecret = null,
    )

/**
 * Lets the tester pick the file with the client secret that Google offered as a download. It is read for this one
 * sign-in and not kept. Null when they cancel.
 */
internal fun askForClientSecret(clientId: String): String? {
    val dialog =
        FileDialog(null as Frame?, "client_secret_….json", FileDialog.LOAD).apply {
            setFilenameFilter { _, name -> name.endsWith(".json") }
            isVisible = true
        }
    val file = File(dialog.directory ?: return null, dialog.file ?: return null)
    return clientSecretIn(file.readText(), clientId)
}

/** Fails when the file is another one. */
internal fun clientSecretIn(
    json: String,
    clientId: String,
): String {
    val client =
        Json
            .parseToJsonElement(json)
            .jsonObject
            .getValue("installed")
            .jsonObject
    require(client.getValue("client_id").jsonPrimitive.content == clientId)
    return client.getValue("client_secret").jsonPrimitive.content
}
