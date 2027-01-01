package de.voculupo.historicalcamplayout.sync.firebase

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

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
