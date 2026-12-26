package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The material list: what is counted from the plan, and the user's own entries. */
@OptIn(ExperimentalTestApi::class)
class MaterialsTest {
    private val presets = defaultPresets()
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private fun planner(vararg tents: Pair<String, Vec2>) =
        PlannerViewModel(InMemoryStorage()).apply {
            dismissStartCard()
            updateParcel(60f, 40f)
            tents.forEach { (id, at) -> placePresetAt(id, at) }
        }

    private val PlannerViewModel.project get() = uiState.value.project

    private fun PlannerViewModel.counted() = CampMaterials.count(project, presets)

    @Test
    fun countsTypesPegsAndRopes_lengthsRoundedUp() {
        val vm = planner("round_4" to Vec2(6f, 8f), "round_4" to Vec2(18f, 8f), "round_3x3" to Vec2(30f, 8f), "sun_sail_4x4_flat" to Vec2(45f, 28f))
        val counted = vm.counted()
        assertEquals(listOf("round_4" to 2, "round_3x3" to 1), counted.tents.map { it.presetId to it.count })
        assertEquals(listOf("sun_sail_4x4_flat" to 1), counted.sails.map { it.presetId to it.count })
        val ropes = vm.project.assets.flatMap { it.ropes }
        assertEquals(ropes.size, counted.pegCount)
        assertEquals(ropes.size, counted.ropeCount)
        // 24 ropes of 1.5 m and 10 of 1.3 m are the same bundle.
        assertTrue(counted.ropes.first { it.meters == 1.5f }.count >= 34)
        assertEquals(counted.ropes.sortedByDescending { it.meters }, counted.ropes)
    }

    @Test
    fun ropesSwitchedOffCount_removedOnesDoNot() {
        val vm = planner("round_4" to Vec2(6f, 8f))
        vm.toggleRopesForSelected()
        assertEquals(12, vm.counted().pegCount)
        vm.removeRopeFromSelected()
        assertEquals(11, vm.counted().pegCount)
    }

    @Test
    fun joinedSailsNeedFewerRopes() {
        val apart = planner("sun_sail_4x4_flat" to Vec2(10f, 10f), "sun_sail_4x4_flat" to Vec2(30f, 10f)).counted()
        val vm = planner("sun_sail_4x4_flat" to Vec2(10f, 10f), "sun_sail_4x4_flat" to Vec2(14f, 10f))
        val hidden = SailJoins.hiddenRopeIndices(vm.project, presets).values.sumOf { it.size }
        assertTrue(hidden > 0, "the sails are joined")
        assertEquals(apart.pegCount - hidden, vm.counted().pegCount)
    }

    @Test
    fun unknownTypesKeepTheirNameAndRopes() {
        val project = planner("round_4" to Vec2(6f, 8f)).project
        val counted = CampMaterials.count(project, presets.filterNot { it.id == "round_4" })
        assertEquals(project.assets.single().label, counted.tents.single().label)
        assertEquals(12, counted.pegCount)
    }

    @Test
    fun ownEntriesAreSaved_andOlderFilesOpenWithoutThem() {
        val items = listOf(MaterialItem("Stangen", 8), MaterialItem("Axt"))
        val text = PlannerProject(id = "a", materials = items).toJson()
        assertEquals(items, readCampFile(text)!!.camps.single().materials)
        assertEquals(emptyList(), readCampFile("""{"id":"a","name":"Alt"}""")!!.camps.single().materials)
    }

    @Test
    fun aTakenPlanBringsItsEntries_andKeepsTheOnesHere() {
        val camp = PlannerProject(materials = listOf(MaterialItem("Poles", 4)))
        val source = PlannerProject(materials = listOf(MaterialItem("poles ", 9), MaterialItem("Axe", 1)))
        assertEquals(listOf(MaterialItem("Poles", 4), MaterialItem("Axe", 1)), CampPlans.withPlanOf(camp, source).materials)
    }

    private fun DesktopComposeUiTest.click(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    /** Types into the field that has the cursor. */
    private fun DesktopComposeUiTest.type(text: String) {
        onNode(hasSetTextAction() and isFocused()).performTextInput(text)
        waitForIdle()
    }

    @Test
    fun polesAndOwnEntries_areOneUndoStep() =
        runDesktopComposeUiTest(width = 1600, height = 1000) {
            val vm = planner("round_4" to Vec2(6f, 8f))
            setContent { App(viewModel = vm) }
            waitForIdle()
            click(vm.project.name + " ▾")
            click("Material list")
            onNodeWithText("Pegs").assertExists()
            onNodeWithText("Poles").performScrollTo()
            click("Poles")
            type("14")
            onNodeWithText("Own entry").performScrollTo()
            click("Own entry")
            type("Axe")
            assertEquals(listOf(MaterialItem("Poles", 14), MaterialItem("Axe")), vm.project.materials)
            // Left empty, so it is gone when the list closes.
            onNodeWithText("Own entry").performScrollTo()
            click("Own entry")
            assertEquals(3, vm.project.materials.size)
            onNodeWithContentDescription("Close").performClick()
            waitForIdle()
            assertEquals(listOf(MaterialItem("Poles", 14), MaterialItem("Axe")), vm.project.materials)
            vm.undo()
            assertEquals(emptyList(), vm.project.materials)
            assertEquals(1, vm.project.assets.size)
        }

    @Test
    fun entriesCanBeDeleted() =
        runDesktopComposeUiTest(width = 1600, height = 1000) {
            val vm = planner()
            vm.editMaterials(listOf(MaterialItem("Poles", 14), MaterialItem("Axe", 1)))
            vm.finishMaterials()
            setContent { App(viewModel = vm) }
            waitForIdle()
            click(vm.project.name + " ▾")
            click("Material list")
            onNodeWithText("No tent on the plan yet", substring = true).assertExists()
            onAllNodes(hasSetTextAction() and hasText("Axe")).onLast().assertExists()
            onAllNodes(hasContentDescription("Delete entry")).onLast().performClick()
            waitForIdle()
            assertEquals(listOf(MaterialItem("Poles", 14)), vm.project.materials)
        }
}
