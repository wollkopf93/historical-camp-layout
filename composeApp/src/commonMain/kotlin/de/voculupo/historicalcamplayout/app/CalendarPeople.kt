package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.nightsText
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.calendar_camps
import lagerplaner.composeapp.generated.resources.calendar_camps_one
import lagerplaner.composeapp.generated.resources.calendar_everybody
import lagerplaner.composeapp.generated.resources.calendar_guests
import lagerplaner.composeapp.generated.resources.calendar_not_there
import lagerplaner.composeapp.generated.resources.calendar_partly
import lagerplaner.composeapp.generated.resources.calendar_pick_person
import lagerplaner.composeapp.generated.resources.calendar_there
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_people
import lagerplaner.composeapp.generated.resources.people_guest
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Somebody the calendar can be seen for. */
internal data class CalendarPerson(
    val id: String,
    val name: String,
    val isGuest: Boolean,
    val camps: Int,
) {
    fun isAt(camp: PlannerProject) = camp.campers.any { it.id == id && it.comes }
}

/** The group, then the guests, each with the number of their dated camps. */
internal fun calendarPeople(
    camps: List<PlannerProject>,
    crew: List<CrewMember>,
): List<CalendarPerson> {
    val dated = camps.filter { it.startDate != null }
    return crew.map { CalendarPerson(it.id, it.name, isGuest = false, CampPeople.campsOf(it.id, dated).size) } +
        CampPeople.guests(dated, crew).map { (guest, visits) -> CalendarPerson(guest.id, guest.name, isGuest = true, visits.size) }
}

/** "Alle Leute ▾" beside the month, so it is not mistaken for another row of months. */
@Composable
internal fun PersonPicker(
    people: List<CalendarPerson>,
    person: CalendarPerson?,
    onPick: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(Res.string.calendar_pick_person)
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = description }) {
            Icon(painterResource(Res.drawable.ic_people), null, modifier = Modifier.size(20.dp))
            Text(
                person?.name ?: stringResource(Res.string.calendar_everybody),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = 110.dp),
            )
            Icon(painterResource(Res.drawable.ic_chevron_right), null, modifier = Modifier.padding(start = 2.dp).size(18.dp).rotate(90f))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            val entry: @Composable (String?, String, String) -> Unit = { id, name, detail ->
                DropdownMenuItem(
                    text = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = {
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = {
                        open = false
                        onPick(id)
                    },
                    modifier = Modifier.widthIn(min = 220.dp).heightIn(min = 48.dp).semantics { selected = id == person?.id },
                )
            }
            entry(null, stringResource(Res.string.calendar_everybody), "")
            people.forEach {
                val detail =
                    when {
                        it.isGuest -> stringResource(Res.string.people_guest)
                        it.camps == 1 -> stringResource(Res.string.calendar_camps_one)
                        else -> stringResource(Res.string.calendar_camps, it.camps)
                    }
                entry(it.id, it.name, detail)
            }
        }
    }
}

/** Who comes to [camp], and who only for some nights; with a [person] chosen, whether they do. */
@Composable
internal fun ColumnScope.CampPeopleLines(
    camp: PlannerProject,
    person: CalendarPerson?,
) {
    val coming = CampPeople.coming(camp)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    if (person != null) {
        val nights =
            camp.campers
                .firstOrNull { it.id == person.id }
                ?.let { CampPeople.nightsOf(it, camp) }
                .orEmpty()
        val text =
            when {
                nights.isEmpty() -> stringResource(Res.string.calendar_not_there, person.name)
                else -> stringResource(Res.string.calendar_there, person.name, nightsText(camp, nights))
            }
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (nights.isEmpty()) quiet else MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    if (coming.isEmpty()) return
    val (guests, crew) = coming.partition { it.guest }
    val (whole, partly) = crew.partition { CampPeople.nightsOf(it, camp).size >= CampPeople.nightCount(camp) }
    Row(modifier = Modifier.padding(top = 4.dp)) {
        Text(peopleCount(coming.size), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 10.dp))
        if (whole.isNotEmpty()) Text(whole.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodySmall, color = quiet)
    }
    val exceptions = partly.map { stringResource(Res.string.calendar_partly, it.name, nightsText(camp, CampPeople.nightsOf(it, camp))) }
    val visitors =
        guests.map {
            if (CampPeople.hasNights(camp)) "${it.name} (${nightsText(camp, CampPeople.nightsOf(it, camp))})" else it.name
        }
    val lines =
        listOfNotNull(
            exceptions.ifEmpty { null }?.joinToString("; "),
            visitors.ifEmpty { null }?.let { stringResource(Res.string.calendar_guests, it.joinToString(", ")) },
        )
    lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = quiet) }
}
