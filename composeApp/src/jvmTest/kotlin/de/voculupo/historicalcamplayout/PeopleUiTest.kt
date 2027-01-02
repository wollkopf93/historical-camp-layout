package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Entering people the way the user does: on the list, on a person's page and in the table of the year. */
@OptIn(ExperimentalTestApi::class)
class PeopleUiTest {
    private val storage =
        InMemoryStorage().apply {
            settings = AppSettings(crew = listOf(CrewMember("j", "Jule"), CrewMember("m", "Mara")))
        }

    private fun camp(id: String) =
        PlannerProject(
            id = id,
            name = id,
            startDate = LocalDate(2027, 5, 28),
            endDate = LocalDate(2027, 5, 30),
            assets =
                listOf(
                    PlacedAsset("t1", "round_4", position = Vec2(5f, 5f)),
                    PlacedAsset("t2", "saxon_3x5", position = Vec2(12f, 5f)),
                ),
            campers = listOf(Camper("j", "Jule")),
        )

    private fun app(
        width: Int,
        vararg camps: PlannerProject,
        test: DesktopComposeUiTest.(PlannerViewModel) -> Unit,
    ) = runDesktopComposeUiTest(width = width, height = 915) {
        camps.forEach(storage::saveProject)
        val vm = PlannerViewModel(storage)
        setContent { App(viewModel = vm, today = LocalDate(2027, 4, 1), isAndroid = width < 600) }
        waitForIdle()
        test(vm)
    }

    private fun DesktopComposeUiTest.press(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.typeNew(name: String) {
        onNode(hasSetTextAction()).performTextInput(name)
        onNodeWithContentDescription("Hinzufügen").performClick()
        waitForIdle()
    }

    private val PlannerViewModel.assets get() = uiState.value.project.assets

    private val PlannerViewModel.people get() =
        uiState.value.project.campers
            .associateBy { it.name }

    @Test
    fun aNewGuestHasAllNightsAndThenGetsTwoTents() =
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Person")
            typeNew("Ole")
            assertNull(vm.people.getValue("Ole").nights)
            assertTrue(vm.people.getValue("Ole").guest)
            // Straight from the page to the person.
            press("Ole")
            press("Ritterzelt rund 4 m")
            press("für alle Nächte")
            press("nur Sa auf So")
            press("Sachsenzelt 3×5 mit Vordach")
            assertEquals(listOf<String?>("t1", "t2"), (0..1).map { vm.people.getValue("Ole").tentOn(it) })
            // Both tents are called after them now.
            onAllNodesWithText("Oles Zelt").onFirst().performClick()
            waitForIdle()
            assertEquals(listOf<String?>("t1", "t1"), (0..1).map { vm.people.getValue("Ole").tentOn(it) })
        }

