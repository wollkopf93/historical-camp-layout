package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.camp_more
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.crew_add
import lagerplaner.composeapp.generated.resources.crew_admit
import lagerplaner.composeapp.generated.resources.crew_camps
import lagerplaner.composeapp.generated.resources.crew_camps_one
import lagerplaner.composeapp.generated.resources.crew_dismiss
import lagerplaner.composeapp.generated.resources.crew_dismiss_hint
import lagerplaner.composeapp.generated.resources.crew_empty
import lagerplaner.composeapp.generated.resources.crew_guests
import lagerplaner.composeapp.generated.resources.crew_name_taken
import lagerplaner.composeapp.generated.resources.crew_no_camps
import lagerplaner.composeapp.generated.resources.crew_rename
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_block
import lagerplaner.composeapp.generated.resources.ic_edit
import lagerplaner.composeapp.generated.resources.ic_more
import lagerplaner.composeapp.generated.resources.people_crew
import lagerplaner.composeapp.generated.resources.person_name
import lagerplaner.composeapp.generated.resources.save
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The fixed group, whose people every new camp starts with, and the guests there have been. */
@Composable
internal fun CrewPane(
    crew: List<CrewMember>,
    camps: List<PlannerProject>,
    campers: Campers,
    /** The one the camps are counted in. */
    year: Int,
    modifier: Modifier = Modifier,
) {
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
            PersonLine(member.name, campCount(count, year)) {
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
                PersonLine(guest.name, visits.joinToString(", ") { it.name }) {
                    TextButton(onClick = { campers.admit(guest.id, guest.name) }) { Text(stringResource(Res.string.crew_admit)) }
                }
            }
        }
    }
    editingId?.let { id ->
        val member = crew.firstOrNull { it.id == id }
        NameDialog(
            title = stringResource(if (member == null) Res.string.crew_add else Res.string.crew_rename),
            name = member?.name.orEmpty(),
            taken = crew.filter { it.id != id }.map { it.name.lowercase() },
            onConfirm = {
                editingId = null
                if (member == null) campers.addMember(it) else campers.renameMember(member.id, it)
            },
            onDismiss = { editingId = null },
        )
    }
    dismissing?.let { member ->
        DangerDialog(
            title = stringResource(Res.string.crew_dismiss),
            text = stringResource(Res.string.crew_dismiss_hint, member.name),
            confirm = stringResource(Res.string.crew_dismiss),
            onConfirm = {
                dismissing = null
                campers.dismiss(member.id)
            },
            onDismiss = { dismissing = null },
        )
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
    action: @Composable () -> Unit,
) {
    Row(modifier = Modifier.heightIn(min = 58.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                MenuRow(Res.drawable.ic_edit, Res.string.crew_rename, run(onRename))
                MenuRow(Res.drawable.ic_block, Res.string.crew_dismiss, run(onDismiss), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun NameDialog(
    title: String,
    name: String,
    taken: List<String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf(name) }
    val isTaken = typed.trim().lowercase() in taken
    val usable = typed.isNotBlank() && !isTaken
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextInputDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it },
                singleLine = true,
                isError = isTaken,
                label = { Text(stringResource(Res.string.person_name)) },
                supportingText = if (isTaken) ({ Text(stringResource(Res.string.crew_name_taken)) }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (usable) onConfirm(typed) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { Button(enabled = usable, onClick = { onConfirm(typed) }) { Text(stringResource(Res.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
