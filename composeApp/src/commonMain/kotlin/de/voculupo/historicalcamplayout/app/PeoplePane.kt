package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.Camper
import de.voculupo.historicalcamplayout.OwnTents
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.headsText
import de.voculupo.historicalcamplayout.nightShort
import de.voculupo.historicalcamplayout.nightsText
import de.voculupo.historicalcamplayout.ownTentName
import de.voculupo.historicalcamplayout.rememberAssetNames
import de.voculupo.historicalcamplayout.rememberHiddenTypes
import de.voculupo.historicalcamplayout.rememberPresetNames
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_close
import lagerplaner.composeapp.generated.resources.ic_map
import lagerplaner.composeapp.generated.resources.leave_home
import lagerplaner.composeapp.generated.resources.leave_lend
import lagerplaner.composeapp.generated.resources.leave_text
import lagerplaner.composeapp.generated.resources.leave_title
import lagerplaner.composeapp.generated.resources.people
import lagerplaner.composeapp.generated.resources.people_add_crew
import lagerplaner.composeapp.generated.resources.people_all
import lagerplaner.composeapp.generated.resources.people_edit_crew
import lagerplaner.composeapp.generated.resources.people_empty
import lagerplaner.composeapp.generated.resources.people_fetch
import lagerplaner.composeapp.generated.resources.people_no_tent
import lagerplaner.composeapp.generated.resources.people_not_coming
import lagerplaner.composeapp.generated.resources.people_of
import lagerplaner.composeapp.generated.resources.people_on_plan
import lagerplaner.composeapp.generated.resources.people_open_tent
import lagerplaner.composeapp.generated.resources.people_person_page
import lagerplaner.composeapp.generated.resources.people_tap_other_tent
import lagerplaner.composeapp.generated.resources.people_tap_tent
import lagerplaner.composeapp.generated.resources.people_tent_empty
import lagerplaner.composeapp.generated.resources.people_tents_missing
import lagerplaner.composeapp.generated.resources.people_tents_put_up
import lagerplaner.composeapp.generated.resources.person_child
import lagerplaner.composeapp.generated.resources.person_night_label
import lagerplaner.composeapp.generated.resources.tent_lent
import lagerplaner.composeapp.generated.resources.tent_lent_with
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** More nights than these have no room beside each other. */
private const val MAX_NIGHT_BUTTONS = 4

/** In a small camp every tent shows its people right away. */
private const val FEW_TENTS = 4

/** Stands in for the id of a person while the page to bring people in is open, so Back closes it the same way. */
internal const val FETCH_PAGE = "+"

/**
 * Who comes to the open camp, tent by tent; with a [personId] that person's page instead.
 * Phones show it in a sheet, the desktop beside the tool rail.
 */
@Composable
internal fun PeoplePane(
    state: PlannerUiState,
    campers: Campers,
    personId: String?,
    onPerson: (String?) -> Unit,
    onEditCrew: () -> Unit,
    onOpenTent: (assetId: String) -> Unit,
    modifier: Modifier = Modifier,
    /** Null where the plan is in view anyway. */
    onShowOnPlan: (() -> Unit)? = null,
) {
    val camp = state.project
    val listed = remember(camp.campers, state.crew) { CampPeople.listed(camp, state.crew) }
    var leavingId by rememberSaveable { mutableStateOf<String?>(null) }
    val page = personId?.takeIf { it == FETCH_PAGE || listed.any { camper -> camper.id == it } }

    // Nobody is asked about a tent that one of its other owners still comes with.
    fun leave(id: String) = if (OwnTents.leftBy(camp, id).isEmpty()) campers.leave(id) else leavingId = id
    AnimatedContent(page, modifier = modifier, transitionSpec = { Motion.step(forward = targetState != null) }) { shownId ->
        val shown = listed.firstOrNull { it.id == shownId }
        when {
            shownId == FETCH_PAGE -> FetchPane(state, campers, onDone = { onPerson(null) })
            shown != null -> PersonPane(shown, state, campers, onLeave = ::leave, onDone = { onPerson(null) })
            else -> PeopleList(state, campers, onPerson, ::leave, onEditCrew, onOpenTent, onShowOnPlan)
        }
    }
    leavingId?.let { id ->
        LeaveDialog(
            state,
            id,
            onLeave = { takingTents ->
                leavingId = null
                campers.leave(id, takingTents)
            },
            onDismiss = { leavingId = null },
        )
    }
}

