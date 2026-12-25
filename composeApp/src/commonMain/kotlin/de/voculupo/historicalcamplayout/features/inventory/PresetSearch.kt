package de.voculupo.historicalcamplayout.features.inventory

import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.formerPresetNames
import kotlin.math.abs

// Tags that a whole family of tents shares.
private const val SAIL = "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail"
private const val ROUND = "Ritter, Rundzelt, Pavillon, Glockenzelt, Einmaster, Knight, Round"
private const val OVAL = "Ritter, Ovalzelt, Pavillon, Zweimaster, Knight"
private const val SQUARE = "Ritter, Pavillon, Viereckzelt, Knight, Square"
private const val VIKING = "Wikinger, Viking, Oseberg, A-Zelt, A-Frame, Keilzelt, Holzgestell, ohne Seile"
private const val SOLDIER = "Soldat, Landsknecht, Heerlager, Keilzelt, Soldier, ohne Seile"
private const val TRADER = "Händler, Marktstand, Verkaufszelt, Vordach, Porch, Sachsenzelt, Merchant, Marktform"
private const val CONE = "Einmastzelt, Spitzzelt, Rundzelt, Cone, ohne Seile"
private const val WEDGE = "A-Zelt, A-Frame, Firstzelt, Wedge"
private const val SAXON = "Geteld, Angelsachsen, Saxon"

/** Other words people use for a built-in tent, German and English. Finds and makers' model names belong here, not in the name. */
internal val presetSearchTags: Map<String, String> =
    mapOf(
        "saxon_2x4" to "$SAXON, klein, Eingang",
        "saxon_3x5" to "$SAXON, Jorvik, Eingang",
        "saxon_4x6" to "$SAXON, Jorvik, Eingang",
        "saxon_2x4_closed" to "$SAXON, klein, geschlossen",
        "saxon_3x5_closed" to "$SAXON, geschlossen",
        "saxon_4x6_closed" to "$SAXON, geschlossen",
        "saxon_niord_6" to "$SAXON, Niord, Eingang",
        "a_tent_2x3_basic" to WEDGE,
        "a_tent_2_5x3_full" to WEDGE,
        "a_tent_3x4_frame" to "$WEDGE, Wikinger, Viking",
        "a_tent_4x5_pro" to WEDGE,
        "oval_6x4" to "$OVAL, Burgund",
        "round_4" to ROUND,
        "round_3x3" to ROUND,
        "round_5" to ROUND,
        "sun_sail_6x6_flat" to "$SAIL, Dach",
        "sun_sail_6x6_diamond" to "$SAIL, diagonal",
        "sun_sail_6x2_flat" to "$SAIL, Dach",
        "sun_sail_6x2_folded" to "$SAIL, 4×2, Seiten geklappt",
        "sun_sail_5x5_flat" to "$SAIL, Dach",
        "sun_sail_5x5_diamond" to "$SAIL, diagonal",
        "sun_sail_5x3_flat" to "$SAIL, Dach",
        "sun_sail_4x6" to "$SAIL, Dach",
        "sun_sail_4x4_flat" to "$SAIL, Dach",
        "sun_sail_4x4_diamond" to "$SAIL, diagonal",
        "sun_sail_3x3_flat" to "$SAIL, Dach",
        "sun_sail_3x3_diamond" to "$SAIL, diagonal",
        "sun_sail_3x3_lean_to" to "$SAIL, Kröte, Schrägdach",
        "viking_3x2_7" to "$VIKING, Gokstad, klein",
        "viking_oseberg_large" to "$VIKING, groß, Schiffsgrab, Fund",
        "viking_oseberg_small" to "$VIKING, Schiffsgrab, Fund",
        "geteld_4x2_5" to "Sachsenzelt, Angelsachsen, Saxon, ohne Seile, klein",
        "geteld_5x3" to "Sachsenzelt, Angelsachsen, Saxon, ohne Seile, groß",
        "norman_6x3" to "Normannen, Norman, Geteld, Keilzelt, ohne Seile",
        "soldier_2_75x1_25" to "$SOLDIER, klein",
        "soldier_4x2_5" to "$SOLDIER, groß",
        "cone_3" to CONE,
        "cone_4" to CONE,
        "cone_5" to CONE,
        "pavilion_4" to ROUND,
        "pavilion_3x6" to OVAL,
        "pavilion_4x8" to OVAL,
        "pavilion_7x11" to "$OVAL, groß, Festzelt",
        "knight_square_3" to "$SQUARE, Herold, quadratisch, Marktform",
        "knight_square_4" to "$SQUARE, Herold, quadratisch, Marktform",
        "knight_square_5" to "$SQUARE, Herold, quadratisch, Marktform",
        "knight_square_6" to "$SQUARE, Herold, quadratisch, Marktform",
        "trader_4x2_5" to TRADER,
        "knight_rect_4x6" to "$SQUARE, Markward, rechteckig, Marktform",
        "knight_rect_5x8" to "$SQUARE, Markward, rechteckig, Marktform",
        "saxon_5x7" to "$SAXON, Jorvik, groß, Eingang, Marktform",
        "trader_4x6" to TRADER,
    )

