package de.voculupo.historicalcamplayout.features.application

import androidx.compose.ui.graphics.ImageBitmap
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PngExportScene
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.buildPngExportScene
import de.voculupo.historicalcamplayout.toJpeg

/** What the sheet says, in the language of the app. */
internal data class SheetTexts(
    val kicker: String,
    val title: String,
    /** Dates and place; empty when neither is known. */
    val subtitle: String,
    /** Label and value: people, tents, space and so on. */
    val facts: List<Pair<String, String>>,
    val contactTitle: String,
    /** Name, e-mail and phone, as far as they are given. */
    val contact: List<String>,
    val tentsTitle: String,
    val tents: List<String>,
    /** The scale is written after it. */
    val sketchTitle: String,
    val sketchNote: String,
)

internal class SheetFonts(
    val display: TrueTypeFont,
    val regular: TrueTypeFont,
    val bold: TrueTypeFont,
)

/** How large the sketch is on paper. */
internal class SheetScale(
    /** The 150 of 1:150. */
    val denominator: Int,
    val paddingMeters: Float,
    scene: PngExportScene,
) {
    val pointsPerMeter = pointsPerMeter(denominator)
    val width = scene.widthPx / scene.pixelsPerMeter * pointsPerMeter
    val height = scene.heightPx / scene.pixelsPerMeter * pointsPerMeter

    /** For the letters on the sketch: they come out at a size that can be read on paper, whatever the scale. */
    val density = scene.pixelsPerMeter / pointsPerMeter * LABEL_POINTS / LABEL_SP

    /** On a smaller sketch the names would lie on each other, so crowded tents get a number instead. */
    val everyName = denominator <= 300

    companion object {
        /** The names on the tents are 12 sp or a little more or less. */
        private const val LABEL_SP = 12f
        private const val LABEL_POINTS = 7.5f

        /** Around the site, for its measures. */
        private const val PADDING_POINTS = 20f
        private const val POINTS_PER_METER = 72f / 0.0254f

        private val DENOMINATORS = listOf(50, 75, 100, 125, 150, 200, 250, 300, 400, 500, 600, 750, 800, 1000, 1500, 2000, 2500, 5000)

        private fun pointsPerMeter(denominator: Int) = POINTS_PER_METER / denominator

        /** The largest usual scale at which [sketch] fits into the space. */
        fun fitting(
            sketch: PlannerProject,
            presets: List<TentPreset>,
            width: Float,
            height: Float,
        ): SheetScale {
            val scales =
                DENOMINATORS.asSequence().map {
                    val padding = PADDING_POINTS / pointsPerMeter(it)
                    SheetScale(it, padding, buildPngExportScene(sketch, presets, padding))
                }
            return scales.firstOrNull { it.width <= width && it.height <= height } ?: scales.last()
        }
    }
}

