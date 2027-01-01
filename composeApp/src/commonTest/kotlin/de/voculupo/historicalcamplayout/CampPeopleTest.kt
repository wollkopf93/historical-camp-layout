package de.voculupo.historicalcamplayout

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Who is there in which night, and in which tent. */
class CampPeopleTest {
    private val presets = defaultPresets()
    private val first = PlacedAsset("t1", "round_4", position = Vec2(5f, 5f), sleeps = 2)
    private val second = PlacedAsset("t2", "saxon_3x5", position = Vec2(12f, 5f))
    private val julian = Camper("j", "Julian", tentId = "t1", tentSince = 1)
    private val mara = Camper("m", "Mara", tentId = "t1", tentSince = 2)

    /** Thursday to Sunday, three nights. */
    private fun camp(vararg campers: Camper) =
        PlannerProject(
            id = "c",
            startDate = LocalDate(2027, 5, 6),
            endDate = LocalDate(2027, 5, 9),
            assets = listOf(first, second),
            campers = campers.toList(),
        )

    @Test
    fun aCampOfOneDayAndOneWithoutADateAskOnlyWhetherSomebodyComes() {
        val day = camp().copy(endDate = null)
        assertEquals(listOf(3, 1, 1), listOf(camp(), day, camp().copy(startDate = null, endDate = null)).map(CampPeople::nightCount))
        assertEquals(listOf(true, false), listOf(camp(), day).map(CampPeople::hasNights))
    }

    @Test
    fun allNightsStayAll_whenTheCampGetsLonger() {
        val longer = CampPeople.withDates(camp(julian), LocalDate(2027, 5, 5), LocalDate(2027, 5, 9))
        assertEquals(listOf(0, 1, 2, 3), CampPeople.nightsOf(longer.campers.single(), longer))
    }

    @Test
    fun chosenNightsKeepTheirDate_andGoWithTheirDay() {
        val guest = julian.copy(nights = setOf(1, 2), moves = mapOf(2 to "t2"))
        val earlier = CampPeople.withDates(camp(guest), LocalDate(2027, 5, 5), LocalDate(2027, 5, 9)).campers.single()
        assertEquals(setOf(2, 3), earlier.nights)
        assertEquals(mapOf<Int, String?>(3 to "t2"), earlier.moves)
        val shorter = CampPeople.withDates(camp(guest), LocalDate(2027, 5, 6), LocalDate(2027, 5, 8)).campers.single()
        assertEquals(setOf(1), shorter.nights)
        assertTrue(shorter.moves.isEmpty())
    }

    @Test
    fun aCampInAnotherWeekKeepsTheSecondNightTheSecond() {
        val moved = CampPeople.withDates(camp(julian.copy(nights = setOf(1))), LocalDate(2027, 6, 10), LocalDate(2027, 6, 13))
        assertEquals(setOf(1), moved.campers.single().nights)
    }

    @Test
    fun somebodyCanSleepInAnotherTentTheNextNight() {
        val camp = camp(julian.copy(moves = mapOf(1 to "t2")), mara)

        fun names(
            tent: String,
            night: Int?,
        ) = CampPeople.sleepers(camp, tent, night).map { it.name }
        assertEquals(listOf("Julian", "Mara"), names("t1", 0))
        assertEquals(listOf("Mara"), names("t1", 1))
        assertEquals(listOf("Julian"), names("t2", 1))
        assertEquals(listOf("Julian"), names("t2", null))
        assertEquals(emptyList(), names("t2", 2))
    }

    @Test
    fun tentsAreCalledAfterTheFirstPerson_unlessNamedByHand() {
        val camp = camp(mara, julian)
        assertEquals(mapOf("t1" to "Julian"), CampPeople.namesakes(camp, presets))
        val named = camp.copy(assets = listOf(first.copy(label = "Küche"), second))
        assertTrue(CampPeople.namesakes(named, presets).isEmpty())
    }

    @Test
    fun tooManyInOneNight_isSaidForThatNight() {
        val guest = Camper("o", "Ole", guest = true, nights = setOf(2), tentId = "t1", tentSince = 3)
        val issue = CampPeople.issues(camp(julian, mara, guest), presets).single()
        assertEquals(IssueKind.TENT_OVERFULL, issue.kind)
        assertEquals(listOf(2, 3, 2), listOf(issue.night, issue.sleepers, issue.places))
        assertTrue(!issue.isError)
        // Not together in the same night: two places are enough for three people.
        val apart = camp(julian.copy(nights = setOf(0)), mara, guest)
        assertTrue(CampPeople.issues(apart, presets).isEmpty())
    }

    @Test
    fun withoutATent_isOnlySaidOnceTentsAreGivenOut() {
        val ole = Camper("o", "Ole")
        assertTrue(CampPeople.issues(camp(ole), presets).isEmpty())
        val issue = CampPeople.issues(camp(julian, ole), presets).single()
        assertEquals(IssueKind.NO_TENT to listOf("Ole"), issue.kind to issue.people)
        // One night left open counts too, a tent that is gone as well.
        assertEquals(listOf("Julian"), CampPeople.homeless(camp(julian.copy(moves = mapOf(0 to null)))).map { it.name })
        assertEquals(listOf("Julian"), CampPeople.homeless(camp(julian).copy(assets = listOf(second))).map { it.name })
    }

    @Test
    fun theGroupIsListedFirst_whoeverIsNotOnTheListDoesNotCome() {
        val crew = listOf(CrewMember("m", "Mara"), CrewMember("j", "Julian"))
        val listed = CampPeople.listed(camp(Camper("o", "Ole", guest = true), julian), crew)
        assertEquals(listOf("Mara", "Julian", "Ole"), listed.map { it.name })
        assertEquals(listOf(false, true, true), listed.map { it.comes })
    }

    @Test
    fun nextTimeTheGroupIsInAgainAndGuestsAreNot() {
        val crew = listOf(CrewMember("j", "Julian"), CrewMember("m", "Mara"))
        val before = camp(julian.copy(nights = setOf(0), moves = mapOf(0 to "t2")), Camper("o", "Ole", guest = true))
        val next = CampPeople.nextTime(before, crew)
        assertEquals(listOf("Julian" to "t1", "Mara" to null), next.map { it.name to it.tentId })
        assertTrue(next.all { it.nights == null && it.moves.isEmpty() })
    }

    @Test
    fun applicationsSayTheTypedNumber_elseThePeopleOnTheList() {
        assertEquals(2, CampPeople.headCount(camp(julian, mara, Camper("o", "Ole", nights = emptySet()))))
        assertEquals(9, CampPeople.headCount(camp(julian).copy(people = 9)))
        assertNull(CampPeople.headCount(camp()))
    }
}
