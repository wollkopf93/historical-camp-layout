package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.listedNames
import de.voculupo.historicalcamplayout.ownTentName
import de.voculupo.historicalcamplayout.rememberPresetNames
import kotlinx.datetime.LocalDate
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.camp_more
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.crew_add
import lagerplaner.composeapp.generated.resources.crew_admit
import lagerplaner.composeapp.generated.resources.crew_camps
import lagerplaner.composeapp.generated.resources.crew_camps_one
import lagerplaner.composeapp.generated.resources.crew_change
import lagerplaner.composeapp.generated.resources.crew_dismiss
import lagerplaner.composeapp.generated.resources.crew_empty
import lagerplaner.composeapp.generated.resources.crew_guests
import lagerplaner.composeapp.generated.resources.crew_join_planned
import lagerplaner.composeapp.generated.resources.crew_join_planned_text
import lagerplaner.composeapp.generated.resources.crew_name_taken
import lagerplaner.composeapp.generated.resources.crew_no_camps
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_block
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_edit
import lagerplaner.composeapp.generated.resources.ic_more
import lagerplaner.composeapp.generated.resources.people_crew
import lagerplaner.composeapp.generated.resources.person_name
import lagerplaner.composeapp.generated.resources.save
import lagerplaner.composeapp.generated.resources.tent_belongs_group
import lagerplaner.composeapp.generated.resources.tent_belongs_to
import lagerplaner.composeapp.generated.resources.tent_ours
import lagerplaner.composeapp.generated.resources.tent_ours_empty
import lagerplaner.composeapp.generated.resources.tent_own_add
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The fixed group, whose people every new camp starts with, and the guests there have been. */
@Composable
internal fun CrewPane(
    crew: List<CrewMember>,
    tents: List<OwnTent>,
    presets: List<TentPreset>,
    camps: List<PlannerProject>,
    campers: Campers,
    today: LocalDate,
    modifier: Modifier = Modifier,
    /** The one the camps are counted in. */
    year: Int = today.year,
) {
    val presetNames = rememberPresetNames(presets)
    val planned =
        remember(camps, today) {
            camps
                .filter { camp ->
                    !camp.template && camp.lastDay.let { it == null || it >= today }
                }.map { it.id }
                .toSet()
        }
    val guests = remember(camps, crew) { CampPeople.guests(camps, crew) }
    // Empty for somebody new.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var dismissing by remember { mutableStateOf<CrewMember?>(null) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PeopleHeading(stringResource(Res.string.people_crew), crew.size)
        if (crew.isEmpty()) {
            Text(
                stringResource(Res.string.crew_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        PeopleCard(crew) { member ->
            val count = CampPeople.campsOf(member.id, camps).count { it.startDate?.year == year }
            val own = tents.firstOrNull { it.belongsTo(member.id) }?.let { ownTentName(it, presetNames) }
            PersonLine(member.name, listOfNotNull(campCount(count, year), own).joinToString(" · "), member.child) {
                CrewMenu(member.name, onRename = { editingId = member.id }, onDismiss = { dismissing = member })
            }
        }
        Button(onClick = { editingId = "" }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(20.dp))
            Text(stringResource(Res.string.crew_add), modifier = Modifier.padding(start = 8.dp))
        }
        if (guests.isNotEmpty()) {
            PeopleHeading(stringResource(Res.string.crew_guests), guests.size)
            PeopleCard(guests) { (guest, visits) ->
                PersonLine(guest.name, visits.joinToString(", ") { it.name }, guest.child) {
                    TextButton(
                        onClick = { campers.admit(guest.id, guest.name, guest.child) },
                    ) { Text(stringResource(Res.string.crew_admit)) }
                }
            }
        }
        OurTents(tents, presets, presetNames, crew, campers)
    }
    editingId?.let { id ->
        val member = crew.firstOrNull { it.id == id }
        MemberDialog(
            member,
            canJoin = member == null && planned.isNotEmpty(),
            taken = crew.filter { it.id != id }.map { it.name.lowercase() },
            onConfirm = { name, child, join ->
                editingId = null
                if (member == null) {
                    campers.addMember(name, child, if (join) planned else emptySet())
                } else {
                    campers.changeMember(member.id, name, child)
                }
            },
            onDismiss = { editingId = null },
        )
    }
    dismissing?.let { member ->
        DismissDialog(
            member.name,
            onConfirm = {
                dismissing = null
                campers.dismiss(member.id)
            },
            onDismiss = { dismissing = null },
        )
    }
}

/** What the group owns, and whose each tent is. */
@Composable
private fun ColumnScope.OurTents(
    tents: List<OwnTent>,
    presets: List<TentPreset>,
    presetNames: Map<String, String>,
    crew: List<CrewMember>,
    campers: Campers,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<OwnTent?>(null) }
    PeopleHeading(stringResource(Res.string.tent_ours), tents.size)
    if (tents.isEmpty()) {
        Text(
            stringResource(Res.string.tent_ours_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
    PeopleCard(tents) { tent ->
        Box(modifier = Modifier.clickable(role = Role.Button) { editing = tent }) {
            PersonLine(ownTentName(tent, presetNames), ownerText(tent, presetNames)) {
                Icon(
                    painterResource(Res.drawable.ic_chevron_right),
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp).size(20.dp),
                )
            }
        }
    }
    FilledTonalButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(20.dp))
        Text(stringResource(Res.string.tent_own_add), modifier = Modifier.padding(start = 8.dp))
    }
    if (picking) {
        TentTypeDialog(
            presets,
            onPick = {
                picking = false
                editing = campers.newTent(it)
            },
            onDismiss = { picking = false },
        )
    }
    editing?.let { tent ->
        OwnTentDialog(
            tent,
            presetNames[tent.presetId].orEmpty(),
            crew,
            onSave = {
                editing = null
                campers.saveTent(it)
            },
            onDismiss = { editing = null },
            onRemove =
                if (tents.none { it.id == tent.id }) {
                    null
                } else {
                    {
                        editing = null
                        campers.removeTent(tent.id)
                    }
                },
        )
    }
}

