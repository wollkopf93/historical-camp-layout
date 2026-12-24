package de.voculupo.historicalcamplayout

import kotlin.test.Test
import kotlin.test.assertEquals

class PresetNamesTest {
    private val saxon = defaultPresets().first { it.id == "saxon_4x6" }
    private val tent = PlacedAsset(id = "a", presetId = saxon.id, position = Vec2(5f, 5f))

    @Test
    fun storedDefaultLabel_followsAppLanguage() {
        assertEquals("Saxon tent 4×6 with porch", assetDisplayLabel(tent.copy(label = saxon.name), "Saxon tent 4×6 with porch"))
        assertEquals("Saxon tent 4×6 with porch", assetDisplayLabel(tent.copy(label = ""), "Saxon tent 4×6 with porch"))
    }

    @Test
    fun labelsOfOlderCamps_followTheNewName() {
        val old = tent.copy(presetId = "oval_6x4", label = "Speichenrad 6x4")
        assertEquals("Ritterzelt oval 4×6", assetDisplayLabel(old, "Ritterzelt oval 4×6"))
        val otherTent = tent.copy(label = "Speichenrad 6x4") // the user typed it for a different tent
        assertEquals("Speichenrad 6x4", assetDisplayLabel(otherTent, saxon.name))
    }

    @Test
    fun typedLabel_staysAsTyped() {
        assertEquals("Küche", assetDisplayLabel(tent.copy(label = "Küche"), "Saxon tent 4×6 with porch"))
    }
}
