package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.Camper
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.homelessText
import de.voculupo.historicalcamplayout.nightShort
import de.voculupo.historicalcamplayout.nightsText
import de.voculupo.historicalcamplayout.rememberAssetNames
import de.voculupo.historicalcamplayout.rememberHiddenTypes
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_check
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_map
import lagerplaner.composeapp.generated.resources.ic_warning
import lagerplaner.composeapp.generated.resources.people
import lagerplaner.composeapp.generated.resources.people_add
import lagerplaner.composeapp.generated.resources.people_add_crew
import lagerplaner.composeapp.generated.resources.people_add_guest
import lagerplaner.composeapp.generated.resources.people_all
import lagerplaner.composeapp.generated.resources.people_crew
import lagerplaner.composeapp.generated.resources.people_edit_crew
import lagerplaner.composeapp.generated.resources.people_empty
import lagerplaner.composeapp.generated.resources.people_guests
import lagerplaner.composeapp.generated.resources.people_no_tent
import lagerplaner.composeapp.generated.resources.people_not_coming
import lagerplaner.composeapp.generated.resources.people_of
import lagerplaner.composeapp.generated.resources.people_on_plan
import lagerplaner.composeapp.generated.resources.people_some_nights_no_tent
import lagerplaner.composeapp.generated.resources.people_total
import lagerplaner.composeapp.generated.resources.person_night_label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** More nights than these have no room beside the name; then the row says them in words. */
private const val MAX_NIGHT_BUTTONS = 4

/**
 * Who comes to the open camp, for which nights and into which tent; with a [personId] that person's page instead.
 * Phones show it in a sheet, the desktop as a [table] beside the tool rail.
 */
@Composable
internal fun PeoplePane(
    state: PlannerUiState,
    campers: Campers,
    personId: String?,
    onPerson: (String?) -> Unit,
    onEditCrew: () -> Unit,
    modifier: Modifier = Modifier,
    table: Boolean = false,
    /** Null where the plan is in view anyway. */
    onShowOnPlan: ((night: Int?) -> Unit)? = null,
) {
    val camp = state.project
    val listed = remember(camp.campers, state.crew) { CampPeople.listed(camp, state.crew) }
    val person = listed.firstOrNull { it.id == personId }
    AnimatedContent(person?.id, modifier = modifier, transitionSpec = { Motion.step(forward = targetState != null) }) { shownId ->
        val shown = listed.firstOrNull { it.id == shownId }
        if (shown != null) {
            PersonPane(shown, state, campers, onDone = { onPerson(null) })
        } else {
            PeopleList(state, campers, listed, onPerson, onEditCrew, table, onShowOnPlan)
        }
    }
}

/** "Leute" with the dates of the camp beside it. */
@Composable
internal fun PeopleTitle(camp: PlannerProject) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(Res.string.people), style = MaterialTheme.typography.titleLarge)
        Text(
            if (camp.startDate == null) camp.name else campDates(camp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun PeopleList(
    state: PlannerUiState,
    campers: Campers,
    listed: List<Camper>,
    onPerson: (String?) -> Unit,
    onEditCrew: () -> Unit,
    table: Boolean,
    onShowOnPlan: ((night: Int?) -> Unit)?,
) {
    val camp = state.project
    var night by rememberSaveable(camp.id, camp.startDate, camp.endDate) { mutableStateOf(state.nightView?.night) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val tentNames = rememberAssetNames(camp, state.presets)
    val tentTypes = rememberHiddenTypes(camp, state.presets)
    val shown = if (night == null) listed else listed.filter { it.staysOn(night!!) }
    val (guests, crew) = shown.partition { it.guest }
    val homeless = CampPeople.homeless(camp)
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (listed.isEmpty()) {
                Text(
                    stringResource(Res.string.people_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(4.dp),
                )
            } else if (CampPeople.hasNights(camp) && !table) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    NightChoice(camp, night, { night = it }, Modifier.fillMaxWidth().padding(4.dp))
                }
            }
            AnimatedValue(homeless.ifEmpty { null }) { HomelessRow(it) { onPerson(it.first().id) } }
            if (crew.isNotEmpty()) {
                PeopleGroup(
                    stringResource(Res.string.people_crew),
                    stringResource(Res.string.people_of, crew.count { it.comes }, listed.count { !it.guest }),
                    crew,
                    camp,
                    tentNames,
                    tentTypes,
                    campers,
                    table,
                    onPerson,
                )
            }
            if (state.crew.isNotEmpty() && listed.none { !it.guest && it.comes } && night == null) {
                FilledTonalButton(onClick = campers::inviteCrew, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.people_add_crew))
                }
            }
            if (guests.isNotEmpty()) {
                PeopleGroup(
                    stringResource(Res.string.people_guests),
                    guests.count { it.comes }.toString(),
                    guests,
                    camp,
                    tentNames,
                    tentTypes,
                    campers,
                    table,
                    onPerson,
                )
            }
            if (table && listed.isNotEmpty() && nightButtons(camp)) TotalRow(camp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEditCrew) { Text(stringResource(Res.string.people_edit_crew)) }
                if (onShowOnPlan != null && camp.assets.isNotEmpty() && listed.any { it.comes }) {
                    TextButton(onClick = { onShowOnPlan(night) }) {
                        Icon(painterResource(Res.drawable.ic_map), null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                        Text(stringResource(Res.string.people_on_plan))
                    }
                }
            }
        }
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp)) {
            Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(20.dp))
            Text(
                stringResource(if (listed.isEmpty()) Res.string.people_add else Res.string.people_add_guest),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
    if (adding) {
        AddPersonDialog(
            state,
            asGuest = listed.isNotEmpty(),
            onConfirm = { name, guest ->
                adding = false
                onPerson(campers.add(name, guest))
            },
            onDismiss = { adding = false },
        )
    }
}

