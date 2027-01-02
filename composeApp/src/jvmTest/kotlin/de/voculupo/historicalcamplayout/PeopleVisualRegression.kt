package de.voculupo.historicalcamplayout

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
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

    private val owners =
        listOf(
            "Julian,Mara,Finn*,Ida*",
            "Edda,Tilo,Jonte*",
            "Runa,Hannes",
            "Falk",
            "Svea,Ole,Mika*",
            "Gerda",
            "Bero,Wiebke",
            "Arne",
            "Sigrun",
            "Knut",
        )

    private val bigTents =
        owners.mapIndexed { i, names ->
            val types = listOf("saxon_4x6", "saxon_3x5", "round_5", "a_tent_3x4_frame")
            val family = names.split(",").map { CrewMember(it.trim('*').lowercase(), it.trim('*'), child = '*' in it) }
            val name = mapOf(0 to "Familie Weber", 4 to "Familie Lorenz")[i].orEmpty()
            OwnTent("own-$i", types[i % types.size], name, family)
        }

    /** Twenty people in ten tents, four of them children. */
    protected fun bigCamp(
        /** Three of the tents are at home with their people, one couple among them. */
        someAtHome: Boolean = false,
        /** With a second camp the app starts with the overview. */
        another: Boolean = false,
    ) = saved(
        *listOfNotNull(if (another) planned("Erntefest", LocalDate(2027, 9, 10), LocalDate(2027, 9, 12)) else null).toTypedArray(),
        planned("Hansetage", LocalDate(2027, 5, 27), LocalDate(2027, 5, 30), CampStatus.SETTLED).let { camp ->
            val here = bigTents.withIndex().filterNot { (i, _) -> someAtHome && i in 6..8 }
            val people = here.flatMap { (i, tent) -> tent.owners.map { it to "t$i" } }
            camp.copy(
                parcel = Parcel(40f, 40f),
                blockZones = emptyList(),
                assets =
                    here.map { (i, tent) ->
                        PlacedAsset("t$i", tent.presetId, tent.name, Vec2(6f + i % 4 * 9f, 6f + i / 4 * 10f), own = tent)
                    },
                campers =
                    people.map { (it, tentId) ->
                        val nights = setOf(1, 2).takeIf { _ -> it.name == "Hannes" }
                        Camper(it.id, it.name, nights = nights, tentId = tentId, tentSince = 1, child = it.child)
                    } + Camper("jella", "Jella", guest = true, nights = setOf(2)),
            )
        },
    ) { settings = AppSettings(crew = bigTents.flatMap { it.owners }, tents = bigTents) }

    protected fun DesktopComposeUiTest.openPeople() = press("Leute")

    /** In its list; the middle of the card may be one of its people. */
    protected fun DesktopComposeUiTest.openTent(name: String) {
        onNodeWithText(name).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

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
    fun phoneFetch() =
        phone("people-fetch", bigCamp(someAtHome = true)) {
            openPeople()
            press("Person")
            onNode(hasSetTextAction()).performTextInput("Jorun")
            pressIcon("Hinzufügen")
        }

    @Test
    fun phoneManyPeople() = phone("people-many", bigCamp()) { openPeople() }

    /** The tents light up as places to move to, and the bar holds all there is to say about a person. */
    @Test
    fun phoneMoving() =
        phone("people-moving", bigCamp()) {
            openPeople()
            press("Hannes")
        }

    /** Another tent for one night only. */
    @Test
    fun phoneMovingForANight() =
        phone("people-moving-night", withPeople()) {
            openPeople()
            onAllNodesWithText("Runa").onFirst().performClick()
            settle()
            press("für alle Nächte")
        }

    @Test
    fun phoneLeaving() =
        phone("people-leaving", bigCamp()) {
            openPeople()
            press("Gerda")
            press("Kommt nicht mit")
        }

    @Test
    fun phoneTentPage() =
        phone("people-tent", bigCamp()) {
            openPeople()
            openTent("Familie Weber")
        }

    /** Everybody the tent could belong to. */
    @Test
    fun phoneNewTent() =
        phone("people-tent-new", bigCamp()) {
            openPeople()
            press("Zelt")
            onNode(hasSetTextAction()).performTextInput("rund 4")
            settle()
            press("Ritterzelt rund 4 m")
        }

    @Test
    fun phoneTentTypes() =
        phone("people-tent-types", bigCamp(someAtHome = true)) {
            openPeople()
            press("Zelt")
        }

    @Test
    fun phoneOwnersOfATent() =
        phone("own-tent-owners", bigCamp()) {
            it.selectTent("Mara")
            settle()
            press("Familie Weber")
            onNodeWithText("Gehört").performScrollTo().performClick()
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
            onAllNodesWithText("Als Datei speichern").onLast().performScrollTo().performClick()
        }
}

/** The calendar with people, the group and the table of the year. */
@OptIn(ExperimentalTestApi::class)
class PeopleCalendarVisualRegressionTest : PeopleVisualRegression() {
    @Test
    fun phoneCrew() = phone("crew", year()) { press("Leute") }

    @Test
    fun phoneCrewOfMany() =
        phone("crew-many", bigCamp(another = true)) {
            press("Leute")
            press("Hannes")
        }

    @Test
    fun phoneCrewTent() =
        phone("crew-tent", bigCamp(another = true)) {
            press("Leute")
            openTent("Familie Weber")
        }

    @Test
    fun phoneNewMember() =
        phone("crew-new", year()) {
            press("Leute")
            press("Person")
        }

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
    fun desktopManyPeople() = desktop("people-many", bigCamp()) { openPeople() }

    /** The group's tents below its people. */
    @Test
    fun desktopOurTents() =
        desktop("our-tents", bigCamp()) {
            openPeople()
            onNodeWithText("Lagerleute bearbeiten").performScrollTo().performClick()
        }

    @Test
    fun desktopTentPage() =
        desktop("people-tent", bigCamp()) {
            openPeople()
            openTent("Familie Weber")
        }

    /** The group's tents that are not pitched come first in the list of tents. */
    @Test
    fun desktopTentList() = desktop("own-tent-list", bigCamp()) { it.campers.leave("gerda", takingTents = true) }
}
