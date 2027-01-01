package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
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

    private val PlannerViewModel.people get() =
        uiState.value.project.campers
            .associateBy { it.name }

    @Test
    fun aNewGuestHasAllNightsAndThenGetsTwoTents() =
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Leute dazuholen")
            press("Jemand Neues")
            onNode(hasSetTextAction()).performTextInput("Ole")
            press("Hinzufügen")
            assertNull(vm.people.getValue("Ole").nights)
            assertTrue(vm.people.getValue("Ole").guest)
            press("Fertig")
            press("Ole")
            press("Mehr zur Person")
            onNodeWithText("1  Ritterzelt rund 4 m").performScrollTo().performClick()
            waitForIdle()
            onNodeWithText("Je Nacht").performScrollTo().performClick()
            waitForIdle()
            onNodeWithText("2  Sachsenzelt 3×5 mit Vordach").performScrollTo().performClick()
            waitForIdle()
            assertEquals(listOf<String?>("t1", "t2"), (0..1).map { vm.people.getValue("Ole").tentOn(it) })
            onNodeWithText("Immer gleich").performScrollTo().performClick()
            waitForIdle()
            assertEquals(listOf<String?>("t1", "t1"), (0..1).map { vm.people.getValue("Ole").tentOn(it) })
        }

    @Test
    fun aNewNameReachesTheGroupOnceThePageIsLeft() =
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Jule")
            press("Mehr zur Person")
            onNode(hasSetTextAction()).performTextReplacement("Julia")
            onNodeWithText("Fertig").performScrollTo().performClick()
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
            press("Leute dazuholen")
            press("Mara")
            press("Fertig")
            press("Mara")
            press("Sachsenzelt 3×5 mit Vordach")
            assertEquals("t2", vm.people.getValue("Mara").tentId)
            press("Maras Zelt")
        }

    @Test
    fun theLastOwnerIsAskedAboutTheTent() {
        storage.settings = storage.settings!!.copy(tents = listOf(OwnTent("o", "round_4", owners = listOf(CrewMember("m", "Mara")))))
        app(411, camp("a")) { vm ->
            press("Leute")
            press("Leute dazuholen")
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
            press("Mehr zur Person")
            press("Gast")
            assertEquals(2, vm.uiState.value.crew.size)
            onAllNodesWithText("Aus den Lagerleuten nehmen").onLast().performClick()
            waitForIdle()
            assertEquals(1, vm.uiState.value.crew.size)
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
