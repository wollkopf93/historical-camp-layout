package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.Camper
import de.voculupo.historicalcamplayout.OwnTents
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.nightBetween
import de.voculupo.historicalcamplayout.nightDate
import de.voculupo.historicalcamplayout.nightsText
import de.voculupo.historicalcamplayout.rememberAssetNames
import de.voculupo.historicalcamplayout.rememberHiddenTypes
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.add_short
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.crew_dismiss
import lagerplaner.composeapp.generated.resources.crew_dismiss_hint
import lagerplaner.composeapp.generated.resources.done
import lagerplaner.composeapp.generated.resources.people_add
import lagerplaner.composeapp.generated.resources.people_coming
import lagerplaner.composeapp.generated.resources.people_crew
import lagerplaner.composeapp.generated.resources.people_guest
import lagerplaner.composeapp.generated.resources.people_no_tent
import lagerplaner.composeapp.generated.resources.people_not_coming
import lagerplaner.composeapp.generated.resources.person_adult
import lagerplaner.composeapp.generated.resources.person_child
import lagerplaner.composeapp.generated.resources.person_crew_text
import lagerplaner.composeapp.generated.resources.person_guest_text
import lagerplaner.composeapp.generated.resources.person_name
import lagerplaner.composeapp.generated.resources.person_nights
import lagerplaner.composeapp.generated.resources.person_remove
import lagerplaner.composeapp.generated.resources.person_same_tent
import lagerplaner.composeapp.generated.resources.person_sleeps_in
import lagerplaner.composeapp.generated.resources.person_tent_per_night
import lagerplaner.composeapp.generated.resources.tent_free
import lagerplaner.composeapp.generated.resources.tent_full
import org.jetbrains.compose.resources.stringResource

/** One person at the open camp: name, group or guest, nights, and the tent, the same for all nights or one for each. */
@Composable
internal fun PersonPane(
    camper: Camper,
    state: PlannerUiState,
    campers: Campers,
    /** Instead of taking the last night away: a tent may have to stay at home too. */
    onLeave: (personId: String) -> Unit,
    onDone: () -> Unit,
) {
    val camp = state.project
    var dismissing by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val nights = CampPeople.nightsOf(camper, camp)
        NameField(camper, campers)
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            PillToggle(
                Res.string.people_crew,
                Res.string.people_guest,
                secondSelected = camper.guest,
                // Out of the group is out of it everywhere, so that is asked first.
                onChange = { guest -> if (guest && !camper.guest) dismissing = true else campers.setGuest(camper.id, guest) },
                modifier = Modifier.fillMaxWidth().padding(4.dp),
            )
        }
        Text(
            stringResource(if (camper.guest) Res.string.person_guest_text else Res.string.person_crew_text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            AgeToggle(camper.child, onChange = { campers.setChild(camper.id, it) }, modifier = Modifier.padding(4.dp))
        }
        if (CampPeople.hasNights(camp)) {
            SmallHeading(stringResource(Res.string.person_nights), nightsText(camp, nights))
            NightCards(camper, camp) { if (nights == listOf(it)) onLeave(camper.id) else campers.toggleNight(camper.id, it) }
        } else {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                PillToggle(
                    Res.string.people_coming,
                    Res.string.people_not_coming,
                    secondSelected = !camper.comes,
                    onChange = { if (it) onLeave(camper.id) else campers.setNights(camper.id, setOf(0)) },
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                )
            }
        }
        if (camper.comes) TentChoice(camper, nights, state, campers)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // Whoever a tent hangs on is asked about when they stop coming.
            if (camper.guest && OwnTents.leftBy(camp, camper.id).isEmpty()) {
                TextButton(
                    onClick = {
                        onDone()
                        campers.removeFromCamp(camper.id)
                    },
                ) { Text(stringResource(Res.string.person_remove), color = MaterialTheme.colorScheme.error) }
            } else {
                Box(Modifier)
            }
            Button(onClick = onDone) { Text(stringResource(Res.string.done)) }
        }
    }
    if (dismissing) {
        DismissDialog(
            camper.name,
            onConfirm = {
                dismissing = false
                campers.dismiss(camper.id)
            },
            onDismiss = { dismissing = false },
        )
    }
}