private const val NUMBER = """\d+(?:[.,]\d+)?"""
private val SIZE = Regex("""($NUMBER)\s*(?:m\s*)?[x×*]\s*($NUMBER)(?:\s*m\b)?""")
private val ROPES = Regex("""(\d+|ohne|keine?|no|without)\s*(?:ab|spann)?(?:seile?n?|spannung(?:en)?|ropes?)(?![a-zäöüß])""")
private val LENGTH = Regex("""(?<=^|\s)($NUMBER)\s*m?(?=\s|$)""")
private val A_TENT = Regex("""(?<=^|\s)a[\s-]+(?=zelt|frame|tent)""")
private val WITHOUT = Regex("""(?<=^|\s)(ohne|without)(?=\s|$)""")
private val WITHOUT_THING = Regex("""(?:ohne|without) [a-zäöüß]+""")
private val SEPARATORS = Regex("""[\s,./()]+""")

/** Sizes in a name are rounded to 10 cm. */
private const val SIZE_TOLERANCE = 0.11f

/**
 * The [presets] that fit everything in [query], best match first: words of the name, search tag or former name (with one
 * typo if nothing fits exactly), a size in either order ("6x3"), one length ("4 m") or the ropes ("16 Seile", "no ropes").
 * A query looks through all [presets]; without one, those of [category] are left.
 */
internal fun searchPresets(
    presets: List<TentPreset>,
    names: Map<String, String>,
    query: String,
    category: PresetCategory = PresetCategory.ALL,
): List<TentPreset> {
    val whole = query.trim().lowercase()
    if (whole.isEmpty()) return presets.filter { category == PresetCategory.ALL || PresetCategory.of(it) == category }
    var text = whole

    val sizes = SIZE.findAll(text).map { it.breadthAndLength() }.toList()
    text = SIZE.replace(text, " ")
    val ropes = ROPES.find(text)?.let { it.groupValues[1].toIntOrNull() ?: 0 }
    text = ROPES.replace(text, " ")
    val lengths = LENGTH.findAll(text).map { it.groupValues[1].meters() }.toList()
    text = A_TENT.replace(LENGTH.replace(text, " "), "a")
    // "Vordach" should not bring up the tents "ohne Vordach".
    val askedWithout = WITHOUT.containsMatchIn(text)
    val terms = words(text)

    val hits =
        presets.mapNotNull { preset ->
            // What users call their own tents may look like a size: "Tent 2".
            if (preset.userModified && whole in names[preset.id].orEmpty().lowercase()) return@mapNotNull Hit(preset, -1, typo = false)
            val floor = floorSize(preset)
            val fits =
                (sizes.isEmpty() || sizes.any { near(it[0], floor[0]) && near(it[1], floor[1]) }) &&
                    lengths.all { length -> floor.any { near(it, length) } } &&
                    (ropes == null || ropes == preset.ropeAnchors.size)
            if (!fits) return@mapNotNull null

            fun shown(s: String) = s.lowercase().let { if (askedWithout) it else WITHOUT_THING.replace(it, " ") }
            val nameWords = words(shown("${preset.name} ${names[preset.id].orEmpty()}"))
            val tagWords = words(shown("${presetSearchTags[preset.id].orEmpty()} ${formerPresetNames[preset.id].orEmpty()}"))
            val ranks = terms.map { rank(it, nameWords, tagWords) ?: return@mapNotNull null }
            Hit(preset, ranks.sum(), typo = ranks.any { it >= TYPO_RANK })
        }
    return hits
        .filterNot { it.typo }
        .ifEmpty { hits }
        .sortedBy { it.rank }
        .map { it.preset }
}