    @Test
    fun severalNewPeopleAreEnteredInARow() =
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Person")
            typeNew("Ole")
            press("Kind")
            typeNew("Ida")
            press("Gast")
            typeNew("Gerda")
            assertEquals(listOf(false, true, false), listOf("Ole", "Ida", "Gerda").map { vm.people.getValue(it).child })
            assertEquals(listOf(true, true, false), listOf("Ole", "Ida", "Gerda").map { vm.people.getValue(it).guest })
        }

    @Test
    fun aNewTentStandsAtOnce_andGetsAnOwnerAndAnotherType() =
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Zelt")
            onNode(hasSetTextAction()).performTextInput("rund 5")
            waitForIdle()
            press("Ritterzelt rund 5 m")
            val id = vm.assets.last().id
            assertEquals("round_5" to 3, vm.assets.last().presetId to vm.assets.size)
            onAllNodesWithText("Mara").onFirst().performClick()
            waitForIdle()
            assertEquals(
                listOf("Mara"),
                vm.assets
                    .last()
                    .own
                    ?.ownerNames,
            )
            onNode(hasSetTextAction()).performTextInput("Küche")
            press("Art des Zelts")
            onNode(hasSetTextAction()).performTextInput("rund 4")
            waitForIdle()
            press("Ritterzelt rund 4 m")
            assertEquals(Triple(id, "round_4", "Küche"), vm.assets.last().let { Triple(it.id, it.presetId, it.label) })
            val own = storage.settings!!.tents.single()
            assertEquals("round_4" to "Küche", own.presetId to own.name)
            press("Fertig")
            press("Küche")
            press("Vom Plan nehmen")
            assertEquals(2, vm.assets.size)
        }

    @Test
    fun aNewNameReachesTheGroupOnceTheBarIsClosed() =
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Jule")
            onNode(hasSetTextAction()).performTextReplacement("Julia")
            onAllNodesWithContentDescription("Schließen").onLast().performClick()
            waitForIdle()
            assertEquals(
                listOf("Julia", "Mara"),
                vm.uiState.value.crew
                    .map { it.name },
            )
            assertTrue("Julia" in vm.people)
        }

    @Test
    fun aNightIsTickedOnTheList() =
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Jule")
            onNodeWithContentDescription("Jule, Nacht Sa").performClick()
            waitForIdle()
            assertEquals(setOf(0), vm.people.getValue("Jule").nights)
        }

    @Test
    fun somebodyIsTappedAndThenTheirTent() =
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Person")
            press("Mara")
            press("Fertig")
            press("Mara")
            press("Sachsenzelt 3×5 mit Vordach")
            assertEquals("t2", vm.people.getValue("Mara").tentId)
            // The tent they are in already opens instead.
            press("Maras Zelt")
            onNodeWithText("Zeltname", ignoreCase = true).assertExists()
        }

    @Test
    fun theLastOwnerIsAskedAboutTheTent() {
        storage.settings = storage.settings!!.copy(tents = listOf(OwnTent("o", "round_4", owners = listOf(CrewMember("m", "Mara")))))
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Person")
            press("Mara")
            press("Fertig")
            assertEquals(3, vm.uiState.value.project.assets.size)
            press("Mara")
            press("Kommt nicht mit")
            press("Bleibt zu Hause")
            assertEquals(2, vm.uiState.value.project.assets.size)
            assertFalse(vm.people.getValue("Mara").comes)
        }
    }

    @Test
    fun aTentWhoseOwnerIsNotComingAsksForThem() {
        storage.settings = storage.settings!!.copy(tents = listOf(OwnTent("o", "round_4", owners = listOf(CrewMember("m", "Mara")))))
        app(411, camp("a")) { vm ->
            press("Zelte")
            press("Maras Zelt")
            press("Kommt mit")
            val asset =
                vm.uiState.value.project.assets
                    .first { it.own?.id == "o" }
            assertEquals(asset.id, vm.people.getValue("Mara").tentId)
        }
    }

    @Test
    fun outOfTheGroupIsAskedFirst() =
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Jule")
            press("Gast")
            assertEquals(2, vm.uiState.value.crew.size)
            onAllNodesWithText("Aus den Lagerleuten nehmen").onLast().performClick()
            waitForIdle()
            assertEquals(1, vm.uiState.value.crew.size)
        }

    @Test
    fun theGroupsTentsChangeHandsUnderMyCamps() {
        val mara = CrewMember("m", "Mara")
        storage.settings =
            storage.settings!!.copy(tents = listOf(OwnTent("o", "round_4", owners = listOf(mara)), OwnTent("p", "saxon_3x5")))
        // Two camps lead to the overview first.
        app(411, camp("a"), camp("b")) { vm ->
            press("Leute")
            press("Mara")
            press("Sachsenzelt 3×5 mit Vordach")
            assertEquals(listOf(emptyList(), listOf("Mara")), storage.settings!!.tents.map { it.ownerNames })
            onAllNodesWithContentDescription("Schließen").onLast().performClick()
            waitForIdle()
            press("Person")
            typeNew("Mara")
            onNodeWithText("Den Namen gibt es schon.").assertExists()
            onNode(hasSetTextAction()).performTextReplacement("Ida")
            onNodeWithContentDescription("Hinzufügen").performClick()
            waitForIdle()
            assertEquals(3, vm.uiState.value.crew.size)
            press("Fertig")
            press("Maras Zelt")
            press("Zelt löschen")
            onAllNodesWithText("Zelt löschen").onLast().performClick()
            waitForIdle()
            assertEquals(listOf("o"), storage.settings!!.tents.map { it.id })
        }
    }

    @Test
    fun theTableOfTheYearChangesACampThatIsNotOpen() =
        app(1440, camp("a"), camp("b")) { vm ->
            press("Wer ist dabei")
            onNodeWithContentDescription("Mara bei b").performClick()
            waitForIdle()
            press("alle Nächte")
            vm.camps.saveOpen()
            val people =
                storage.camps
                    .getValue("b")
                    .campers
                    .associateBy { it.name }
            assertNull(people.getValue("Mara").nights)
            assertFalse(
                storage.camps
                    .getValue("a")
                    .campers
                    .any { it.name == "Mara" },
            )
        }
}