/** "Leute" with their number beside it, or the dates of the camp while nobody comes. */
@Composable
internal fun PeopleTitle(camp: PlannerProject) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(Res.string.people), style = MaterialTheme.typography.titleLarge)
        Text(
            when {
                CampPeople.coming(camp).isNotEmpty() -> headsText(CampPeople.coming(camp).size, CampPeople.children(camp))
                camp.startDate == null -> camp.name
                else -> campDates(camp)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/** The last owner of a tent on the plan stays at home: lend it or leave it there too. */
@Composable
private fun LeaveDialog(
    state: PlannerUiState,
    personId: String,
    onLeave: (takingTents: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val names = rememberAssetNames(state.project, state.presets)
    val person = state.project.campers.firstOrNull { it.id == personId }
    val tents = OwnTents.leftBy(state.project, personId).joinToString(", ") { names[it.id].orEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.leave_title, person?.name.orEmpty())) },
        text = { Text(stringResource(Res.string.leave_text, tents)) },
        confirmButton = { Button(onClick = { onLeave(false) }) { Text(stringResource(Res.string.leave_lend)) } },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
            TextButton(onClick = { onLeave(true) }) { Text(stringResource(Res.string.leave_home)) }
        },
    )
}

@Composable
private fun PeopleList(
    state: PlannerUiState,
    campers: Campers,
    onPerson: (String?) -> Unit,
    onLeave: (personId: String) -> Unit,
    onEditCrew: () -> Unit,
    onOpenTent: (assetId: String) -> Unit,
    onShowOnPlan: (() -> Unit)?,
) {
    val camp = state.project
    var selectedId by rememberSaveable(camp.id) { mutableStateOf<String?>(null) }
    var openId by rememberSaveable(camp.id) { mutableStateOf<String?>(null) }
    val coming = CampPeople.coming(camp)
    val selected = coming.firstOrNull { it.id == selectedId }
    // Kitchens and stores are no place to sleep, and empty tents only matter to somebody who looks for one.
    val tents =
        remember(camp, state.presets) {
            CampPeople
                .tents(camp, state.presets)
                .filter { (_, asset, preset) -> CampPeople.placesIn(asset, preset) > 0 || CampPeople.sleepers(camp, asset.id).isNotEmpty() }
                .sortedBy { (_, asset, _) -> CampPeople.sleepers(camp, asset.id).isEmpty() }
        }
    val pick = { id: String -> selectedId = id.takeIf { it != selectedId } }
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (coming.isEmpty()) {
                Text(
                    stringResource(Res.string.people_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(4.dp),
                )
                if (state.crew.isNotEmpty()) {
                    FilledTonalButton(onClick = campers::inviteCrew, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(Res.string.people_add_crew))
                    }
                }
            } else {
                MissingTents(state, onPutUp = campers::putUpMissing)
                HomelessBox(camp, selectedId, pick)
                TentBoxes(
                    state,
                    tents,
                    selected,
                    openId,
                    onOpen = { openId = it.takeIf { it != openId } },
                    onMoveTo = { assetId ->
                        selected?.let { campers.setTent(it.id, assetId) }
                        selectedId = null
                        openId = assetId
                    },
                    onPick = pick,
                    onOpenTent = onOpenTent,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEditCrew) { Text(stringResource(Res.string.people_edit_crew)) }
                if (onShowOnPlan != null && camp.assets.isNotEmpty() && coming.isNotEmpty()) {
                    TextButton(onClick = onShowOnPlan) {
                        Icon(painterResource(Res.drawable.ic_map), null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                        Text(stringResource(Res.string.people_on_plan))
                    }
                }
            }
        }
        if (selected == null) {
            Button(onClick = { onPerson(FETCH_PAGE) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp)) {
                Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(20.dp))
                Text(stringResource(Res.string.people_fetch), modifier = Modifier.padding(start = 8.dp))
            }
        } else {
            PersonBar(
                selected,
                camp,
                hasTents = tents.isNotEmpty(),
                onToggle = { night ->
                    if (CampPeople.nightsOf(selected, camp) ==
                        listOf(night)
                    ) {
                        onLeave(selected.id)
                    } else {
                        campers.toggleNight(selected.id, night)
                    }
                },
                onPage = { onPerson(selected.id) },
                onLeave = { onLeave(selected.id) },
                onClose = { selectedId = null },
            )
        }
    }
}

