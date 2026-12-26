package de.voculupo.historicalcamplayout

import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream

internal actual fun ByteArray.deflated(): ByteArray =
    ByteArrayOutputStream().also { packed -> DeflaterOutputStream(packed).use { it.write(this) } }.toByteArray()
