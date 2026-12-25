package de.voculupo.historicalcamplayout.features.inventory

import de.voculupo.historicalcamplayout.defaultPresets
import de.voculupo.historicalcamplayout.formerPresetNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PresetSearchTest {
    private val presets = defaultPresets()
    private val names = presets.associate { it.id to it.name }

    private fun find(query: String) = searchPresets(presets, names, query).map { it.id }

    private fun assertFinds(
        query: String,
        vararg ids: String,
    ) = assertEquals(ids.toSet(), find(query).toSet(), "\"$query\"")

    @Test
    fun everyTentHasTagsAndItsOwnName() {
        assertEquals(presets.map { it.id }.toSet(), presetSearchTags.keys)
        assertEquals(presets.size, presets.map { it.name }.toSet().size)
    }

    @Test
    fun findsByTag() {
        val viking = arrayOf("viking_3x2_7", "viking_oseberg_small", "viking_oseberg_large")
        assertFinds("Oseberg", *viking)
        assertFinds("viking", *viking, "a_tent_3x4_frame")
        listOf("a-frame", "A Zelt", "a-zelt").forEach {
            assertFinds(it, *viking, "a_tent_3x4_frame", "a_tent_2x3_basic", "a_tent_2_5x3_full", "a_tent_4x5_pro")
        }
        assertFinds("kröte", "sun_sail_3x3_lean_to")
        assertFinds("niord", "saxon_niord_6")
    }

    @Test
    fun findsBySizeInEitherOrder() {
        listOf("3x6", "6x3", "3 × 6 m", "6 m x 3 m").forEach { assertFinds(it, "norman_6x3", "pavilion_3x6") }
        assertFinds("2.5x4", "geteld_4x2_5", "soldier_4x2_5", "trader_4x2_5")
        assertFinds("5,3", "viking_oseberg_small", "viking_oseberg_large")
        assertFinds("rund 4m", "pavilion_4", "round_4", "cone_4")
        assertFinds("sonnensegel 6x4", "sun_sail_4x6")
    }

    @Test
    fun findsByRopes() {
        val ropeless = presets.filter { it.ropeAnchors.isEmpty() }.map { it.id }.toTypedArray()
        listOf("ohne Seile", "keine Abspannung", "no ropes").forEach { assertFinds(it, *ropeless) }
        assertFinds("ritterzelt 26 seile", "pavilion_4x8")
        assertFinds("round 12 ropes", "round_4")
    }

    @Test
    fun vordach_isNotTheTentsWithoutOne() {
        assertTrue(find("vordach").none { it.endsWith("_closed") })
        assertFinds("ohne vordach", "saxon_2x4_closed", "saxon_3x5_closed", "saxon_4x6_closed")
    }

    @Test
    fun forgivesOneTypoOnlyWhenNothingFits() {
        assertEquals(find("ritterzelt").toSet(), find("rittrzelt").toSet())
        assertEquals(find("händler").toSet(), find("haendler").toSet())
        assertFinds("segel 3x3", "sun_sail_3x3_flat", "sun_sail_3x3_diamond", "sun_sail_3x3_lean_to")
        assertFinds("xyz")
    }

    @Test
    fun findsEveryTentByFormerAndCurrentName() {
        formerPresetNames.forEach { (id, name) -> assertTrue(id in find(name), "\"$name\" finds $id, not ${find(name)}") }
        names.forEach { (id, name) -> assertEquals(id, find(name).firstOrNull(), "\"$name\"") }
    }

    /** A number in the name of an own tent is no length; another tent that happens to have it comes later. */
    @Test
    fun findsOwnTentsWithANumberInTheirName() {
        val own = presets.first { it.id == "saxon_4x6" }.copy(id = "own", name = "Zelt 2", userModified = true)
        val found = searchPresets(presets + own, names + ("own" to own.name), "zelt 2")
        assertEquals("own", found.first().id)
    }

    @Test
    fun onlyOwnTentsAreOther() = assertTrue(presets.none { PresetCategory.of(it) == PresetCategory.OTHER })

    @Test
    fun byName_sameKindGoesFromSmallToLarge() {
        val wedges = presets.shuffled().filter { it.id.startsWith("a_tent") }.byName(names)
        assertEquals(listOf("a_tent_2x3_basic", "a_tent_2_5x3_full", "a_tent_3x4_frame", "a_tent_4x5_pro"), wedges.map { it.id })
        val kinds = presets.byName(names).map { names.getValue(it.id).takeWhile { c -> !c.isDigit() } }.distinct()
        assertEquals(kinds.sorted(), kinds)
    }

    @Test
    fun bySize_startsWithTheSmallest() {
        val sorted = presets.shuffled().bySize(names).map { it.id }
        assertEquals("soldier_2_75x1_25", sorted.first())
        assertEquals("pavilion_7x11", sorted.last())
    }
}
