package de.voculupo.historicalcamplayout.sync.firebase

import de.voculupo.historicalcamplayout.campFolder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * From the file that Google offered as a download: the one in the folder of the camps, or else one that the developer
 * picks. Null when they cancel.
 */
internal fun debugClientSecret(clientId: String): String? {
    val here = campFolder.listFiles { file -> file.name.startsWith("client_secret") && clientId in file.name }?.firstOrNull()
    if (here != null) return clientSecretIn(here.readText(), clientId)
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