/** Tents whose owners come but that nobody has pitched yet, as in every new camp. */
@Composable
private fun MissingTents(
    state: PlannerUiState,
    onPutUp: () -> Unit,
) {
    val presetNames = rememberPresetNames(state.presets)
    val missing = OwnTents.missing(state.project, state.ownTents).map { ownTentName(it, presetNames) }
    if (missing.isEmpty()) return
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.people_tents_missing, missing.joinToString(", ")),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onPutUp) {
                Text(stringResource(Res.string.people_tents_put_up), color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

/** Who comes and has no tent, for one night at least. */
@Composable
private fun HomelessBox(
    camp: PlannerProject,
    selectedId: String?,
    onPick: (String) -> Unit,
) {
    val homeless = CampPeople.homeless(camp)
    if (homeless.isEmpty()) return
    val standing = camp.assets.map { it.id }.toSet()
    TentBox(
        stringResource(Res.string.people_no_tent),
        stringResource(Res.string.people_tap_tent),
        homeless.size.toString(),
        full = true,
        hint = true,
    ) {
        homeless.forEach { camper ->
            val nights = CampPeople.nightsOf(camper, camp).filter { camper.tentOn(it) !in standing }
            PersonChip(camper, camp, nights, selected = camper.id == selectedId) { onPick(camper.id) }
        }
    }
}

@Composable
private fun TentBoxes(
    state: PlannerUiState,
    tents: List<Triple<Int, PlacedAsset, TentPreset>>,
    selected: Camper?,
    openId: String?,
    onOpen: (assetId: String) -> Unit,
    onMoveTo: (assetId: String) -> Unit,
    onPick: (personId: String) -> Unit,
    onOpenTent: (assetId: String) -> Unit,
) {
    val camp = state.project
    val names = rememberAssetNames(camp, state.presets)
    val types = rememberHiddenTypes(camp, state.presets)
    val selectedTents = selected?.let { camper -> CampPeople.nightsOf(camper, camp).map { camper.tentOn(it) }.toSet() }.orEmpty()
    tents.forEach { (_, asset, preset) ->
        val sleepers = CampPeople.sleepers(camp, asset.id)
        val holdsSelected = asset.id in selectedTents
        val open = tents.size <= FEW_TENTS || openId == asset.id || holdsSelected
        val people = sleepers.map { sleeperText(it, camp, asset.id) }.joinToString(", ")
        val lent = OwnTents.isLent(camp, asset)
        val detail =
            when {
                open -> listOfNotNull(types[asset.id], if (lent) stringResource(Res.string.tent_lent) else null).joinToString(" · ")
                sleepers.isEmpty() -> stringResource(if (lent) Res.string.tent_lent else Res.string.people_tent_empty)
                lent -> stringResource(Res.string.tent_lent_with, people)
                else -> people
            }
        val places = CampPeople.placesIn(asset, preset)
        val peak = CampPeople.peak(camp, asset.id)
        // Whoever sleeps in several tents can still be put into one of them for good.
        val canMove = selected != null && selectedTents != setOf(asset.id)
        TentBox(
            names[asset.id].orEmpty(),
            detail,
            stringResource(Res.string.people_of, peak, places),
            full = peak > places,
            target = canMove,
            onClick = { if (canMove) onMoveTo(asset.id) else onOpen(asset.id) },
        ) {
            if (open) {
                sleepers.forEach { camper ->
                    val nights = CampPeople.nightsOf(camper, camp).filter { camper.tentOn(it) == asset.id }
                    PersonChip(camper, camp, nights, selected = camper.id == selected?.id) { onPick(camper.id) }
                }
                TextButton(onClick = { onOpenTent(asset.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.people_open_tent))
                }
            }
        }
    }
}

/** "Hannes (Fr, Sa)"; only the name for all nights. */
@Composable
private fun sleeperText(
    camper: Camper,
    camp: PlannerProject,
    tentId: String,
): String {
    val nights = CampPeople.nightsOf(camper, camp).filter { camper.tentOn(it) == tentId }
    return if (nights.size == CampPeople.nightCount(camp)) camper.name else "${camper.name} (${nightsText(camp, nights)})"
}

/** A tent or the people without one: name, what it is, how full, and below it the [people]. */
@Composable
private fun TentBox(
    title: String,
    detail: String,
    count: String,
    full: Boolean,
    target: Boolean = false,
    hint: Boolean = false,
    onClick: (() -> Unit)? = null,
    people: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerHigh,
        border =
            if (target) {
                BorderStroke(1.5.dp, colors.secondary)
            } else if (hint) {
                BorderStroke(1.5.dp, colors.primary)
            } else {
                null
            },
    ) {
        Column {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (detail.isNotEmpty()) {
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    count,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (full) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            FlowRow(modifier = Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { people() }
        }
    }
}

/** Somebody to tap; the nights only when it is not all of them. */
@Composable
private fun PersonChip(
    camper: Camper,
    camp: PlannerProject,
    nights: List<Int>,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.heightIn(min = 48.dp).clip(CircleShape).selectable(selected, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = if (selected) colors.inverseSurface else colors.surfaceContainerLowest,
            contentColor = if (selected) colors.inverseOnSurface else colors.onSurface,
            border = BorderStroke(1.dp, if (selected) colors.inverseSurface else colors.outlineVariant),
        ) {
            Row(
                modifier = Modifier.heightIn(min = 38.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(camper.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                if (camper.child) ChildBadge()
                if (nights.size < CampPeople.nightCount(camp)) Text(nightsText(camp, nights), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
internal fun ChildBadge() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Text(
            stringResource(Res.string.person_child),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
        )
    }
}

/** What can be done with the person that was tapped; the tents above take them in. */
@Composable
private fun PersonBar(
    camper: Camper,
    camp: PlannerProject,
    hasTents: Boolean,
    onToggle: (night: Int) -> Unit,
    onPage: () -> Unit,
    onLeave: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    camper.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose) { Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.close)) }
            }
            if (CampPeople.hasNights(camp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(CampPeople.nightCount(camp)) { night -> NightToggle(camper, camp, night) { onToggle(night) } }
                }
            }
            if (hasTents) {
                Text(
                    stringResource(Res.string.people_tap_other_tent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onLeave) { Text(stringResource(Res.string.people_not_coming)) }
                TextButton(onClick = onPage) { Text(stringResource(Res.string.people_person_page)) }
            }
        }
    }
}

@Composable
private fun NightToggle(
    camper: Camper,
    camp: PlannerProject,
    night: Int,
    onToggle: () -> Unit,
) {
    val on = camper.staysOn(night)
    val day = nightShort(camp, night)
    val label = stringResource(Res.string.person_night_label, camper.name, day)
    val colors = MaterialTheme.colorScheme
    Box(
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .toggleable(on, role = Role.Checkbox, onValueChange = { onToggle() })
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .defaultMinSize(minWidth = 60.dp, minHeight = 36.dp)
                    .background(if (on) colors.secondary else Color.Transparent, CircleShape)
                    .border(1.dp, if (on) colors.secondary else colors.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day,
                style = MaterialTheme.typography.labelLarge,
                color = if (on) colors.onSecondary else colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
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
