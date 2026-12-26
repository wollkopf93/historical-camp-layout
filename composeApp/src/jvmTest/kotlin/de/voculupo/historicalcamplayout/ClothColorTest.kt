package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Cloth colors of placed tents, and open areas drawn by hand. */
class ClothColorTest {
    private val vm = PlannerViewModel(InMemoryStorage())

    private val tents get() = vm.uiState.value.project.assets

    private fun request() =
        AutoSetupRequest(
            parcel = Parcel(30f, 22f),
            tentPresetIds = listOf("round_4", "saxon_4x6"),
            sailPresetIds = emptyList(),
            visitorSide = VisitorSide.BOTTOM,
        )

    @Test
    fun colorAndStripes_areNeverTheSame_andUndoTakesThemBack() {
        vm.placePresetAt("round_4", Vec2(6f, 6f))
        vm.setSelectedColor(ClothColor.WHITE)
        vm.setSelectedStripes(ClothColor.RED)
        assertEquals(ClothColor.WHITE to ClothColor.RED, tents[0].color to tents[0].stripes)
        vm.setSelectedColor(ClothColor.RED)
        assertNull(tents[0].stripes)
        vm.undo()
        assertEquals(ClothColor.WHITE to ClothColor.RED, tents[0].color to tents[0].stripes)
    }

    @Test
    fun aLockedTent_canBeColored() {
        vm.placePresetAt("round_4", Vec2(6f, 6f))
        vm.toggleLockSelected()
        vm.setSelectedColor(ClothColor.BLUE)
        assertEquals(ClothColor.BLUE, tents[0].color)
    }

    @Test
    fun colors_surviveTheFileAndANewAutoSetup() {
        vm.autoSetup(request())
        val round = tents.single { it.presetId == "round_4" }
        vm.setSelection(setOf(round.id))
        vm.setSelectedColor(ClothColor.BLACK)
        vm.setSelectedStripes(ClothColor.LINEN)
        val project = vm.uiState.value.project
        assertEquals(project, PlannerJson.json.decodeFromString<PlannerProject>(project.toJson()))

        vm.autoSetup(request())
        val again = tents.single { it.presetId == "round_4" }
        assertEquals(ClothColor.BLACK to ClothColor.LINEN, again.color to again.stripes)
        assertEquals(round.label, again.label)
        assertEquals(ClothColor.LINEN, tents.single { it.presetId == "saxon_4x6" }.color)
    }

    @Test
    fun aTentInAnOpenArea_isAWarning_inANoGoZoneAnError() {
        vm.placePresetAt("round_4", Vec2(6f, 6f))
        val id = tents[0].id
        vm.addBlockZone(Vec2(4f, 4f), Vec2(8f, 8f))
        assertTrue(id in vm.uiState.value.hardCollisionAssetIds)
        vm.editSelectedZone { it.copy(kind = FreeAreaKind.CUSTOM) }
        assertFalse(id in vm.uiState.value.hardCollisionAssetIds)
        assertTrue(id in vm.uiState.value.warningAssetIds)
    }
}