/** "Sachsenzelt 2×4, gehört Hannes". */
@Composable
internal fun ownerText(
    tent: OwnTent,
    presetNames: Map<String, String>,
): String {
    val type = presetNames[tent.presetId].orEmpty()
    return if (tent.owners.isEmpty()) {
        stringResource(Res.string.tent_belongs_group, type)
    } else {
        stringResource(Res.string.tent_belongs_to, type, listedNames(tent.owners.map { it.name }))
    }
}

/** "5 Lager 2027". */
@Composable
private fun campCount(
    count: Int,
    year: Int,
) = when (count) {
    0 -> stringResource(Res.string.crew_no_camps, year)
    1 -> stringResource(Res.string.crew_camps_one, year)
    else -> stringResource(Res.string.crew_camps, count, year)
}

@Composable
private fun PeopleHeading(
    title: String,
    count: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(count.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun <T> PeopleCard(
    people: List<T>,
    row: @Composable (T) -> Unit,
) {
    if (people.isEmpty()) return
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            people.forEachIndexed { i, person ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(person)
            }
        }
    }
}

@Composable
private fun PersonLine(
    name: String,
    detail: String,
    child: Boolean = false,
    action: @Composable () -> Unit,
) {
    Row(modifier = Modifier.heightIn(min = 58.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (child) ChildBadge()
            }
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        action()
    }
}

@Composable
private fun CrewMenu(
    name: String,
    onRename: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box {
        var open by remember { mutableStateOf(false) }

        fun run(action: () -> Unit): () -> Unit =
            {
                open = false
                action()
            }
        IconButton(onClick = { open = true }) {
            Icon(
                painterResource(Res.drawable.ic_more),
                stringResource(Res.string.camp_more, name),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            Column(modifier = Modifier.width(300.dp)) {
                MenuRow(Res.drawable.ic_edit, Res.string.crew_change, run(onRename))
                MenuRow(Res.drawable.ic_block, Res.string.crew_dismiss, run(onDismiss), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun MemberDialog(
    /** Null for somebody new. */
    member: CrewMember?,
    /** There are camps to come they could be put on the lists of. */
    canJoin: Boolean,
    taken: List<String>,
    onConfirm: (name: String, child: Boolean, join: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf(member?.name.orEmpty()) }
    var child by rememberSaveable { mutableStateOf(member?.child == true) }
    var join by rememberSaveable { mutableStateOf(true) }
    val isTaken = typed.trim().lowercase() in taken
    val usable = typed.isNotBlank() && !isTaken
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextInputDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (member == null) Res.string.crew_add else Res.string.crew_change)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    singleLine = true,
                    isError = isTaken,
                    label = { Text(stringResource(Res.string.person_name)) },
                    supportingText = if (isTaken) ({ Text(stringResource(Res.string.crew_name_taken)) }) else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (usable) onConfirm(typed, child, canJoin && join) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                AgeToggle(child, onChange = { child = it })
                if (canJoin) {
                    SwitchRow(
                        stringResource(Res.string.crew_join_planned),
                        stringResource(Res.string.crew_join_planned_text),
                        join,
                        onChange = { join = it },
                    )
                }
            }
        },
        confirmButton = {
            Button(enabled = usable, onClick = { onConfirm(typed, child, canJoin && join) }) { Text(stringResource(Res.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
