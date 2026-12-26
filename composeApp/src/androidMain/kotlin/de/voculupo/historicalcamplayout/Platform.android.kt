package de.voculupo.historicalcamplayout

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.ByteArrayOutputStream

class AndroidPlatform : Platform {
    override val name: String = "Android ${Build.VERSION.SDK_INT}"
}

actual fun getPlatform(): Platform = AndroidPlatform()

internal actual fun ImageBitmap.toJpeg(): ByteArray =
    ByteArrayOutputStream().also { check(asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 88, it)) }.toByteArray()