/** False where the nights are too many to have a button each in a row. */
internal fun nightButtons(camp: PlannerProject) = CampPeople.nightCount(camp) <= MAX_NIGHT_BUTTONS

/** "Alle 8 | Do 4 | Fr 6 | Sa 8"; many nights scroll sideways. */
@Composable
internal fun NightChoice(
    camp: PlannerProject,
    night: Int?,
    onPick: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    counts: Boolean = true,
) {
    val nights = listOf(null) + (0 until CampPeople.nightCount(camp))
    val scroll = if (nightButtons(camp)) Modifier else Modifier.horizontalScroll(rememberScrollState())
    PillChoice(
        labels = nights.map { if (it == null) stringResource(Res.string.people_all) else nightShort(camp, it) },
        selected = nights.indexOf(night).coerceAtLeast(0),
        onPick = { onPick(nights[it]) },
        modifier = modifier.then(scroll),
        details = if (counts) nights.map { CampPeople.comingOn(camp, it).size.toString() } else emptyList(),
    )
}

/** Orange like the hints on the plan; opens the first one without a tent. */
@Composable
private fun HomelessRow(
    homeless: List<Camper>,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(Res.drawable.ic_warning), null, modifier = Modifier.size(20.dp))
            Text(homelessText(homeless.map { it.name }), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(painterResource(Res.drawable.ic_chevron_right), null, modifier = Modifier.size(20.dp))
        }
    }
}

/** A quiet heading with a number at its end. */
@Composable
internal fun SmallHeading(
    title: String,
    detail: String = "",
) {
    val style = MaterialTheme.typography.labelMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp)) {
        Text(title.uppercase(), style = style, color = color, modifier = Modifier.weight(1f))
        Text(detail, style = style, color = color)
    }
}

@Composable
private fun ColumnScope.PeopleGroup(
    title: String,
    count: String,
    people: List<Camper>,
    camp: PlannerProject,
    tentNames: Map<String, String>,
    tentTypes: Map<String, String>,
    campers: Campers,
    table: Boolean,
    onPerson: (String?) -> Unit,
) {
    SmallHeading(title, count)
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            people.forEachIndexed { i, camper ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PersonRow(camper, camp, tentNames, tentTypes, campers, table) { onPerson(camper.id) }
            }
        }
    }
}

@Composable
private fun PersonRow(
    camper: Camper,
    camp: PlannerProject,
    tentNames: Map<String, String>,
    tentTypes: Map<String, String>,
    campers: Campers,
    table: Boolean,
    onOpen: () -> Unit,
) {
    val nights = CampPeople.nightsOf(camper, camp)
    val tents = nights.map { camper.tentOn(it)?.takeIf(tentNames::containsKey) }.distinct()
    val buttons = nightButtons(camp)
    Row(modifier = Modifier.heightIn(min = if (table) 44.dp else 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).clickable(onClick = onOpen).padding(start = 16.dp, top = 6.dp, bottom = 6.dp)) {
            Text(
                camper.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (camper.comes) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val where =
                when {
                    !camper.comes -> stringResource(Res.string.people_not_coming)

                    tents.all { it == null } -> stringResource(Res.string.people_no_tent)

                    null in tents -> stringResource(Res.string.people_some_nights_no_tent)

                    // Two tents fill the line with their names.
                    tents.size > 1 -> tents.map { tentNames.getValue(it!!) }.joinToString(", ")

                    else -> tents.single()!!.let { listOfNotNull(tentNames.getValue(it), tentTypes[it]).joinToString(" · ") }
                }
            Text(
                if (buttons || !camper.comes) where else "${nightsText(camp, nights)}, $where",
                style = MaterialTheme.typography.bodySmall,
                color = if (null in tents) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (buttons) {
            Row(modifier = Modifier.padding(end = 6.dp)) {
                repeat(CampPeople.nightCount(camp)) { night ->
                    NightToggle(camper, camp, night, table) { campers.toggleNight(camper.id, night) }
                }
            }
        } else {
            Icon(
                painterResource(Res.drawable.ic_chevron_right),
                null,
                modifier = Modifier.padding(end = 12.dp).size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NightToggle(
    camper: Camper,
    camp: PlannerProject,
    night: Int,
    table: Boolean,
    onToggle: () -> Unit,
) {
    val on = camper.staysOn(night)
    val dated = CampPeople.hasNights(camp)
    val day = if (dated) nightShort(camp, night) else ""
    val label = stringResource(Res.string.person_night_label, camper.name, day)
    val colors = MaterialTheme.colorScheme
    Box(
        modifier =
            Modifier
                .width(44.dp)
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .toggleable(on, role = Role.Checkbox, onValueChange = { onToggle() })
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 36.dp, height = 32.dp)
                    .background(if (on) colors.secondary else Color.Transparent, CircleShape)
                    .border(1.dp, if (on) colors.secondary else colors.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val ink = if (on) colors.onSecondary else colors.onSurfaceVariant
            if (dated && !table) {
                Text(day, style = MaterialTheme.typography.labelMedium, color = ink)
            } else if (dated) {
                Text(day, style = MaterialTheme.typography.labelSmall, color = ink)
            } else if (on) {
                Icon(painterResource(Res.drawable.ic_check), null, tint = ink, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** How many sleep there each night, under the columns of the nights. */
@Composable
private fun TotalRow(camp: PlannerProject) {
    Row(modifier = Modifier.padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(Res.string.people_total), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        repeat(CampPeople.nightCount(camp)) { night ->
            Text(
                CampPeople.comingOn(camp, night).size.toString(),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(44.dp),
            )
        }
    }
}