/** In the alphabet of the shown [names], the same kind from small to large. */
internal fun List<TentPreset>.byName(names: Map<String, String>): List<TentPreset> =
    sortedWith(
        compareBy(
            { words(names.getValue(it.id).takeWhile { c -> !c.isDigit() }).joinToString(" ") },
            { floorSize(it)[0] },
            { floorSize(it)[1] },
            { names[it.id] },
        ),
    )

/** From small to large. */
internal fun List<TentPreset>.bySize(names: Map<String, String>): List<TentPreset> =
    byName(names).sortedBy { floorSize(it).let { (breadth, length) -> breadth * length } }

private class Hit(
    val preset: TentPreset,
    val rank: Int,
    val typo: Boolean,
)

private const val TYPO_RANK = 2

private fun rank(
    term: String,
    name: List<String>,
    tags: List<String>,
): Int? =
    when {
        name.any { contains(it, term) } -> 0
        tags.any { contains(it, term) } -> 1
        name.any { oneTypo(it, term) } -> TYPO_RANK
        tags.any { oneTypo(it, term) } -> TYPO_RANK + 1
        else -> null
    }

private fun contains(
    word: String,
    term: String,
) = if (term.length < 3) word.startsWith(term) else term in word

/** [term] is [word], or its beginning, with one letter missing, extra or wrong, or two neighbours swapped. */
private fun oneTypo(
    word: String,
    term: String,
): Boolean = term.length > 4 && (differsOnce(word, term) || differsOnce(word.take(term.length), term))

private fun differsOnce(
    a: String,
    b: String,
): Boolean {
    if (abs(a.length - b.length) > 1) return false
    val start = a.commonPrefixWith(b).length
    val restA = a.drop(start)
    val restB = b.drop(start)
    val end = restA.commonSuffixWith(restB).length
    val midA = restA.dropLast(end)
    val midB = restB.dropLast(end)
    return (midA.length <= 1 && midB.length <= 1) || (midA.length == 2 && midA.reversed() == midB)
}

private fun String.meters() = replace(',', '.').toFloat()

/** The two numbers of a [SIZE] match, the smaller one first. */
private fun MatchResult.breadthAndLength() = listOf(groupValues[1].meters(), groupValues[2].meters()).sorted()

private fun near(
    a: Float,
    b: Float,
) = abs(a - b) < SIZE_TOLERANCE

/** Breadth and length without a porch, as the name says them; without a size in the name, those of the footprint. */
private fun floorSize(preset: TentPreset): List<Float> =
    SIZE.find(preset.name.lowercase())?.breadthAndLength() ?: listOf(preset.widthMeters, preset.heightMeters).sorted()

/** Lower-case words with umlauts spelled out, so "Haendler" finds "Händler". "A-Frame" is one word. */
private fun words(text: String): List<String> =
    text
        .lowercase()
        .replace("ä", "ae")
        .replace("ö", "oe")
        .replace("ü", "ue")
        .replace("ß", "ss")
        .replace("-", "")
        .split(SEPARATORS)
        .filter { it.isNotEmpty() }
