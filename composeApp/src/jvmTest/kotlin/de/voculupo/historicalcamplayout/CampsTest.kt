package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.CampsViewModel
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Several camps: switching, creating, copying and deleting never loses or mixes up a plan. */
@OptIn(ExperimentalTestApi::class)
class CampsTest {
    private val may = LocalDate(2027, 5, 6)

    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private fun storage(vararg names: String) =
        InMemoryStorage().apply { names.forEach { saveProject(PlannerProject(id = it, name = it, startDate = may, notes = "wood")) } }

    private val PlannerViewModel.state get() = uiState.value

    @Test
    fun oneCampOpensRightAway_severalShowTheOverview() {
        assertFalse(PlannerViewModel(storage("a")).state.showCamps)
        assertTrue(PlannerViewModel(storage("a", "b")).state.showCamps)
    }

    @Test
    fun anUntouchedNewPlanIsNotSaved() {
        val storage = storage("a", "b")
        PlannerViewModel(storage).apply {
            saveProject()
            camps.showOverview()
        }
        assertEquals(setOf("a", "b"), storage.camps.keys.toSet())
    }

    @Test
    fun switchingSavesTheOpenCamp_andUndoStaysWithinOne() {
        val storage = storage("a", "b")
        val vm = PlannerViewModel(storage)
        vm.camps.open("a")
        vm.placePresetAt("round_4", Vec2(5f, 5f))
        vm.camps.open("b")
        assertEquals(
            1,
            storage.camps
                .getValue("a")
                .assets.size,
        )
        assertFalse(vm.state.canUndo)
        vm.undo()
        assertEquals("b", vm.state.project.id)
        vm.camps.open("a")
        assertEquals(1, vm.state.project.assets.size)
    }

    @Test
    fun detailsOfAnotherCampDoNotTouchTheOpenOne() {
        val storage = storage("a", "b")
        val vm = PlannerViewModel(storage)
        vm.camps.open("a")
        vm.camps.saveDetails(
            vm.state.camps
                .first { it.id == "b" }
                .copy(name = "  Fair ", place = "Castle"),
        )
        assertEquals("a", vm.state.project.name)
        assertEquals("Fair" to "Castle", storage.camps.getValue("b").let { it.name to it.place })
    }

    @Test
    fun duplicateIsAnUndatedDraftWithTheNotes() {
        val storage = storage("a")
        val vm = PlannerViewModel(storage)
        vm.camps.duplicate("a", "(copy)")
        val copy = storage.camps.values.single { it.id != "a" }
        // The copy is what the user goes on with.
        assertEquals(copy.id to false, vm.uiState.value.run { project.id to showCamps })
        assertEquals("a (copy)", copy.name)
        assertEquals("wood", copy.notes)
        assertNull(copy.startDate)
        assertTrue(copy.isDraft)
    }

    @Test
    fun deletingTheOpenCampDoesNotBringItBack() {
        val storage = storage("a", "b")
        val vm = PlannerViewModel(storage)
        vm.camps.open("a")
        vm.camps.showOverview()
        vm.camps.delete("a")
        vm.saveProject()
        assertEquals(setOf("b"), storage.camps.keys.toSet())
        assertTrue(vm.state.showCamps)
    }

    @Test
    fun importOfAnUnchangedCampOpensTheOneThatIsHere() {
        val storage = storage("a", "b")
        val vm = PlannerViewModel(storage)
        storage.importResult = Result.success(storage.camps["a"])
        vm.camps.importFile()
        assertEquals(setOf("a", "b"), storage.camps.keys.toSet())
        assertEquals("a", vm.state.project.id)
        assertNull(vm.state.pendingImport)
    }

    @Test
    fun resetKeepsNameDateAndNotes() {
        val vm = PlannerViewModel(storage("a"))
        vm.placePresetAt("round_4", Vec2(5f, 5f))
        vm.resetProject()
        val camp = vm.state.project
        assertTrue(camp.assets.isEmpty())
        assertEquals(listOf("a", "a", may, "wood"), listOf(camp.id, camp.name, camp.startDate, camp.notes))
    }

    @Test
    fun theOverviewsViewModelSharesTheCampsWithThePlan() {
        val storage = storage("a", "b")
        val planner = PlannerViewModel(storage)
        val overview = CampsViewModel(planner.session)
        assertEquals(listOf(Screen.Camps), planner.state.backStack)

        overview.open("a")
        assertEquals("a", planner.state.project.id)
        assertEquals(listOf(Screen.Camps, Screen.Plan), planner.state.backStack, "Back leads to the overview")

        planner.camps.showOverview()
        overview.delete("b")
        assertEquals(listOf("a"), overview.currentState.camps.map { it.id })
        assertEquals(listOf(Screen.Camps), planner.state.backStack)
    }

    @Test
    fun createOpenAndDeleteThroughTheUi() {
        val storage = storage("Market", "Fair")
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val vm = PlannerViewModel(storage)
            setContent { App(viewModel = vm) }
            onNodeWithText("My camps").assertIsDisplayed()

            onNodeWithText("New camp").performClick()
            onNodeWithText("Create").assertIsNotEnabled()
            onNode(hasSetTextAction() and hasText("Name")).performTextInput("Autumn")
            onNodeWithText("Create").performClick()
            waitForIdle()
            assertEquals("Autumn", vm.state.project.name)
            assertFalse(vm.state.showCamps)

            onNodeWithContentDescription("Back to my camps").performClick()
            onNodeWithText("Autumn").assertIsDisplayed()
            onNodeWithContentDescription("More for Autumn").performClick()
            onNodeWithText("Delete").performClick()
            onNodeWithText("Delete “Autumn”?").assertIsDisplayed()
            onNodeWithText("Delete").performClick()
            onNodeWithText("Autumn").assertDoesNotExist()
        }
        assertEquals(setOf("Market", "Fair"), storage.camps.keys.toSet())
    }
}
