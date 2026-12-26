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
