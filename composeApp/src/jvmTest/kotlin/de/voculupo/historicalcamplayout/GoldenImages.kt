package de.voculupo.historicalcamplayout

import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.io.RandomAccessFile
import java.util.Base64
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.fail

/** Reading, comparing and writing the reference images. */
internal object GoldenImages {
    private val references = File("src/jvmTest/golden")
    private val results = File("build/visual-diff")
    private val gallery = File("build/visual-gallery")
    private val update = System.getenv("UPDATE_GOLDEN") == "1"

    /** A step per colour channel that is only smoothing at an edge. */
    private const val CHANNEL_TOLERANCE = 64

    /**
     * Mac and Windows smooth the edges of letters differently. A colour that the other picture has this close by is
     * such an edge. The price: something that moved by less than this, in the halved picture, is not seen.
     */
    private const val EDGE_PIXELS = 2

    /** Measured between Mac and Windows: up to 21. A pill that grew by 12 dp: 75 on the desktop, 510 on the phone. */
    const val ALLOWED_PIXELS = 40

    /** Ending of the before-after pictures in the gallery. */
    private const val COMPARE = "-compare"

    /** Half size keeps the repository small and swallows differences of a fraction of a pixel. */
    fun half(image: BufferedImage): BufferedImage {
        val small = BufferedImage(image.width / 2, image.height / 2, BufferedImage.TYPE_INT_RGB)
        val g = small.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(image, 0, 0, small.width, small.height, null)
        g.dispose()
        return small
    }

    private fun differs(
        a: Int,
        b: Int,
    ) = listOf(16, 8, 0).any { abs(((a shr it) and 0xFF) - ((b shr it) and 0xFF)) > CHANNEL_TOLERANCE }

    /** Whether [image] has [colour] at this place or right next to it. */
    private fun hasNearby(
        image: BufferedImage,
        colour: Int,
        x: Int,
        y: Int,
    ) = (maxOf(0, y - EDGE_PIXELS)..minOf(image.height - 1, y + EDGE_PIXELS)).any { row ->
        (maxOf(0, x - EDGE_PIXELS)..minOf(image.width - 1, x + EDGE_PIXELS)).any { column -> !differs(colour, image.getRGB(column, row)) }
    }

    /** Both ways, so that something that is new counts as well as something that is gone. */
    private fun differsAt(
        a: BufferedImage,
        b: BufferedImage,
        x: Int,
        y: Int,
    ): Boolean {
        val before = a.getRGB(x, y)
        val after = b.getRGB(x, y)
        return differs(before, after) && !(hasNearby(b, before, x, y) && hasNearby(a, after, x, y))
    }

    fun differingPixels(
        a: BufferedImage,
        b: BufferedImage,
    ): Int = (0 until a.height).sumOf { y -> (0 until a.width).count { x -> differsAt(a, b, x, y) } }

    fun check(
        name: String,
        screen: BufferedImage,
    ) {
        val actual = half(screen)
        gallery.mkdirs()
        ImageIO.write(actual, "png", File(gallery, "$name.png"))
        val reference = File(references, "$name.png")
        if (update) {
            references.mkdirs()
            ImageIO.write(actual, "png", reference)
            return
        }
        val expected = if (reference.exists()) ImageIO.read(reference) else null
        val problem =
            when {
                !reference.exists() -> "there is no reference image"
                expected == null -> "the reference image can't be read, is it missing from Git LFS (git lfs pull)?"
                expected.width != actual.width || expected.height != actual.height -> "the size changed"
                else -> differingPixels(expected, actual).takeIf { it > ALLOWED_PIXELS }?.let { "$it pixels differ" }
            } ?: return
        results.mkdirs()
        ImageIO.write(actual, "png", File(results, "$name-actual.png"))
        if (expected != null) {
            val comparison = sideBySide(expected, actual)
            ImageIO.write(comparison, "png", File(results, "$name-compare.png"))
            ImageIO.write(comparison, "png", File(gallery, "$name$COMPARE.png"))
        }
        fail("$name: $problem. See ${results.absolutePath}; UPDATE_GOLDEN=1 accepts the new look.")
    }

    /** Before, after, and the differing pixels in red. */
    private fun sideBySide(
        expected: BufferedImage,
        actual: BufferedImage,
    ): BufferedImage {
        val sheet = BufferedImage(expected.width + actual.width * 2, maxOf(expected.height, actual.height), BufferedImage.TYPE_INT_RGB)
        val g = sheet.createGraphics()
        g.drawImage(expected, 0, 0, null)
        g.drawImage(actual, expected.width, 0, null)
        g.dispose()
        for (y in 0 until actual.height) {
            for (x in 0 until actual.width) {
                val same = x < expected.width && y < expected.height && !differsAt(expected, actual, x, y)
                if (!same) sheet.setRGB(expected.width + actual.width + x, y, Color.RED.rgb)
            }
        }
        return sheet
    }

    /**
     * One page with every screen of this run; the ones that differ come first, with before and after. The pictures are
     * inside the page, so that GitHub can show it without a download.
     */
    fun writeGallery() {
        // The test classes run in several JVMs side by side; one at a time, so the last page has all pictures.
        RandomAccessFile("build/visual-gallery.lock", "rw").use { lock ->
            lock.channel.lock().use { writePage() }
        }
    }

    private fun writePage() {
        val names =
            gallery
                .listFiles { file -> file.extension == "png" }
                .orEmpty()
                .map { it.nameWithoutExtension }
                .sorted()
        if (names.isEmpty()) return
        val (differing, screens) = names.partition { it.endsWith(COMPARE) }

        fun section(
            title: String,
            shown: List<String>,
        ) = if (shown.isEmpty()) {
            ""
        } else {
            shown.joinToString("", "<h2>$title (${shown.size})</h2><div>", "</div>") {
                val data = Base64.getEncoder().encodeToString(File(gallery, "$it.png").readBytes())
                "<figure><img tabindex=\"0\" src=\"data:image/png;base64,$data\" alt=\"$it\"><figcaption>$it</figcaption></figure>"
            }
        }
        val (phone, desktop) = screens.partition { it.startsWith("phone-") }
        File(gallery, "all-screens.html").writeText(
            """
            <!DOCTYPE html>
            <html lang="de">
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width">
            <title>Lagerplaner: alle Screens</title>
            <style>
            body { font: 15px system-ui, sans-serif; margin: 24px; background: #f3f1ea; color: #22261f; }
            div { display: flex; flex-wrap: wrap; gap: 24px; align-items: flex-start; }
            figure { margin: 0; }
            img { display: block; height: 450px; max-width: 100%; object-fit: contain; border-radius: 8px; box-shadow: 0 1px 6px #0004; cursor: zoom-in; }
            img:focus { height: auto; max-width: none; }
            figcaption { margin-top: 8px; }
            </style>
            <h1>Lagerplaner: alle Screens</h1>
            """.trimIndent() +
                section("Abweichungen: vorher, nachher, Unterschied", differing) +
                section("Handy", phone) +
                section("Desktop", desktop) +
                "</html>",
        )
    }
}
