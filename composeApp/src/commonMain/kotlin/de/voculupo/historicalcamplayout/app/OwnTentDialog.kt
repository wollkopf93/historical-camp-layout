package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.inventory.searchPresets
import de.voculupo.historicalcamplayout.listedNames
import de.voculupo.historicalcamplayout.rememberPresetNames
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.save
import lagerplaner.composeapp.generated.resources.search_preset
import lagerplaner.composeapp.generated.resources.tent_ask_no
import lagerplaner.composeapp.generated.resources.tent_ask_owner
import lagerplaner.composeapp.generated.resources.tent_ask_owners
import lagerplaner.composeapp.generated.resources.tent_ask_text
import lagerplaner.composeapp.generated.resources.tent_ask_yes
import lagerplaner.composeapp.generated.resources.tent_name
import lagerplaner.composeapp.generated.resources.tent_own_name_hint
import lagerplaner.composeapp.generated.resources.tent_own_remove
import lagerplaner.composeapp.generated.resources.tent_own_text
import lagerplaner.composeapp.generated.resources.tent_own_title
import lagerplaner.composeapp.generated.resources.tent_own_type
import org.jetbrains.compose.resources.stringResource

/** Name and owners of one of the group's tents. */
@Composable
internal fun OwnTentDialog(
    tent: OwnTent,
    typeName: String,
    /** Who it can belong to. */
    people: List<CrewMember>,
    onSave: (OwnTent) -> Unit,
    onDismiss: () -> Unit,
    /** Null for a tent that is not one of theirs yet. */
    onRemove: (() -> Unit)? = null,
) {
    var name by rememberSaveable(tent.id) { mutableStateOf(tent.name) }
    var ownerIds by rememberSaveable(tent.id) { mutableStateOf(tent.owners.map { it.id }) }
    val choices = (tent.owners + people).distinctBy { it.id }
    TextInputDialog(
        onDismissRequest = onDismiss,
        title = { Text(typeName) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(Res.string.tent_own_title), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    choices.forEach { person ->
                        val owns = person.id in ownerIds
                        FilterChip(
                            selected = owns,
                            onClick = { ownerIds = if (owns) ownerIds - person.id else ownerIds + person.id },
                            label = { Text(person.name) },
                            trailingIcon = if (person.child) ({ ChildBadge() }) else null,
                        )
                    }
                }
                Text(
                    stringResource(Res.string.tent_own_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(Res.string.tent_name)) },
                    supportingText = { Text(stringResource(Res.string.tent_own_name_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onRemove != null) {
                    TextButton(onClick = onRemove) {
                        Text(stringResource(Res.string.tent_own_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(tent.copy(name = name, owners = choices.filter { it.id in ownerIds })) }) {
                Text(stringResource(Res.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** Which type a new tent of the group is. */
@Composable
internal fun TentTypeDialog(
    presets: List<TentPreset>,
    onPick: (presetId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val names = rememberPresetNames(presets)
    var query by rememberSaveable { mutableStateOf("") }
    val tents = remember(presets) { presets.filterNot(GeometryEngine::isSunSailPreset) }
    val found =
        remember(tents, names, query) {
            searchPresets(tents, names, query).let { found -> if (query.isBlank()) found.sortedBy { names[it.id] } else found }
        }
    TextInputDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.tent_own_type)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.search_preset)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(found, key = { it.id }) { preset ->
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { onPick(preset.id) }
                                    .heightIn(min = 48.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text(names.getValue(preset.id), style = MaterialTheme.typography.bodyLarge) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
        dismissButton = {},
    )
}

/** A tent was picked whose owners are not coming: bring them along, or is it lent? */
@Composable
internal fun AskOwnersDialog(
    tent: OwnTent,
    onAnswer: (withOwners: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val question = if (tent.owners.size == 1) Res.string.tent_ask_owner else Res.string.tent_ask_owners
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(question, listedNames(tent.owners.map { it.name }))) },
        text = { Text(stringResource(Res.string.tent_ask_text)) },
        confirmButton = { Button(onClick = { onAnswer(true) }) { Text(stringResource(Res.string.tent_ask_yes)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
                TextButton(onClick = { onAnswer(false) }) { Text(stringResource(Res.string.tent_ask_no)) }
            }
        },
    )
}
