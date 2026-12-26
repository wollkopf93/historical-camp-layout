package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What users type and which files they open: names keep their spaces, broken files never crash the app. */
class ProjectInputTest {
    /** Parcel that can't exist, zoom of 0: what a hand-edited or broken file can contain. */
    private val broken =
        PlannerProject(
            parcel = Parcel(widthMeters = -3f, heightMeters = 99_999f),
            pixelsPerMeter = 0f,
            assets = listOf(PlacedAsset(id = "a", presetId = "round_4", position = Vec2(2f, 2f))),
        )

    private fun PlannerProject.isUsable() =
        parcel.widthMeters in 0.5f..Parcel.MAX_METERS &&
            parcel.heightMeters in 0.5f..Parcel.MAX_METERS &&
            pixelsPerMeter in PlannerDomainOps.MIN_PIXELS_PER_METER..PlannerDomainOps.MAX_PIXELS_PER_METER

    @Test
    fun typingATentName_keepsTheSpaceBeforeTheNextWord() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.placePresetAt("round_4", Vec2(5f, 5f))

        fun label() =
            vm.uiState.value.project.assets
                .single()
                .label
        vm.setSelectedLabel("")
        // Like the text field: each keystroke sends what it shows (the stored label) plus the new character.
        "Mein Zelt".forEach { vm.setSelectedLabel(label() + it) }

        assertEquals("Mein Zelt", label())
    }

    @Test
    fun importingABrokenProject_isMadeSafeInsteadOfCrashing() {
        val storage = InMemoryStorage().apply { importResult = Result.success(broken) }
        val vm = PlannerViewModel(storage)
        vm.camps.importFile()

        val project = vm.uiState.value.project
        assertTrue(project.isUsable(), "parcel ${project.parcel}, zoom ${project.pixelsPerMeter}")
        assertEquals(1, project.assets.size)
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun startingWithABrokenSavedProject_isMadeSafeInsteadOfCrashing() {
        val storage = InMemoryStorage().apply { saved = broken }

        assertTrue(
            PlannerViewModel(storage)
                .uiState.value.project
                .isUsable(),
        )
    }

    @Test
    fun unreadableImport_tellsTheUserAndKeepsTheProject() {
        val storage = InMemoryStorage()
        val vm = PlannerViewModel(storage)
        vm.placePresetAt("round_4", Vec2(5f, 5f))
        storage.importResult = Result.success(null)
        vm.camps.importFile()

        assertEquals(Notice.IMPORT_FAILED, vm.uiState.value.notice)
        assertEquals(1, vm.uiState.value.project.assets.size)
        vm.dismissNotice()
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun cancelledImport_changesNothing() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.camps.importFile()

        assertNull(vm.uiState.value.notice)
    }
}
