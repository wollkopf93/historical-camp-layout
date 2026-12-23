package de.voculupo.historicalcamplayout

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class CampScheduleTest {
    private fun camp(
        name: String,
        start: String? = null,
        end: String? = null,
        draft: Boolean = false,
    ) = PlannerProject(
        id = name,
        name = name,
        startDate = start?.let(LocalDate::parse),
        endDate = end?.let(LocalDate::parse),
        draft = draft,
    )

    private val camps =
        listOf(
            camp("summer", "2027-07-23", "2027-08-01"),
            camp("idea"),
            camp("maybe", "2027-05-01", "2027-05-02", draft = true),
            camp("market", "2027-05-06", "2027-05-09"),
            camp("next year", "2028-05-06"),
            camp("old", "2026-10-02", "2026-10-04"),
            camp("older", "2026-07-24", "2026-08-02"),
        )

    private fun names(camps: List<PlannerProject>) = camps.map { it.name }

    @Test
    fun overview_nextIsTheFirstSettledCamp_restByYear() {
        val o = CampSchedule.overview(camps, LocalDate(2026, 12, 21))
        assertEquals("market", o.next?.name)
        assertEquals(listOf(2027 to listOf("maybe", "summer"), 2028 to listOf("next year")), o.years.map { it.first to names(it.second) })
        assertEquals(listOf("idea"), names(o.undated))
        assertEquals(listOf("old", "older"), names(o.past))
    }

    @Test
    fun aCampIsPastOnlyAfterItsLastDay() {
        assertEquals("market", CampSchedule.overview(camps, LocalDate(2027, 5, 9)).next?.name)
        assertEquals("summer", CampSchedule.overview(camps, LocalDate(2027, 5, 10)).next?.name)
    }

    @Test
    fun theCalendarBeginsWithTheOldestCamp_orThisMonth() {
        val today = LocalDate(2026, 12, 21)
        assertEquals(LocalDate(2026, 7, 1), CampSchedule.firstMonth(camps, today))
        assertEquals(LocalDate(2026, 12, 1), CampSchedule.firstMonth(camps.filter { "old" !in it.name }, today))
    }

    @Test
    fun weeks_startOnMonday_andSplitACampAcrossThem() {
        val july = CampSchedule.weeks(camps, LocalDate(2027, 7, 1))
        assertEquals(LocalDate(2027, 6, 28), july.first().monday)
        assertEquals(5, july.size)
        val (first, second) = july.flatMap { it.bars }
        assertEquals(listOf(4, 6, true, false), listOf(first.firstColumn, first.lastColumn, first.begins, first.ends))
        assertEquals(listOf(0, 6, false, true), listOf(second.firstColumn, second.lastColumn, second.begins, second.ends))
        assertEquals(listOf("summer"), names(CampSchedule.inMonth(camps, LocalDate(2027, 8, 1))))
    }

    @Test
    fun overlappingCampsGetTheirOwnLane_andLanesAreReused() {
        val week =
            CampSchedule
                .weeks(
                    listOf(
                        camp("a", "2027-05-03", "2027-05-05"),
                        camp("b", "2027-05-05", "2027-05-06"),
                        camp("c", "2027-05-06", "2027-05-09"),
                    ),
                    LocalDate(2027, 5, 1),
                )[1]
        assertEquals(listOf("a" to 0, "b" to 1, "c" to 0), week.bars.map { it.camp.name to it.lane })
    }
}
