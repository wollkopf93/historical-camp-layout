package de.voculupo.historicalcamplayout

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.calendar_people
import lagerplaner.composeapp.generated.resources.calendar_people_one
import lagerplaner.composeapp.generated.resources.date_short
import lagerplaner.composeapp.generated.resources.months
import lagerplaner.composeapp.generated.resources.night_between
import lagerplaner.composeapp.generated.resources.night_title
import lagerplaner.composeapp.generated.resources.people_adults
import lagerplaner.composeapp.generated.resources.people_adults_one
import lagerplaner.composeapp.generated.resources.people_children
import lagerplaner.composeapp.generated.resources.people_children_one
import lagerplaner.composeapp.generated.resources.people_coming
import lagerplaner.composeapp.generated.resources.people_heads_kids
import lagerplaner.composeapp.generated.resources.people_homeless
import lagerplaner.composeapp.generated.resources.people_homeless_one
import lagerplaner.composeapp.generated.resources.people_not_coming
import lagerplaner.composeapp.generated.resources.person_all_nights
import lagerplaner.composeapp.generated.resources.person_nights_count
import lagerplaner.composeapp.generated.resources.weekdays
import lagerplaner.composeapp.generated.resources.weekdays_long
import org.jetbrains.compose.resources.StringArrayResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** More nights than this are counted, not listed: nobody reads a row of ten weekdays. */
private const val MAX_LISTED_NIGHTS = 4

@Composable
private fun weekday(
    date: LocalDate?,
    names: StringArrayResource,
): String = stringArrayResource(names).getOrElse((date ?: return "").dayOfWeek.isoDayNumber - 1) { "" }

/** "Fr" for the night from Friday to Saturday; with the day in a camp of more than a week, where weekdays repeat. */
@Composable
internal fun nightShort(
    camp: PlannerProject,
    night: Int,
): String {
    val date = CampPeople.dateOf(camp, night)
    val day = weekday(date, Res.array.weekdays)
    return if (CampPeople.nightCount(camp) > 7) "$day ${date?.day}" else day
}

/** "Fr auf Sa". */
@Composable
internal fun nightBetween(
    camp: PlannerProject,
    night: Int,
): String =
    stringResource(
        Res.string.night_between,
        weekday(CampPeople.dateOf(camp, night), Res.array.weekdays),
        weekday(CampPeople.dateOf(camp, night + 1), Res.array.weekdays),
    )

/** "Nacht von Freitag auf Samstag". */
@Composable
internal fun nightTitle(
    camp: PlannerProject,
    night: Int,
): String =
    stringResource(
        Res.string.night_title,
        weekday(CampPeople.dateOf(camp, night), Res.array.weekdays_long),
        weekday(CampPeople.dateOf(camp, night + 1), Res.array.weekdays_long),
    )

/** "29. Mai", the evening the night begins. */
@Composable
internal fun nightDate(
    camp: PlannerProject,
    night: Int,
): String {
    val date = CampPeople.dateOf(camp, night) ?: return ""
    return stringResource(Res.string.date_short, date.day, stringArrayResource(Res.array.months)[date.month.ordinal].take(3))
}

/** "alle Nächte", "Fr, Sa" or "5 von 9 Nächten"; a camp without nights only knows who comes. */
@Composable
internal fun nightsText(
    camp: PlannerProject,
    nights: List<Int>,
    all: String = stringResource(Res.string.person_all_nights),
): String {
    val count = CampPeople.nightCount(camp)
    return when {
        nights.isEmpty() -> stringResource(Res.string.people_not_coming)
        !CampPeople.hasNights(camp) -> stringResource(Res.string.people_coming)
        nights.size >= count -> all
        nights.size > MAX_LISTED_NIGHTS -> stringResource(Res.string.person_nights_count, nights.size, count)
        else -> nights.map { nightShort(camp, it) }.joinToString(", ")
    }
}

/** "4 Erwachsene, 2 Kinder", or only "6 Leute" while nobody is a child. */
@Composable
internal fun headsText(
    people: Int,
    children: Int,
): String {
    val adults = people - children
    if (children == 0) {
        return if (people == 1) stringResource(Res.string.calendar_people_one) else stringResource(Res.string.calendar_people, people)
    }
    val kids = if (children == 1) stringResource(Res.string.people_children_one) else stringResource(Res.string.people_children, children)
    if (adults == 0) return kids
    val grown = if (adults == 1) stringResource(Res.string.people_adults_one) else stringResource(Res.string.people_adults, adults)
    return stringResource(Res.string.people_heads_kids, grown, kids)
}

/** "Svea hat noch kein Zelt". */
@Composable
internal fun homelessText(names: List<String>): String =
    if (names.size == 1) {
        stringResource(Res.string.people_homeless_one, names[0])
    } else {
        stringResource(Res.string.people_homeless, names.size)
    }
