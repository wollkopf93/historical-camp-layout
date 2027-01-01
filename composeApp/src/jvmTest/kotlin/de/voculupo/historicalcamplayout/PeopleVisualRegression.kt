package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import kotlin.test.Test

/** Who comes, for which nights and into which tent: lists, plan, calendar and the table of the year. See [VisualRegression]. */
@OptIn(ExperimentalTestApi::class)
abstract class PeopleVisualRegression : VisualRegression() {
    private val group = listOf("Julian", "Mara", "Hannes", "Runa", "Falk").map { CrewMember(it.lowercase(), it) }

    protected fun PlannerProject.withPeople(): PlannerProject {
        val tents = CampPeople.tents(this, defaultPresets()).map { (_, asset, _) -> asset.id }
        return copy(
            campers =
                listOf(
                    Camper("julian", "Julian", tentId = tents[0], tentSince = 1),
                    Camper("mara", "Mara", tentId = tents[0], tentSince = 2),
                    Camper("hannes", "Hannes", nights = setOf(1), tentId = tents[1], tentSince = 3),
                    Camper("runa", "Runa", tentId = tents[1], tentSince = 4, moves = mapOf(1 to tents[2])),
                    Camper("ole", "Ole", guest = true, nights = setOf(1)),
                ),
        )
    }

    /** Two nights, Friday to Sunday. */
    protected fun market() = planned("Burgfest", LocalDate(2027, 5, 28), LocalDate(2027, 5, 30), CampStatus.APPLIED).withPeople()

    protected fun withPeople() = saved(market()) { settings = AppSettings(crew = group) }

    protected fun year() =
        saved(
            planned("Frühlingsmarkt", LocalDate(2027, 5, 7), LocalDate(2027, 5, 9), CampStatus.SETTLED)
                .let { it.copy(campers = listOf(Camper("julian", "Julian"), Camper("falk", "Falk", nights = setOf(0)))) },
            market(),
            planned("Erntefest", LocalDate(2027, 9, 10), LocalDate(2027, 9, 12)),
        ) { settings = AppSettings(crew = group) }

    protected fun DesktopComposeUiTest.openPeople() = press("Leute")

    protected fun PlannerViewModel.selectTent(name: String) =
        setSelection(
            setOf(
                uiState.value.project.campers
                    .first { it.name == name }
                    .tentId!!,
            ),
        )
}

/** Phones: the list, a person, a tent and the plan of a night. */
@OptIn(ExperimentalTestApi::class)
class PeoplePhoneVisualRegressionTest : PeopleVisualRegression() {
    /** What the tent is stays in view beside the name of its people. */
    @Test
    fun phoneTentSelected() = phone("tent-people-selected", withPeople()) { it.selectTent("Julian") }

    @Test
    fun phonePeople() = phone("people", withPeople()) { openPeople() }

    @Test
    fun phonePeopleEmpty() = phone("people-empty") { openPeople() }

    @Test
    fun phoneNewGuest() =
        phone("people-new-guest", withPeople()) {
            openPeople()
            press("Gast hinzufügen")
        }

    @Test
    fun phonePerson() =
        phone("person", withPeople()) {
            openPeople()
            press("Mara")
        }

    /** Another tent for the second night. */
    @Test
    fun phonePersonPerNight() =
        phone("person-per-night", withPeople()) {
            openPeople()
            press("Runa")
        }

    @Test
    fun phoneTentWithPeople() =
        phone("tent-people", withPeople()) {
            it.selectTent("Julian")
            settle()
            press("Julians Zelt")
            onNodeWithText("Schlafplätze").performScrollTo()
        }

    @Test
    fun phoneNightPlan() =
        phone("night-plan", withPeople()) {
            it.campers.showNights(NightView(1))
        }

    @Test
    fun phoneShareNames() =
        phone("share-names", withPeople()) {
            press("Mehr")
            onAllNodesWithText("Export Datei").onLast().performScrollTo().performClick()
        }
}

/** The calendar with people, the group and the table of the year. */
@OptIn(ExperimentalTestApi::class)
class PeopleCalendarVisualRegressionTest : PeopleVisualRegression() {
    @Test
    fun phoneCrew() = phone("crew", year()) { press("Leute") }

    @Test
    fun phoneCalendarWithPeople() = phone("calendar-people", year()) { press("Kalender") }

    @Test
    fun phoneCalendarOfOnePerson() =
        phone("calendar-person", year()) {
            press("Kalender")
            pressIcon("Leute auswählen")
            onNode(hasText("Falk") and hasAnyAncestor(isPopup())).performClick()
        }

    @Test
    fun phoneCalendarPicker() =
        phone("calendar-picker", year()) {
            press("Kalender")
            pressIcon("Leute auswählen")
        }

    @Test
    fun desktopCalendarWithPeople() = desktop("calendar-people", year())

    @Test
    fun desktopYearTable() = desktop("year-table", year()) { press("Wer ist dabei") }
}

/** The panel, the plan of a night and the group on the desktop. */
@OptIn(ExperimentalTestApi::class)
class PeopleDesktopVisualRegressionTest : PeopleVisualRegression() {
    @Test
    fun desktopNames() = desktop("people-names", withPeople()) { press("Namen") }

    @Test
    fun desktopPeople() = desktop("people", withPeople()) { openPeople() }

    @Test
    fun desktopNightPlan() =
        desktop("night-plan", withPeople()) {
            it.campers.showNights(NightView(1))
            it.selectTent("Julian")
        }

    @Test
    fun desktopCrew() =
        desktop("crew", year()) {
            press("Wer ist dabei")
            press("Gruppe bearbeiten")
        }
}
