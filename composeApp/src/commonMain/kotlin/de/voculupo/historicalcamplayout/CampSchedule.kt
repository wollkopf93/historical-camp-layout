package de.voculupo.historicalcamplayout

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** The overview list: the next settled camp on top, the rest by year, undated ones, templates, then the past. */
data class CampOverview(
    val next: PlannerProject?,
    val years: List<Pair<Int, List<PlannerProject>>>,
    val undated: List<PlannerProject>,
    val past: List<PlannerProject>,
    val templates: List<PlannerProject>,
)

/** A camp's stretch within one calendar week; columns 0 (Monday) to 6, [lane] stacks overlapping camps. */
data class CalendarBar(
    val camp: PlannerProject,
    val firstColumn: Int,
    val lastColumn: Int,
    val lane: Int,
    val begins: Boolean,
    val ends: Boolean,
)

data class CalendarWeek(
    val monday: LocalDate,
    val bars: List<CalendarBar>,
)

object CampSchedule {
    fun overview(
        camps: List<PlannerProject>,
        today: LocalDate,
    ): CampOverview {
        val (templates, real) = camps.partition { it.template }
        val (dated, undated) = real.partition { it.startDate != null }
        val (past, coming) = dated.sortedBy { it.startDate }.partition { it.lastDay!! < today }
        val next = coming.firstOrNull { !it.draft }
        return CampOverview(
            next = next,
            years = (coming - setOfNotNull(next)).groupBy { it.startDate!!.year }.toList(),
            undated = undated.sortedBy { it.name },
            past = past.reversed(),
            templates = templates.sortedBy { it.name },
        )
    }

    /** Where the calendar begins: the month of the oldest camp, or this month without past camps. */
    fun firstMonth(
        camps: List<PlannerProject>,
        today: LocalDate,
    ): LocalDate = (camps.mapNotNull { it.startDate } + today).min().let { LocalDate(it.year, it.month, 1) }

    fun inMonth(
        camps: List<PlannerProject>,
        firstOfMonth: LocalDate,
    ): List<PlannerProject> {
        val nextMonth = firstOfMonth + DatePeriod(months = 1)
        return camps.filter { it.startDate != null && it.startDate < nextMonth && it.lastDay!! >= firstOfMonth }.sortedBy { it.startDate }
    }

    /** The weeks that touch the month, Monday first. */
    fun weeks(
        camps: List<PlannerProject>,
        firstOfMonth: LocalDate,
    ): List<CalendarWeek> {
        val nextMonth = firstOfMonth + DatePeriod(months = 1)
        val dated = camps.filter { it.startDate != null }.sortedBy { it.startDate }
        return generateSequence(
            firstOfMonth.minus(firstOfMonth.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY),
        ) { it.plus(7, DateTimeUnit.DAY) }
            .takeWhile { it < nextMonth }
            .map { monday -> CalendarWeek(monday, bars(dated, monday)) }
            .toList()
    }

    private fun bars(
        dated: List<PlannerProject>,
        monday: LocalDate,
    ): List<CalendarBar> {
        val laneEnds = mutableListOf<Int>()
        return dated.mapNotNull { camp ->
            val from = monday.daysUntil(camp.startDate!!)
            val to = monday.daysUntil(camp.lastDay!!)
            if (from > 6 || to < 0) return@mapNotNull null
            val first = from.coerceAtLeast(0)
            val last = to.coerceAtMost(6)
            val lane = laneEnds.indexOfFirst { it < first }.takeIf { it >= 0 } ?: laneEnds.size.also { laneEnds += last }
            laneEnds[lane] = last
            CalendarBar(camp, first, last, lane, begins = from >= 0, ends = to <= 6)
        }
    }
}
