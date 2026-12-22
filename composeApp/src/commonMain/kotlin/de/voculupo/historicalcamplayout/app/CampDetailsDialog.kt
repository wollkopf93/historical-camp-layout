package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.PlannerProject
import kotlinx.datetime.LocalDate
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.camp_clear_date
import lagerplaner.composeapp.generated.resources.camp_create
import lagerplaner.composeapp.generated.resources.camp_dates
import lagerplaner.composeapp.generated.resources.camp_details
import lagerplaner.composeapp.generated.resources.camp_draft
import lagerplaner.composeapp.generated.resources.camp_draft_hint
import lagerplaner.composeapp.generated.resources.camp_draft_undated
import lagerplaner.composeapp.generated.resources.camp_name
import lagerplaner.composeapp.generated.resources.camp_new
import lagerplaner.composeapp.generated.resources.camp_notes
import lagerplaner.composeapp.generated.resources.camp_notes_hint
import lagerplaner.composeapp.generated.resources.camp_place
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.ic_close
import lagerplaner.composeapp.generated.resources.plan_from
import lagerplaner.composeapp.generated.resources.save
import lagerplaner.composeapp.generated.resources.take_over
import lagerplaner.composeapp.generated.resources.template_edit
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val DAY_MS = 86_400_000L

/** Name, place, dates, draft and notes; [camp] null creates one, with the plan of [planName]. A template has only name and notes. */
@Composable
internal fun CampDetailsDialog(
    camp: PlannerProject?,
    onConfirm: (PlannerProject) -> Unit,
    onDismiss: () -> Unit,
    planName: String? = null,
) {
    val template = camp?.template == true
    // Saveable one by one: a rotation must not lose what was typed.
    var name by rememberSaveable { mutableStateOf(camp?.name.orEmpty()) }
    var place by rememberSaveable { mutableStateOf(camp?.place.orEmpty()) }
    var startDay by rememberSaveable { mutableStateOf(camp?.startDate?.toEpochDays()) }
    var endDay by rememberSaveable { mutableStateOf(camp?.lastDay?.toEpochDays()) }
    var draft by rememberSaveable { mutableStateOf(camp?.draft ?: true) }
    var notes by rememberSaveable { mutableStateOf(camp?.notes.orEmpty()) }
    var pickDates by rememberSaveable { mutableStateOf(false) }
    val start = startDay?.let(LocalDate::fromEpochDays)
    val end = endDay?.let(LocalDate::fromEpochDays)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when {
                        camp == null -> Res.string.camp_new
                        template -> Res.string.template_edit
                        else -> Res.string.camp_details
                    },
                ),
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                planName?.let {
                    Text(
                        stringResource(Res.string.plan_from, it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(Res.string.camp_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!template) {
                    OutlinedTextField(
                        value = place,
                        onValueChange = { place = it },
                        singleLine = true,
                        label = { Text(stringResource(Res.string.camp_place)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DateRow(start, end, onPick = { pickDates = true }) {
                        startDay = null
                        endDay = null
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    minLines = 3,
                    maxLines = 6,
                    label = { Text(stringResource(Res.string.camp_notes)) },
                    placeholder = { Text(stringResource(Res.string.camp_notes_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!template) DraftSwitch(checked = draft || start == null, enabled = start != null) { draft = it }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onConfirm(
                        (camp ?: PlannerProject()).copy(
                            name = name,
                            place = place,
                            startDate = start,
                            endDate = end?.takeIf { it != start },
                            draft = draft,
                            notes = notes,
                        ),
                    )
                },
            ) { Text(stringResource(if (camp == null) Res.string.camp_create else Res.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
    if (pickDates) {
        DatesDialog(
            start,
            end,
            onConfirm = { from, to ->
                startDay = from
                endDay = to
                pickDates = false
            },
            onDismiss = { pickDates = false },
        )
    }
}

@Composable
private fun DateRow(
    start: LocalDate?,
    end: LocalDate?,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    Surface(
        onClick = onPick,
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.heightIn(min = 56.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    stringResource(Res.string.camp_dates),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(campDates(start, end), style = MaterialTheme.typography.bodyLarge)
            }
            if (start != null) {
                IconButton(onClick = onClear) { Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.camp_clear_date)) }
            }
        }
    }
}

@Composable
private fun DraftSwitch(
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(Res.string.camp_draft), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(if (enabled) Res.string.camp_draft_hint else Res.string.camp_draft_undated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, colors = appSwitchColors())
    }
}

/** Material's range picker; only the first day picked is a camp of one day. It counts in UTC milliseconds. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatesDialog(
    start: LocalDate?,
    end: LocalDate?,
    onConfirm: (startDay: Long, endDay: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val picker =
        rememberDateRangePickerState(
            initialSelectedStartDateMillis = start?.let { it.toEpochDays() * DAY_MS },
            initialSelectedEndDateMillis = end?.let { it.toEpochDays() * DAY_MS },
        )
    val from = picker.selectedStartDateMillis?.div(DAY_MS)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(enabled = from != null, onClick = { onConfirm(from!!, picker.selectedEndDateMillis?.div(DAY_MS) ?: from) }) {
                Text(stringResource(Res.string.take_over))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    ) {
        DateRangePicker(
            state = picker,
            title = null,
            headline = {
                Text(
                    campDates(
                        from?.let(LocalDate::fromEpochDays),
                        (picker.selectedEndDateMillis?.div(DAY_MS) ?: from)?.let(LocalDate::fromEpochDays),
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 12.dp),
                )
            },
            modifier = Modifier.weight(1f),
        )
    }
}

/** The open camp's notes over the plan; a tap edits them. */
@Composable
internal fun NotesCard(
    notes: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingSurface(modifier = modifier, shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(stringResource(Res.string.camp_notes), style = MaterialTheme.typography.titleMedium)
            Text(notes, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}