/** The application for a market on one A4 page: figures, contact, tents, and below them the sketch, as large as fits. */
internal class ApplicationSheet(
    private val texts: SheetTexts,
    private val fonts: SheetFonts,
) {
    private val page = PdfPage(A4_WIDTH, A4_HEIGHT, title = "${texts.kicker}: ${texts.title}")

    /** Where the next line goes. */
    private var y = MARGIN

    fun toPdf(
        sketch: PlannerProject,
        presets: List<TentPreset>,
        render: (SheetScale) -> ImageBitmap,
    ): ByteArray {
        header()
        facts()
        if (texts.contact.isNotEmpty()) {
            heading(texts.contactTitle)
            paragraph(texts.contact, maxLines = 3)
        }
        if (texts.tents.isNotEmpty()) {
            heading(texts.tentsTitle)
            paragraph(texts.tents, maxLines = 6)
        }
        val scale = SheetScale.fitting(sketch, presets, CONTENT_WIDTH, A4_HEIGHT - MARGIN - y - HEADING_HEIGHT - LEGEND_HEIGHT)
        heading("${texts.sketchTitle} 1:${scale.denominator}")
        val image = render(scale)
        page.jpeg(image.toJpeg(), image.width, image.height, MARGIN, y, scale.width, scale.height)
        y += scale.height
        scaleBar(scale.pointsPerMeter)
        return page.toBytes()
    }

    private fun header() {
        line(texts.kicker, fonts.bold, 9f, ACCENT)
        y += 4f
        val size = (24 downTo 14).map { it.toFloat() }.firstOrNull { PdfPage.textWidth(texts.title, fonts.display, it) <= CONTENT_WIDTH }
        line(shortened(texts.title, fonts.display, size ?: 14f), fonts.display, size ?: 14f, INK)
        if (texts.subtitle.isNotEmpty()) line(shortened(texts.subtitle, fonts.regular, 11f), fonts.regular, 11f, INK)
        y += 10f
    }

    /** Side by side; each takes the space of its longer text, and what is left over is shared out. */
    private fun facts() {
        val inner = 10f
        val needed =
            texts.facts.map { (label, value) ->
                maxOf(PdfPage.textWidth(label, fonts.regular, 8f), PdfPage.textWidth(value, fonts.bold, 13f)) + 2 * inner
            }
        val spare = (CONTENT_WIDTH - needed.sum()) / needed.size
        page.rect(MARGIN, y, CONTENT_WIDTH, FACTS_HEIGHT, PLATE)
        needed.foldIndexed(MARGIN) { i, x, width ->
            val (label, value) = texts.facts[i]
            if (i > 0) page.rect(x, y + 8f, 0.75f, FACTS_HEIGHT - 16f, LINE)
            page.text(value, x + inner, y + 21f, fonts.bold, 13f, INK)
            page.text(label, x + inner, y + 34f, fonts.regular, 8f, MUTED)
            x + width + spare
        }
        y += FACTS_HEIGHT
    }

    private fun heading(text: String) {
        y += 12f
        line(text, fonts.bold, 10f, ACCENT)
        y += HEADING_HEIGHT - 12f - 10f * LINE_HEIGHT
    }

    private fun paragraph(
        parts: List<String>,
        maxLines: Int,
    ) {
        val lines = wrapped(parts, "  ·  ", 10f)
        val shown = if (lines.size <= maxLines) lines else lines.take(maxLines - 1) + (lines[maxLines - 1] + " …")
        shown.forEach { line(it, fonts.regular, 10f, INK) }
    }

    private fun line(
        text: String,
        font: TrueTypeFont,
        size: Float,
        color: Int,
    ) {
        page.text(text, MARGIN, y + size, font, size, color)
        y += size * LINE_HEIGHT
    }

    /** [parts] in lines as wide as the page; a part goes to the next line as a whole. */
    private fun wrapped(
        parts: List<String>,
        separator: String,
        size: Float,
    ): List<String> =
        parts.map { shortened(it, fonts.regular, size) }.fold(emptyList()) { lines, part ->
            val longer = lines.lastOrNull()?.let { it + separator + part }
            if (longer != null && PdfPage.textWidth("$longer …", fonts.regular, size) <= CONTENT_WIDTH) {
                lines.dropLast(1) + longer
            } else {
                lines + part
            }
        }

    private fun shortened(
        text: String,
        font: TrueTypeFont,
        size: Float,
    ): String {
        fun fits(candidate: String) = PdfPage.textWidth(candidate, font, size) <= CONTENT_WIDTH
        if (fits(text)) return text
        return (text.length downTo 0).map { text.take(it).trimEnd() + "…" }.first(::fits)
    }

    private fun scaleBar(pointsPerMeter: Float) {
        val meters = listOf(100, 50, 20, 10, 5, 2, 1).firstOrNull { it * pointsPerMeter <= MAX_BAR } ?: 1
        val length = meters * pointsPerMeter
        val top = y + 9f
        page.rect(MARGIN, top, length, 4f, INK)
        // Half black and half white, as on a map.
        page.rect(MARGIN + length / 2, top + 0.75f, length / 2 - 0.75f, 2.5f, WHITE)
        val label = "$meters m"
        page.text(label, MARGIN + length + 5f, top + 5f, fonts.bold, 8f, INK)
        val noteX = MARGIN + length + 5f + PdfPage.textWidth(label, fonts.bold, 8f) + 14f
        page.text(texts.sketchNote, noteX, top + 5f, fonts.regular, 8f, MUTED)
    }

    private companion object {
        const val A4_WIDTH = 595.28f
        const val A4_HEIGHT = 841.89f

        /** 15 mm: every printer reaches that far. */
        const val MARGIN = 42.52f
        const val CONTENT_WIDTH = A4_WIDTH - 2 * MARGIN
        const val LINE_HEIGHT = 1.35f
        const val FACTS_HEIGHT = 43f
        const val HEADING_HEIGHT = 29f
        const val LEGEND_HEIGHT = 16f
        const val MAX_BAR = 130f

        const val INK = 0x1F231D
        const val MUTED = 0x4F5244
        const val ACCENT = 0x8A5A00
        const val PLATE = 0xF4F1E8
        const val LINE = 0xD5D1C2
        const val WHITE = 0xFFFFFF
    }
}
