package de.voculupo.historicalcamplayout.features.application

/** What a PDF needs to know about a font file (TrueType outlines): which glyph a character has and how wide it is. */
internal class TrueTypeFont(
    val bytes: ByteArray,
) {
    private val tables: Map<String, Int> =
        (0 until u16(4)).associate { i ->
            val entry = 12 + 16 * i
            bytes.decodeToString(entry, entry + 4) to u32(entry + 8)
        }
    private val unitsPerEm = u16(table("head") + 18)
    private val wideGlyphs = u16(table("hhea") + 34)
    private val characters = characterTable()

    /** Left, bottom, right and top of the largest glyph, like the other measures in thousandths of the font size. */
    val box: List<Int> = List(4) { perMille(s16(table("head") + 36 + 2 * it)) }
    val ascent: Int = perMille(s16(table("hhea") + 4))
    val descent: Int = perMille(s16(table("hhea") + 6))

    /** Zero, the font's "missing" sign, when it has no glyph for [char]. */
    fun glyph(char: Char): Int {
        val segments = u16(characters + 6) / 2
        val ends = characters + 14
        val starts = ends + 2 * segments + 2
        val deltas = starts + 2 * segments
        val offsets = deltas + 2 * segments
        val segment = (0 until segments).firstOrNull { u16(ends + 2 * it) >= char.code } ?: return 0
        val start = u16(starts + 2 * segment)
        if (char.code < start) return 0
        val delta = u16(deltas + 2 * segment)
        val offsetAt = offsets + 2 * segment
        val offset = u16(offsetAt)
        if (offset == 0) return (char.code + delta) and 0xFFFF
        val glyph = u16(offsetAt + offset + 2 * (char.code - start))
        return if (glyph == 0) 0 else (glyph + delta) and 0xFFFF
    }

    /** In thousandths of the font size. The last glyphs share one width. */
    fun width(glyph: Int): Int = perMille(u16(table("hmtx") + 4 * minOf(glyph, wideGlyphs - 1)))

    /** The table for characters up to U+FFFF (format 4), which every font for Windows has. */
    private fun characterTable(): Int {
        val cmap = table("cmap")
        return (0 until u16(cmap + 2)).map { cmap + u32(cmap + 4 + 8 * it + 4) }.first { u16(it) == 4 }
    }

    private fun table(name: String) = tables.getValue(name)

    private fun perMille(units: Int) = units * 1000 / unitsPerEm

    private fun u8(at: Int) = bytes[at].toInt() and 0xFF

    private fun u16(at: Int) = (u8(at) shl 8) or u8(at + 1)

    private fun s16(at: Int) = u16(at).toShort().toInt()

    private fun u32(at: Int) = (u16(at) shl 16) or u16(at + 2)
}
