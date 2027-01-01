package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.sync.CloudGroup
import de.voculupo.historicalcamplayout.sync.CloudProblem
import de.voculupo.historicalcamplayout.sync.SyncState
import de.voculupo.historicalcamplayout.sync.SyncViewModel
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_people
import lagerplaner.composeapp.generated.resources.info_privacy
import lagerplaner.composeapp.generated.resources.info_privacy_url
import lagerplaner.composeapp.generated.resources.people_crew
import lagerplaner.composeapp.generated.resources.sync_account_delete
import lagerplaner.composeapp.generated.resources.sync_account_delete_text
import lagerplaner.composeapp.generated.resources.sync_connecting
import lagerplaner.composeapp.generated.resources.sync_deleted_here
import lagerplaner.composeapp.generated.resources.sync_deleted_keep
import lagerplaner.composeapp.generated.resources.sync_deleted_team
import lagerplaner.composeapp.generated.resources.sync_deleted_team_title
import lagerplaner.composeapp.generated.resources.sync_deleted_text
import lagerplaner.composeapp.generated.resources.sync_deleted_title
import lagerplaner.composeapp.generated.resources.sync_group_create
import lagerplaner.composeapp.generated.resources.sync_group_facts
import lagerplaner.composeapp.generated.resources.sync_group_join
import lagerplaner.composeapp.generated.resources.sync_group_name
import lagerplaner.composeapp.generated.resources.sync_groups
import lagerplaner.composeapp.generated.resources.sync_groups_hint
import lagerplaner.composeapp.generated.resources.sync_intro
import lagerplaner.composeapp.generated.resources.sync_invite_code
import lagerplaner.composeapp.generated.resources.sync_join
import lagerplaner.composeapp.generated.resources.sync_join_later
import lagerplaner.composeapp.generated.resources.sync_join_opened
import lagerplaner.composeapp.generated.resources.sync_join_signing_in
import lagerplaner.composeapp.generated.resources.sync_join_title
import lagerplaner.composeapp.generated.resources.sync_now
import lagerplaner.composeapp.generated.resources.sync_own
import lagerplaner.composeapp.generated.resources.sync_own_hint
import lagerplaner.composeapp.generated.resources.sync_problem_denied
import lagerplaner.composeapp.generated.resources.sync_problem_invite
import lagerplaner.composeapp.generated.resources.sync_problem_last_lead
import lagerplaner.composeapp.generated.resources.sync_problem_offline
import lagerplaner.composeapp.generated.resources.sync_problem_other
import lagerplaner.composeapp.generated.resources.sync_problem_sign_in
import lagerplaner.composeapp.generated.resources.sync_sign_in
import lagerplaner.composeapp.generated.resources.sync_sign_out
import lagerplaner.composeapp.generated.resources.sync_signed_in
import lagerplaner.composeapp.generated.resources.sync_status_done
import lagerplaner.composeapp.generated.resources.sync_status_offline
import lagerplaner.composeapp.generated.resources.sync_status_waiting
import lagerplaner.composeapp.generated.resources.sync_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private enum class NameDialog { CREATE, JOIN }

