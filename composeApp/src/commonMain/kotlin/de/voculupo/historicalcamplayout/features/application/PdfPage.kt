package de.voculupo.historicalcamplayout.features.application

import de.voculupo.historicalcamplayout.deflated
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A PDF of one page. Neither platform's own way to write one works on the other, so this writes the few parts of the
 * format a page with text and a picture needs: the text stays text that can be searched and copied, in embedded fonts.
 *
 * Distances are in points (1/72 inch) from the top left; text stands on its baseline.
 */
internal class PdfPage(
    val width: Float,
    val height: Float,
    private val title: String,
) {
    /** A font on the page and the characters written with it. */
    private class UsedFont(
        val font: TrueTypeFont,
    ) {
        val characters = mutableMapOf<Int, Char>()
    }

    private class Picture(
        val jpeg: ByteArray,
        val widthPx: Int,
        val heightPx: Int,
    )

    private val content = StringBuilder()
    private val fonts = mutableListOf<UsedFont>()
    private val pictures = mutableListOf<Picture>()

    /** @param color as 0xRRGGBB. */
    fun text(
        text: String,
        x: Float,
        baseline: Float,
        font: TrueTypeFont,
        size: Float,
        color: Int,
    ) {
        val used = fonts.firstOrNull { it.font === font } ?: UsedFont(font).also { fonts += it }
        val glyphs =
            printable(text, font).map { char ->
                font.glyph(char).also { if (it !in used.characters) used.characters[it] = char }
            }
        content.append("BT ${rgb(color)} rg /F${fonts.indexOf(used)} ${number(size)} Tf ")
        content.append("${number(x)} ${number(height - baseline)} Td <${glyphs.joinToString("") { hex(it) }}> Tj ET\n")
    }

    fun rect(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        color: Int,
    ) {
        content.append("${rgb(color)} rg ${area(x, y, width, height)} re f\n")
    }

    fun jpeg(
        jpeg: ByteArray,
        widthPx: Int,
        heightPx: Int,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
    ) {
        content.append("q ${number(width)} 0 0 ${number(height)} ${number(x)} ${number(this.height - y - height)} cm ")
        content.append("/P${pictures.size} Do Q\n")
        pictures += Picture(jpeg, widthPx, heightPx)
    }

    fun toBytes(): ByteArray {
        val file = PdfObjects()
        val catalog = file.reserve()
        val pages = file.reserve()
        val info = file.add("<< /Title ${utf16(title)} >>")
        val fontIds = fonts.mapIndexed { i, used -> addFont(file, used, "Font$i") }
        val pictureIds =
            pictures.map {
                val size = "/Width ${it.widthPx} /Height ${it.heightPx}"
                file.stream("/Type /XObject /Subtype /Image $size /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode", it.jpeg)
            }
        val body = file.stream("/Filter /FlateDecode", content.toString().encodeToByteArray().deflated())
        val fontList = fontIds.withIndex().joinToString(" ") { (i, id) -> "/F$i $id 0 R" }
        val pictureList = pictureIds.withIndex().joinToString(" ") { (i, id) -> "/P$i $id 0 R" }
        val page =
            file.add(
                "<< /Type /Page /Parent $pages 0 R /MediaBox [0 0 ${number(width)} ${number(height)}] /Contents $body 0 R " +
                    "/Resources << /Font << $fontList >> /XObject << $pictureList >> >> >>",
            )
        file.set(pages, "<< /Type /Pages /Kids [$page 0 R] /Count 1 >>")
        file.set(catalog, "<< /Type /Catalog /Pages $pages 0 R >>")
        return file.toBytes(root = catalog, info = info)
    }

    private fun addFont(
        file: PdfObjects,
        used: UsedFont,
        name: String,
    ): Int {
        val font = used.font
        val data = file.stream("/Filter /FlateDecode /Length1 ${font.bytes.size}", font.bytes.deflated())
        val descriptor =
            file.add(
                "<< /Type /FontDescriptor /FontName /$name /Flags 4 /FontBBox [${font.box.joinToString(" ")}] /ItalicAngle 0 " +
                    "/Ascent ${font.ascent} /Descent ${font.descent} /CapHeight ${font.ascent} /StemV 80 /FontFile2 $data 0 R >>",
            )
        val widths = used.characters.keys.joinToString(" ") { "$it [${font.width(it)}]" }
        val glyphs =
            file.add(
                "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /$name /CIDToGIDMap /Identity /FontDescriptor $descriptor 0 R " +
                    "/CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> /W [$widths] >>",
            )
        val toUnicode = file.stream("/Filter /FlateDecode", unicodeMap(used.characters).encodeToByteArray().deflated())
        return file.add(
            "<< /Type /Font /Subtype /Type0 /BaseFont /$name /Encoding /Identity-H /DescendantFonts [$glyphs 0 R] /ToUnicode $toUnicode 0 R >>",
        )
    }

    /** Which character a glyph stands for, so the text can be copied. A list may have 100 entries at most. */
    private fun unicodeMap(characters: Map<Int, Char>): String {
        val lists =
            characters.entries.chunked(100).joinToString("\n") { part ->
                part.joinToString(
                    "\n",
                    "${part.size} beginbfchar\n",
                    "\nendbfchar",
                ) { (glyph, char) -> "<${hex(glyph)}> <${hex(char.code)}>" }
            }
        return "/CIDInit /ProcSet findresource begin 12 dict begin begincmap /CMapName /Text def /CMapType 2 def\n" +
            "1 begincodespacerange <0000> <FFFF> endcodespacerange\n$lists\n" +
            "endcmap CMapName currentdict /CMap defineresource pop end end"
    }

    private fun area(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
    ) = "${number(x)} ${number(this.height - y - height)} ${number(width)} ${number(height)}"

    private fun rgb(color: Int) = listOf(16, 8, 0).joinToString(" ") { number(((color shr it) and 0xFF) / 255f) }

    companion object {
        fun textWidth(
            text: String,
            font: TrueTypeFont,
            size: Float,
        ): Float = printable(text, font).sumOf { font.width(font.glyph(it)) } * size / 1000f

        /** Emojis are left out; for another character the font doesn't have there is a question mark. */
        private fun printable(
            text: String,
            font: TrueTypeFont,
        ): String =
            text
                .filterNot { it.isSurrogate() || it == '\uFE0F' || it == '\u200D' }
                .map { if (it.isWhitespace()) ' ' else it }
                .map { if (font.glyph(it) == 0) '?' else it }
                .joinToString("")

        /** Up to three decimals with a point, whatever the language of the system. */
        private fun number(value: Float): String {
            val thousandths = (value * 1000).roundToInt()
            val sign = if (thousandths < 0) "-" else ""
            return "$sign${abs(thousandths) / 1000}.${(abs(thousandths) % 1000).toString().padStart(3, '0')}"
        }

        private fun hex(value: Int) = value.toString(16).padStart(4, '0')

        private fun utf16(text: String) = text.map { hex(it.code) }.joinToString("", "<feff", ">")
    }
}

