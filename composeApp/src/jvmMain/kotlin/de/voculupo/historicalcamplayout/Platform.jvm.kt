package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

class JVMPlatform : Platform {
    override val name: String = "Java ${System.getProperty("java.version")}"
}

actual fun getPlatform(): Platform = JVMPlatform()

internal actual fun ImageBitmap.toJpeg(): ByteArray {
    // Java can't write a JPEG from an image with transparency.
    val opaque = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    opaque.createGraphics().apply {
        drawImage(toAwtImage(), 0, 0, null)
        dispose()
    }
    val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
    val file = ByteArrayOutputStream()
    ImageIO.createImageOutputStream(file).use {
        val settings = writer.defaultWriteParam
        settings.compressionMode = ImageWriteParam.MODE_EXPLICIT
        settings.compressionQuality = 0.88f
        writer.output = it
        writer.write(null, IIOImage(opaque, null, null), settings)
    }
    writer.dispose()
    return file.toByteArray()
}
