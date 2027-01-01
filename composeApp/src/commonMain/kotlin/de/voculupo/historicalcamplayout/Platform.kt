package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform

/** For a picture inside a document that is sent by mail; a PNG of the grass would be many times as large. */
internal expect fun ImageBitmap.toJpeg(): ByteArray

/** Packed the way PDF (and zip) files do it. */
internal expect fun ByteArray.deflated(): ByteArray

internal expect fun secureRandomBytes(count: Int): ByteArray

internal expect fun ByteArray.sha256(): ByteArray

/** AES-GCM by the system's own crypto library, with a new random nonce in front. [context] is not secret but must match. */
internal expect fun ByteArray.encrypted(
    key: ByteArray,
    context: ByteArray,
): ByteArray

/** Null when the key or the context is another one, or somebody changed it. */
internal expect fun ByteArray.decrypted(
    key: ByteArray,
    context: ByteArray,
): ByteArray?
