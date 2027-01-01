package de.voculupo.historicalcamplayout

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.date_short
import lagerplaner.composeapp.generated.resources.months
import lagerplaner.composeapp.generated.resources.night_between
import lagerplaner.composeapp.generated.resources.night_title
import lagerplaner.composeapp.generated.resources.people_coming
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

/** "Svea hat noch kein Zelt". */
@Composable
internal fun homelessText(names: List<String>): String =
    if (names.size == 1) {
        stringResource(Res.string.people_homeless_one, names[0])
    } else {
        stringResource(Res.string.people_homeless, names.size)
    }
