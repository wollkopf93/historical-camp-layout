package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.nightBetween
import de.voculupo.historicalcamplayout.nightDate
import de.voculupo.historicalcamplayout.nightsText
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.people_coming
import lagerplaner.composeapp.generated.resources.people_crew
import lagerplaner.composeapp.generated.resources.people_edit_crew
import lagerplaner.composeapp.generated.resources.people_guests
import lagerplaner.composeapp.generated.resources.people_total
import lagerplaner.composeapp.generated.resources.person_all_nights
import lagerplaner.composeapp.generated.resources.year_all
import lagerplaner.composeapp.generated.resources.year_cell
import lagerplaner.composeapp.generated.resources.year_empty
import lagerplaner.composeapp.generated.resources.year_hint
import lagerplaner.composeapp.generated.resources.year_next
import lagerplaner.composeapp.generated.resources.year_nobody
import lagerplaner.composeapp.generated.resources.year_previous
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val NameWidth = 132.dp
private val MinCampWidth = 116.dp

/** A year's camps side by side and the people below each other: who is at which one, for which nights. */
@Composable
internal fun YearTable(
    camps: List<PlannerProject>,
    crew: List<CrewMember>,
    campers: Campers,
    year: Int,
    onYear: (Int) -> Unit,
    onEditCrew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown =
        remember(camps, year) { camps.filter { !it.template && it.startDate?.year == year }.sortedBy { it.startDate } }
    // Whoever was in the table when it opened stays until it closes, so that no row goes while its nights are being ticked.
    val seen = remember(year) { CampPeople.guests(shown, crew).map { (guest, _) -> guest.id }.toSet() }
    val guests =
        remember(shown, crew, seen) {
            val members = crew.map { it.id }.toSet()
            shown
                .flatMap { it.campers }
                .filter { it.id !in members && (it.comes || it.id in seen) }
                .distinctBy { it.id }
                .sortedBy { it.name.lowercase() }
                .map { CrewMember(it.id, it.name, it.child) }
        }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onYear(year - 1) }) {
                Icon(painterResource(Res.drawable.ic_chevron_right), stringResource(Res.string.year_previous), Modifier.rotate(180f))
            }
            Text(year.toString(), style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { onYear(year + 1) }) {
                Icon(painterResource(Res.drawable.ic_chevron_right), stringResource(Res.string.year_next))
            }
            Box(modifier = Modifier.weight(1f))
            TextButton(onClick = onEditCrew) { Text(stringResource(Res.string.people_edit_crew)) }
        }
        val missing =
            when {
                shown.isEmpty() -> Res.string.year_empty
                crew.isEmpty() && guests.isEmpty() -> Res.string.year_nobody
                else -> null
            }
        if (missing != null) {
            Text(
                stringResource(missing),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            return@Column
        }
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            BoxWithConstraints(modifier = Modifier.padding(16.dp)) {
                // Spread over the window while they fit, else they scroll sideways.
                val width = maxOf(MinCampWidth, (maxWidth - NameWidth) / shown.size)
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    HeaderRow(shown, width)
                    Group(stringResource(Res.string.people_crew), crew, shown, width, campers)
                    Group(stringResource(Res.string.people_guests), guests, shown, width, campers)
                    TableRow(shown, width, { Text(stringResource(Res.string.people_total), style = MaterialTheme.typography.titleSmall) }) {
                        Text(peopleCount(CampPeople.coming(it).size), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        Text(
            stringResource(Res.string.year_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun TableRow(
    camps: List<PlannerProject>,
    width: Dp,
    first: @Composable () -> Unit,
    cell: @Composable (PlannerProject) -> Unit,
) {
    Row(modifier = Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.width(NameWidth).padding(horizontal = 8.dp)) { first() }
        camps.forEach { camp -> Box(modifier = Modifier.width(width), contentAlignment = Alignment.Center) { cell(camp) } }
    }
}

@Composable
private fun HeaderRow(
    camps: List<PlannerProject>,
    width: Dp,
) = TableRow(camps, width, {}) { camp ->
    Column(
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(camp.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            campDates(camp).removeSuffix(" ${camp.lastDay?.year}"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        Text(stringResource(camp.status.label), style = MaterialTheme.typography.labelSmall, color = camp.status.color, maxLines = 1)
    }
}

@Composable
private fun ColumnScope.Group(
    title: String,
    people: List<CrewMember>,
    camps: List<PlannerProject>,
    width: Dp,
    campers: Campers,
) {
    if (people.isEmpty()) return
    val line = Modifier.width(NameWidth + width * camps.size)
    HorizontalDivider(modifier = line, color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
    )
    people.forEach { person ->
        TableRow(
            camps,
            width,
            { Text(person.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        ) {
            NightsCell(person, it, onChange = { nights -> campers.setNightsAt(it.id, person.id, nights) })
        }
        HorizontalDivider(modifier = line, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** "alle", "Fr, Sa" or "–"; a click opens the nights to tick. */
@Composable
private fun NightsCell(
    person: CrewMember,
    camp: PlannerProject,
    onChange: (Set<Int>) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val nights =
        camp.campers
            .firstOrNull { it.id == person.id }
            ?.let { CampPeople.nightsOf(it, camp) }
            .orEmpty()
    val all = (0 until CampPeople.nightCount(camp)).toSet()
    val colors = MaterialTheme.colorScheme
    val description = stringResource(Res.string.year_cell, person.name, camp.name)
    Box {
        Surface(
            onClick = { open = true },
            shape = CircleShape,
            color =
                if (nights.isEmpty()) {
                    Color.Transparent
                } else if (nights.size == all.size) {
                    colors.secondary
                } else {
                    colors.secondaryContainer
                },
            contentColor =
                if (nights.isEmpty()) {
                    colors.onSurfaceVariant
                } else if (nights.size == all.size) {
                    colors.onSecondary
                } else {
                    colors.onSecondaryContainer
                },
            modifier = Modifier.semantics { contentDescription = description },
        ) {
            Box(modifier = Modifier.heightIn(min = 30.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (nights.isEmpty()) "–" else nightsText(camp, nights, all = stringResource(Res.string.year_all)),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            if (CampPeople.hasNights(camp)) {
                NightCheck(stringResource(Res.string.person_all_nights), nights.size == all.size) { onChange(if (it) all else emptySet()) }
                HorizontalDivider()
                all.forEach { night ->
                    NightCheck("${nightBetween(camp, night)}, ${nightDate(camp, night)}", night in nights) {
                        onChange(if (it) nights.toSet() + night else nights.toSet() - night)
                    }
                }
            } else {
                NightCheck(stringResource(Res.string.people_coming), nights.isNotEmpty()) { onChange(if (it) all else emptySet()) }
            }
        }
    }
}

@Composable
private fun NightCheck(
    label: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .toggleable(on, role = Role.Checkbox, onValueChange = onChange)
                .heightIn(min = 44.dp)
                .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(on, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
