package de.voculupo.historicalcamplayout.features.inventory

import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.formerPresetNames
import kotlin.math.abs

/** Other words people use for a built-in tent, German and English. Finds and makers' model names belong here, not in the name. */
internal val presetSearchTags: Map<String, String> =
    mapOf(
        "saxon_2x4" to "Geteld, Angelsachsen, Saxon, klein, Eingang",
        "saxon_3x5" to "Geteld, Angelsachsen, Saxon, Jorvik, Eingang",
        "saxon_4x6" to "Geteld, Angelsachsen, Saxon, Jorvik, Eingang",
        "saxon_2x4_closed" to "Geteld, Angelsachsen, Saxon, klein, geschlossen",
        "saxon_3x5_closed" to "Geteld, Angelsachsen, Saxon, geschlossen",
        "saxon_4x6_closed" to "Geteld, Angelsachsen, Saxon, geschlossen",
        "saxon_niord_6" to "Geteld, Angelsachsen, Saxon, Niord, Eingang",
        "a_tent_2x3_basic" to "A-Zelt, A-Frame, Firstzelt, Wedge",
        "a_tent_2_5x3_full" to "A-Zelt, A-Frame, Firstzelt, Wedge",
        "a_tent_3x4_frame" to "A-Zelt, A-Frame, Firstzelt, Wedge, Wikinger, Viking",
        "a_tent_4x5_pro" to "A-Zelt, A-Frame, Firstzelt, Wedge",
        "oval_6x4" to "Ritter, Ovalzelt, Pavillon, Zweimaster, Knight, Burgund",
        "round_4" to "Ritter, Rundzelt, Pavillon, Glockenzelt, Einmaster, Knight, Round",
        "round_3x3" to "Ritter, Rundzelt, Pavillon, Glockenzelt, Einmaster, Knight, Round",
        "round_5" to "Ritter, Rundzelt, Pavillon, Glockenzelt, Einmaster, Knight, Round",
        "sun_sail_6x6_flat" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, Dach",
        "sun_sail_6x6_diamond" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, diagonal",
        "sun_sail_6x2_flat" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, Dach",
        "sun_sail_6x2_folded" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, 4×2, Seiten geklappt",
        "sun_sail_5x5_flat" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, Dach",
        "sun_sail_5x5_diamond" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, diagonal",
        "sun_sail_5x3_flat" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, Dach",
        "sun_sail_4x6" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, Dach",
        "sun_sail_4x4_flat" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, Dach",
        "sun_sail_4x4_diamond" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, diagonal",
        "sun_sail_3x3_flat" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, Dach",
        "sun_sail_3x3_diamond" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, diagonal",
        "sun_sail_3x3_lean_to" to "Plane, Tarp, Sonnenschutz, Sonnendach, Sun sail, Kröte, Schrägdach",
        "viking_3x2_7" to "Wikinger, Viking, Oseberg, A-Zelt, A-Frame, Keilzelt, Holzgestell, ohne Seile, Gokstad, klein",
        "viking_oseberg_large" to "Wikinger, Viking, Oseberg, A-Zelt, A-Frame, Keilzelt, Holzgestell, ohne Seile, groß, Schiffsgrab, Fund",
        "viking_oseberg_small" to "Wikinger, Viking, Oseberg, A-Zelt, A-Frame, Keilzelt, Holzgestell, ohne Seile, Schiffsgrab, Fund",
        "geteld_4x2_5" to "Sachsenzelt, Angelsachsen, Saxon, ohne Seile, klein",
        "geteld_5x3" to "Sachsenzelt, Angelsachsen, Saxon, ohne Seile, groß",
        "norman_6x3" to "Normannen, Norman, Geteld, Keilzelt, ohne Seile",
        "soldier_2_75x1_25" to "Soldat, Landsknecht, Heerlager, Keilzelt, Soldier, ohne Seile, klein",
        "soldier_4x2_5" to "Soldat, Landsknecht, Heerlager, Keilzelt, Soldier, ohne Seile, groß",
        "cone_3" to "Einmastzelt, Spitzzelt, Rundzelt, Cone, ohne Seile",
        "cone_4" to "Einmastzelt, Spitzzelt, Rundzelt, Cone, ohne Seile",
        "cone_5" to "Einmastzelt, Spitzzelt, Rundzelt, Cone, ohne Seile",
        "pavilion_4" to "Ritter, Rundzelt, Pavillon, Glockenzelt, Einmaster, Knight, Round",
        "pavilion_3x6" to "Ritter, Ovalzelt, Pavillon, Zweimaster, Knight",
        "pavilion_4x8" to "Ritter, Ovalzelt, Pavillon, Zweimaster, Knight",
        "pavilion_7x11" to "Ritter, Ovalzelt, Pavillon, Zweimaster, Knight, groß, Festzelt",
        "knight_square_3" to "Ritter, Pavillon, Viereckzelt, Knight, Square, Herold, quadratisch, Marktform",
        "knight_square_4" to "Ritter, Pavillon, Viereckzelt, Knight, Square, Herold, quadratisch, Marktform",
        "knight_square_5" to "Ritter, Pavillon, Viereckzelt, Knight, Square, Herold, quadratisch, Marktform",
        "knight_square_6" to "Ritter, Pavillon, Viereckzelt, Knight, Square, Herold, quadratisch, Marktform",
        "trader_4x2_5" to "Händler, Marktstand, Verkaufszelt, Vordach, Porch, Sachsenzelt, Merchant, Marktform",
        "knight_rect_4x6" to "Ritter, Pavillon, Viereckzelt, Knight, Square, Markward, rechteckig, Marktform",
        "knight_rect_5x8" to "Ritter, Pavillon, Viereckzelt, Knight, Square, Markward, rechteckig, Marktform",
        "saxon_5x7" to "Geteld, Angelsachsen, Saxon, Jorvik, groß, Eingang, Marktform",
        "trader_4x6" to "Händler, Marktstand, Verkaufszelt, Vordach, Porch, Sachsenzelt, Merchant, Marktform",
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
 */
internal fun searchPresets(
    presets: List<TentPreset>,
    names: Map<String, String>,
    query: String,
): List<TentPreset> {
    val whole = query.trim().lowercase()
    if (whole.isEmpty()) return presets
    var text = whole

    val sizes = SIZE.findAll(text).map { listOf(it.groupValues[1].meters(), it.groupValues[2].meters()).sorted() }.toList()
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

private fun near(
    a: Float,
    b: Float,
) = abs(a - b) < SIZE_TOLERANCE

/** Breadth and length without a porch, as the name says them; without a size in the name, those of the footprint. */
private fun floorSize(preset: TentPreset): List<Float> =
    (
        SIZE.find(preset.name.lowercase())?.let { listOf(it.groupValues[1].meters(), it.groupValues[2].meters()) }
            ?: listOf(preset.widthMeters, preset.heightMeters)
    ).sorted()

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