/** The account, the user's own devices and the groups they share camps with. */
@Composable
internal fun SyncDialog(
    viewModel: SyncViewModel,
    camps: List<PlannerProject>,
    onDismiss: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val request by viewModel.request.collectAsStateWithLifecycle()
    var naming by rememberSaveable { mutableStateOf<NameDialog?>(null) }
    var groupId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingAccount by rememberSaveable { mutableStateOf(false) }
    SheetDialog(Res.string.sync_title, onDismiss) {
        if (request.running) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::cancel) { Text(stringResource(Res.string.cancel)) }
            }
        }
        if (!state.accountKnown) return@SheetDialog Hint(Res.string.sync_connecting)
        val account = state.account
        if (account == null) {
            Text(stringResource(Res.string.sync_intro), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = viewModel::signIn, enabled = !request.running, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(Res.string.sync_sign_in))
            }
            PrivacyLink()
            return@SheetDialog
        }
        OwnDevices(state.syncOwn, viewModel::syncOwnCamps)
        if (state.syncOwn || state.shared.isNotEmpty()) SyncStatus(state, camps, running = request.running, onSync = viewModel::syncNow)
        Text(
            stringResource(Res.string.sync_groups),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp),
        )
        when {
            state.groups == null -> Hint(Res.string.sync_connecting)
            state.teams.isEmpty() -> Hint(Res.string.sync_groups_hint)
        }
        if (state.teams.isNotEmpty()) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column {
                    state.teams.forEachIndexed { i, group ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        GroupRow(group, camps = state.shared.values.count { it.groupId == group.id }) { groupId = group.id }
                    }
                }
            }
        }
        if (state.groups != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { naming = NameDialog.CREATE },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text(stringResource(Res.string.sync_group_create))
                }
                OutlinedButton(
                    onClick = { naming = NameDialog.JOIN },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text(stringResource(Res.string.sync_group_join))
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(stringResource(Res.string.sync_signed_in, account.name), modifier = Modifier.padding(horizontal = 8.dp))
        Row {
            TextButton(onClick = viewModel::signOut) { Text(stringResource(Res.string.sync_sign_out)) }
            TextButton(onClick = { deletingAccount = true }) {
                Text(stringResource(Res.string.sync_account_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    naming?.let { what ->
        NameInput(
            title = if (what == NameDialog.CREATE) Res.string.sync_group_create else Res.string.sync_group_join,
            label = if (what == NameDialog.CREATE) Res.string.sync_group_name else Res.string.sync_invite_code,
            onConfirm = {
                naming = null
                if (what == NameDialog.CREATE) viewModel.createGroup(it.take(80)) else viewModel.join(it)
            },
            onDismiss = { naming = null },
        )
    }
    state.teams.firstOrNull { it.id == groupId }?.let { group -> GroupDialog(group, viewModel, camps, onDismiss = { groupId = null }) }
    if (deletingAccount) {
        DangerDialog(
            title = stringResource(Res.string.sync_account_delete),
            text = stringResource(Res.string.sync_account_delete_text),
            confirm = stringResource(Res.string.delete),
            onConfirm = {
                deletingAccount = false
                viewModel.deleteAccount()
            },
            onDismiss = { deletingAccount = false },
        )
    }
}

@Composable
internal fun PrivacyLink() {
    val uriHandler = LocalUriHandler.current
    val privacy = stringResource(Res.string.info_privacy_url)
    // Opening fails when the system has no browser.
    TextButton(onClick = { runCatching { uriHandler.openUri(privacy) } }) { Text(stringResource(Res.string.info_privacy)) }
}

@Composable
private fun GroupRow(
    group: CloudGroup,
    camps: Int,
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier.clickable(onClick = onOpen).heightIn(min = 60.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(Res.drawable.ic_people), null)
        Column(modifier = Modifier.weight(1f)) {
            Text(group.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(Res.string.sync_group_facts, group.members.size, camps),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(painterResource(Res.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Hint(text: StringResource) =
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp),
    )

@Composable
private fun OwnDevices(
    on: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            modifier = Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(Res.string.sync_own), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(Res.string.sync_own_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = on, onCheckedChange = null)
        }
    }
}

/** Whether everything has arrived, before the user takes another device or loses the connection. */
@Composable
private fun SyncStatus(
    state: SyncState,
    camps: List<PlannerProject>,
    running: Boolean,
    onSync: () -> Unit,
) {
    val people = if (state.crewUnsent) listOf(stringResource(Res.string.people_crew)) else emptyList()
    val waiting = (camps.filter { it.id in state.unsent }.map { it.name } + people).joinToString()
    Row(
        modifier = Modifier.padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            when {
                state.groups == null -> stringResource(Res.string.sync_connecting)
                waiting.isEmpty() -> stringResource(Res.string.sync_status_done)
                state.offline -> stringResource(Res.string.sync_status_offline, waiting)
                else -> stringResource(Res.string.sync_status_waiting, waiting)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onSync, enabled = !running) { Text(stringResource(Res.string.sync_now)) }
    }
}

@Composable
private fun NameInput(
    title: StringResource,
    label: StringResource,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    TextInputDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(200) },
                singleLine = true,
                label = { Text(stringResource(label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { Button(enabled = text.isNotBlank(), onClick = { onConfirm(text) }) { Text(stringResource(title)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** After a tap on an invitation link. Stays until the group is there, with the progress and a way to cancel. */
@Composable
internal fun OpenedInvitationDialog(viewModel: SyncViewModel) {
    val code by viewModel.opened.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val request by viewModel.request.collectAsStateWithLifecycle()
    if (code == null || !state.accountKnown) return
    val dismiss = {
        if (request.running) viewModel.cancel()
        viewModel.dismissOpened()
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(Res.string.sync_join_title)) },
        text = {
            Column {
                Text(stringResource(Res.string.sync_join_opened))
                PrivacyLink()
                if (request.running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = !request.running, onClick = viewModel::joinOpened) {
                Text(stringResource(if (state.account == null) Res.string.sync_join_signing_in else Res.string.sync_join))
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(Res.string.sync_join_later)) } },
    )
}

/** One camp after the other. It has no way around the decision, as the camp would hang between the devices. */
@Composable
internal fun DeletedElsewhereDialog(viewModel: SyncViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val (campId, name) = state.deletedElsewhere.entries.firstOrNull() ?: return
    AlertDialog(
        onDismissRequest = {},
        title = {
            Text(
                stringResource(
                    if (state.teamOf(campId) ==
                        null
                    ) {
                        Res.string.sync_deleted_title
                    } else {
                        Res.string.sync_deleted_team_title
                    },
                    name,
                ),
            )
        },
        text = { Text(stringResource(if (state.teamOf(campId) == null) Res.string.sync_deleted_text else Res.string.sync_deleted_team)) },
        confirmButton = {
            Button(onClick = { viewModel.endDeleted(campId, keep = true) }) { Text(stringResource(Res.string.sync_deleted_keep)) }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.endDeleted(campId, keep = false) }) {
                Text(stringResource(Res.string.sync_deleted_here), color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

/** What went wrong with something the user asked for, wherever in the app that was. */
@Composable
internal fun SyncProblemDialog(viewModel: SyncViewModel) {
    val request by viewModel.request.collectAsStateWithLifecycle()
    val problem = request.problem ?: return
    AlertDialog(
        onDismissRequest = viewModel::dismissProblem,
        confirmButton = { TextButton(onClick = viewModel::dismissProblem) { Text(stringResource(Res.string.close)) } },
        text = { Text(stringResource(problem.text)) },
    )
}

private val CloudProblem.text
    get() =
        when (this) {
            CloudProblem.OFFLINE -> Res.string.sync_problem_offline
            CloudProblem.DENIED -> Res.string.sync_problem_denied
            CloudProblem.BAD_INVITE -> Res.string.sync_problem_invite
            CloudProblem.LAST_LEAD -> Res.string.sync_problem_last_lead
            CloudProblem.SIGN_IN_AGAIN -> Res.string.sync_problem_sign_in
            CloudProblem.OUTDATED, CloudProblem.OTHER -> Res.string.sync_problem_other
        }
