package de.voculupo.historicalcamplayout

import java.awt.Color
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The comparison of [VisualRegression] itself; it needs no fonts, so it runs on every system. */
class GoldenImagesTest {
    @Test
    fun theComparison_ignoresNoise_butSeesAMovedButton() {
        fun picture(buttonX: Int) =
            BufferedImage(1440, 900, BufferedImage.TYPE_INT_RGB).apply {
                val g = createGraphics()
                g.color = Color(80, 110, 60)
                g.fillRect(0, 0, width, height)
                g.color = Color(245, 240, 230)
                g.fillRect(buttonX, 100, 48, 48)
                g.dispose()
            }
        val base = GoldenImages.half(picture(100))
        val noisy = GoldenImages.half(picture(100).apply { (0 until width).forEach { setRGB(it, 500, Color(90, 120, 70).rgb) } })
        assertEquals(0, GoldenImages.differingPixels(base, noisy))
        assertEquals(0, GoldenImages.differingPixels(base, GoldenImages.half(picture(102))))
        assertTrue(GoldenImages.differingPixels(base, GoldenImages.half(picture(110))) > GoldenImages.ALLOWED_PIXELS)
    }
}