/** Takes somebody out of the fixed group, which reaches every camp they are at. */
@Composable
internal fun DismissDialog(
    name: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    DangerDialog(
        title = stringResource(Res.string.crew_dismiss),
        text = stringResource(Res.string.crew_dismiss_hint, name),
        confirm = stringResource(Res.string.crew_dismiss),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

/** Renames while typing; the group and the other camps follow once the field or the page is left. */
@Composable
private fun NameField(
    camper: Camper,
    campers: Campers,
) {
    val before = remember(camper.id) { camper.name }
    val focus = LocalFocusManager.current
    DisposableEffect(camper.id) { onDispose { campers.finishRename(camper.id, before) } }
    OutlinedTextField(
        value = camper.name,
        onValueChange = { campers.renameLive(camper.id, it) },
        singleLine = true,
        label = { Text(stringResource(Res.string.person_name)) },
        keyboardOptions = NameKeyboard,
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
}

private val NameKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done)

/** A card for each night, three in a row. */
@Composable
private fun NightCards(
    camper: Camper,
    camp: PlannerProject,
    onToggle: (Int) -> Unit,
) {
    List(CampPeople.nightCount(camp)) { it }.chunked(NIGHTS_IN_A_ROW).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { night ->
                val on = camper.staysOn(night)
                val colors = MaterialTheme.colorScheme
                Surface(
                    checked = on,
                    onCheckedChange = { onToggle(night) },
                    modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = if (on) colors.secondary else Color.Transparent,
                    contentColor = if (on) colors.onSecondary else colors.onSurfaceVariant,
                    border = if (on) null else androidx.compose.foundation.BorderStroke(1.dp, colors.outline),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(nightBetween(camp, night), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Text(nightDate(camp, night), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
            // Keeps the cards of a short last row as wide as those above.
            if (CampPeople.nightCount(camp) > NIGHTS_IN_A_ROW) repeat(NIGHTS_IN_A_ROW - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

private const val NIGHTS_IN_A_ROW = 3

/** The tent for all nights, or for the night picked above the list. */
@Composable
private fun ColumnScope.TentChoice(
    camper: Camper,
    nights: List<Int>,
    state: PlannerUiState,
    campers: Campers,
) {
    val camp = state.project
    val names = rememberAssetNames(camp, state.presets)
    val types = rememberHiddenTypes(camp, state.presets)
    var wantsPerNight by rememberSaveable(camper.id) { mutableStateOf(false) }
    var picked by rememberSaveable(camper.id) { mutableStateOf<Int?>(null) }
    val tentsByNight = nights.associateWith { camper.tentOn(it)?.takeIf(names::containsKey) }
    val perNight = nights.size > 1 && (wantsPerNight || tentsByNight.values.distinct().size > 1)
    val night = picked?.takeIf { it in nights } ?: nights.last()

    SmallHeading(stringResource(Res.string.person_sleeps_in))
    if (nights.size > 1) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            PillToggle(
                Res.string.person_same_tent,
                Res.string.person_tent_per_night,
                secondSelected = perNight,
                onChange = { split ->
                    wantsPerNight = split
                    if (!split) campers.setTent(camper.id, tentsByNight.values.firstOrNull { it != null })
                },
                modifier = Modifier.fillMaxWidth().padding(4.dp),
            )
        }
    }
    AnimatedValue(nights.takeIf { perNight }) { shown ->
        Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach {
                        NightTab(camp, it, tentsByNight[it]?.let(names::get), selected = it == night, modifier = Modifier.weight(1f)) {
                            picked = it
                        }
                    }
                    if (row.size == 1 && shown.size > 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
    val chosen = if (perNight) tentsByNight[night] else tentsByNight.values.firstOrNull { it != null }
    val relevant = if (perNight) listOf(night) else nights
    val others = camp.copy(campers = camp.campers.filterNot { it.id == camper.id })
    val pick = { tentId: String? -> if (perNight) campers.setTent(camper.id, night, tentId) else campers.setTent(camper.id, tentId) }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(modifier = Modifier.selectableGroup()) {
            CampPeople.tents(camp, state.presets).forEach { (number, asset, preset) ->
                val places = CampPeople.placesIn(asset, preset)
                // Room for this person too, except where they already count.
                val free = places - CampPeople.peak(if (chosen == asset.id) camp else others, asset.id, relevant)
                TentRow(
                    "$number  ${names.getValue(asset.id)}",
                    types[asset.id],
                    if (free > 0) stringResource(Res.string.tent_free, free, places) else stringResource(Res.string.tent_full),
                    full = free < 0 || (free == 0 && chosen != asset.id),
                    selected = chosen == asset.id,
                ) { pick(asset.id) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            TentRow(stringResource(Res.string.people_no_tent), null, "", full = false, selected = chosen == null) { pick(null) }
        }
    }
}

@Composable
@Suppress("ktlint:compose:lambda-param-event-trailing")
private fun NightTab(
    camp: PlannerProject,
    night: Int,
    tent: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.medium)
                .background(if (selected) colors.secondaryContainer else colors.surfaceContainerHigh)
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            nightBetween(camp, night),
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) colors.onSecondaryContainer else colors.onSurface,
        )
        Text(
            tent ?: stringResource(Res.string.people_no_tent),
            style = MaterialTheme.typography.bodySmall,
            color =
                if (tent == null) {
                    colors.primary
                } else if (selected) {
                    colors.onSecondaryContainer
                } else {
                    colors.onSurfaceVariant
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TentRow(
    name: String,
    type: String?,
    free: String,
    full: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(if (selected) colors.secondaryContainer else Color.Transparent)
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected, onClick = null)
        Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (type != null) {
                Text(
                    type,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(free, style = MaterialTheme.typography.bodySmall, color = if (full) colors.primary else colors.onSurfaceVariant)
    }
}

/** Name, kind and age of somebody new. */
@Composable
internal fun AddPersonDialog(
    asGuest: Boolean,
    onConfirm: (name: String, guest: Boolean, child: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var guest by rememberSaveable { mutableStateOf(asGuest) }
    var child by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextInputDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.people_add)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(Res.string.person_name)) },
                    keyboardOptions = NameKeyboard,
                    keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onConfirm(name, guest, child) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                AgeToggle(child, onChange = { child = it })
                PillToggle(
                    Res.string.people_crew,
                    Res.string.people_guest,
                    secondSelected = guest,
                    onChange = { guest = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(if (guest) Res.string.person_guest_text else Res.string.person_crew_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onConfirm(name, guest, child) }) { Text(stringResource(Res.string.add_short)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

@Composable
internal fun AgeToggle(
    child: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = PillToggle(
    Res.string.person_adult,
    Res.string.person_child,
    secondSelected = child,
    onChange = onChange,
    modifier = modifier.fillMaxWidth(),
)