/** The numbered objects a PDF file consists of, and the table at its end that says where each one starts. */
private class PdfObjects {
    private val objects = mutableListOf<List<ByteArray>>()

    /** The number of an object that [set] fills later. */
    fun reserve(): Int {
        objects += emptyList<ByteArray>()
        return objects.size
    }

    fun set(
        id: Int,
        body: String,
    ) {
        objects[id - 1] = listOf(body.encodeToByteArray())
    }

    fun add(body: String): Int = reserve().also { set(it, body) }

    fun stream(
        entries: String,
        data: ByteArray,
    ): Int {
        objects += listOf("<< $entries /Length ${data.size} >>\nstream\n".encodeToByteArray(), data, "\nendstream".encodeToByteArray())
        return objects.size
    }

    fun toBytes(
        root: Int,
        info: Int,
    ): ByteArray {
        val parts = mutableListOf("%PDF-1.5\n".encodeToByteArray())
        val starts =
            objects.mapIndexed { i, body ->
                val start = parts.sumOf { it.size }
                parts += "${i + 1} 0 obj\n".encodeToByteArray()
                parts += body
                parts += "\nendobj\n".encodeToByteArray()
                start
            }
        val table = parts.sumOf { it.size }
        val rows = starts.joinToString("") { "${it.toString().padStart(10, '0')} 00000 n \n" }
        parts +=
            (
                "xref\n0 ${objects.size + 1}\n0000000000 65535 f \n$rows" +
                    "trailer\n<< /Size ${objects.size + 1} /Root $root 0 R /Info $info 0 R >>\nstartxref\n$table\n%%EOF\n"
            ).encodeToByteArray()
        val file = ByteArray(parts.sumOf { it.size })
        parts.fold(0) { at, part -> (at + part.size).also { part.copyInto(file, at) } }
        return file
    }
}
