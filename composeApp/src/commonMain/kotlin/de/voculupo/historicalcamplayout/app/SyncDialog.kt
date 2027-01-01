package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.voculupo.historicalcamplayout.sync.CloudGroup
import de.voculupo.historicalcamplayout.sync.CloudProblem
import de.voculupo.historicalcamplayout.sync.GroupMember
import de.voculupo.historicalcamplayout.sync.GroupRole
import de.voculupo.historicalcamplayout.sync.SyncState
import de.voculupo.historicalcamplayout.sync.SyncViewModel
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.sync_account_delete
import lagerplaner.composeapp.generated.resources.sync_account_delete_text
import lagerplaner.composeapp.generated.resources.sync_connecting
import lagerplaner.composeapp.generated.resources.sync_group_create
import lagerplaner.composeapp.generated.resources.sync_group_delete
import lagerplaner.composeapp.generated.resources.sync_group_end_text
import lagerplaner.composeapp.generated.resources.sync_group_end_title
import lagerplaner.composeapp.generated.resources.sync_group_join
import lagerplaner.composeapp.generated.resources.sync_group_leave
import lagerplaner.composeapp.generated.resources.sync_group_name
import lagerplaner.composeapp.generated.resources.sync_groups
import lagerplaner.composeapp.generated.resources.sync_groups_hint
import lagerplaner.composeapp.generated.resources.sync_intro
import lagerplaner.composeapp.generated.resources.sync_invite
import lagerplaner.composeapp.generated.resources.sync_invite_code
import lagerplaner.composeapp.generated.resources.sync_invite_hint
import lagerplaner.composeapp.generated.resources.sync_key
import lagerplaner.composeapp.generated.resources.sync_key_enter
import lagerplaner.composeapp.generated.resources.sync_key_hint
import lagerplaner.composeapp.generated.resources.sync_key_lost
import lagerplaner.composeapp.generated.resources.sync_key_lost_text
import lagerplaner.composeapp.generated.resources.sync_key_new
import lagerplaner.composeapp.generated.resources.sync_key_show
import lagerplaner.composeapp.generated.resources.sync_locked_group
import lagerplaner.composeapp.generated.resources.sync_locked_own
import lagerplaner.composeapp.generated.resources.sync_member_remove
import lagerplaner.composeapp.generated.resources.sync_member_you
import lagerplaner.composeapp.generated.resources.sync_own
import lagerplaner.composeapp.generated.resources.sync_own_hint
import lagerplaner.composeapp.generated.resources.sync_problem_denied
import lagerplaner.composeapp.generated.resources.sync_problem_invite
import lagerplaner.composeapp.generated.resources.sync_problem_last_lead
import lagerplaner.composeapp.generated.resources.sync_problem_locked
import lagerplaner.composeapp.generated.resources.sync_problem_offline
import lagerplaner.composeapp.generated.resources.sync_problem_other
import lagerplaner.composeapp.generated.resources.sync_problem_sign_in
import lagerplaner.composeapp.generated.resources.sync_role_lead
import lagerplaner.composeapp.generated.resources.sync_role_planner
import lagerplaner.composeapp.generated.resources.sync_role_viewer
import lagerplaner.composeapp.generated.resources.sync_share
import lagerplaner.composeapp.generated.resources.sync_share_text
import lagerplaner.composeapp.generated.resources.sync_sign_in
import lagerplaner.composeapp.generated.resources.sync_sign_out
import lagerplaner.composeapp.generated.resources.sync_signed_in
import lagerplaner.composeapp.generated.resources.sync_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private enum class NameDialog { CREATE, JOIN }

/** The account, the user's own devices and the groups they share camps with. */
@Composable
internal fun SyncDialog(
    viewModel: SyncViewModel,
    onDismiss: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val request by viewModel.request.collectAsStateWithLifecycle()
    var naming by rememberSaveable { mutableStateOf<NameDialog?>(null) }
    var endingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingAccount by rememberSaveable { mutableStateOf(false) }
    SheetDialog(Res.string.sync_title, onDismiss) {
        if (request.running) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::cancel) { Text(stringResource(Res.string.cancel)) }
            }
        }
        val account = state.account
        if (account == null) {
            Text(stringResource(Res.string.sync_intro), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = viewModel::signIn, enabled = !request.running, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(Res.string.sync_sign_in))
            }
            return@SheetDialog
        }
        OwnDevices(state.syncOwn, viewModel::syncOwnCamps)
        state.own?.takeIf { state.syncOwn }?.let { own ->
            if (state.isLocked(own)) {
                LockedNames(own, mayReplace = true, viewModel)
            } else {
                viewModel.keyText(own.id)?.let { KeyForNextDevice(it) }
            }
        }
        Text(
            stringResource(Res.string.sync_groups),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp),
        )
        when {
            state.groups == null -> Hint(Res.string.sync_connecting)
            state.teams.isEmpty() -> Hint(Res.string.sync_groups_hint)
        }
        state.teams.forEach { group ->
            GroupCard(
                group,
                me = account.id,
                isLocked = state.isLocked(group),
                invitation = request.invitation?.takeIf { it.first == group.id }?.second,
                viewModel,
                onEnd = { endingId = group.id },
            )
        }
        if (state.groups != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { naming = NameDialog.CREATE }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(Res.string.sync_group_create))
                }
                OutlinedButton(onClick = { naming = NameDialog.JOIN }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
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
                if (what == NameDialog.CREATE) viewModel.createGroup(it) else viewModel.join(it)
            },
            onDismiss = { naming = null },
        )
    }
    state.teams.firstOrNull { it.id == endingId }?.let { group ->
        val alone = group.members.size == 1
        DangerDialog(
            title = stringResource(Res.string.sync_group_end_title, group.name),
            text = stringResource(Res.string.sync_group_end_text),
            confirm = stringResource(if (alone) Res.string.sync_group_delete else Res.string.sync_group_leave),
            onConfirm = {
                endingId = null
                if (alone) viewModel.deleteGroup(group) else viewModel.leave(group)
            },
            onDismiss = { endingId = null },
        )
    }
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
private fun Hint(text: StringResource) =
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

@Composable
private fun GroupCard(
    group: CloudGroup,
    me: String,
    isLocked: Boolean,
    invitation: String?,
    viewModel: SyncViewModel,
    onEnd: () -> Unit,
) {
    val leads = group.roleOf(me) == GroupRole.LEAD
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(group.name, style = MaterialTheme.typography.titleSmall)
            group.members.forEach { member ->
                MemberRow(
                    member,
                    isMe = member.id == me,
                    // The last lead would leave nobody to take care of the group.
                    canChange = leads && !group.isOnlyLead(member.id),
                    onRole = { viewModel.setRole(group, member.id, it) },
                    onRemove = { viewModel.removeMember(group, member.id) },
                )
            }
            if (isLocked) LockedNames(group, mayReplace = leads, viewModel)
            if (invitation != null) {
                SelectionContainer {
                    Text(
                        invitation,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Text(
                    stringResource(Res.string.sync_invite_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row {
                if (leads) TextButton(onClick = { viewModel.invite(group.id) }) { Text(stringResource(Res.string.sync_invite)) }
                TextButton(onClick = onEnd) {
                    Text(stringResource(if (group.members.size == 1) Res.string.sync_group_delete else Res.string.sync_group_leave))
                }
            }
        }
    }
}

/** The names are sealed with a key that only the devices have, so the user carries it to the next one. */
@Composable
private fun KeyForNextDevice(key: String) {
    var shown by rememberSaveable { mutableStateOf(false) }
    if (!shown) {
        TextButton(onClick = { shown = true }) { Text(stringResource(Res.string.sync_key_show)) }
        return
    }
    SelectionContainer(modifier = Modifier.padding(horizontal = 8.dp)) { Text(key, style = MaterialTheme.typography.titleMedium) }
    Hint(Res.string.sync_key_hint)
}

@Composable
private fun LockedNames(
    group: CloudGroup,
    mayReplace: Boolean,
    viewModel: SyncViewModel,
) {
    var entering by rememberSaveable { mutableStateOf(false) }
    var replacing by rememberSaveable { mutableStateOf(false) }
    Hint(if (group.personal) Res.string.sync_locked_own else Res.string.sync_locked_group)
    Row {
        TextButton(onClick = { entering = true }) { Text(stringResource(Res.string.sync_key_enter)) }
        if (mayReplace) TextButton(onClick = { replacing = true }) { Text(stringResource(Res.string.sync_key_lost)) }
    }
    if (entering) {
        NameInput(
            title = Res.string.sync_key_enter,
            label = Res.string.sync_key,
            onConfirm = {
                entering = false
                viewModel.unlock(group, it)
            },
            onDismiss = { entering = false },
        )
    }
    if (replacing) {
        DangerDialog(
            title = stringResource(Res.string.sync_key_lost),
            text = stringResource(Res.string.sync_key_lost_text),
            confirm = stringResource(Res.string.sync_key_new),
            onConfirm = {
                replacing = false
                viewModel.newKey(group)
            },
            onDismiss = { replacing = false },
        )
    }
}

private val GroupRole.label
    get() =
        when (this) {
            GroupRole.LEAD -> Res.string.sync_role_lead
            GroupRole.PLANNER -> Res.string.sync_role_planner
            GroupRole.VIEWER -> Res.string.sync_role_viewer
        }

@Composable
private fun MemberRow(
    member: GroupMember,
    isMe: Boolean,
    canChange: Boolean,
    onRole: (GroupRole) -> Unit,
    onRemove: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(modifier = Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (isMe) stringResource(Res.string.sync_member_you, member.name) else member.name,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!canChange) {
            Text(stringResource(member.role.label), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Row
        }
        Box {
            TextButton(onClick = { open = true }) { Text(stringResource(member.role.label)) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                GroupRole.entries.forEach { role ->
                    DropdownMenuItem(
                        text = { Text(stringResource(role.label)) },
                        onClick = {
                            open = false
                            if (role != member.role) onRole(role)
                        },
                    )
                }
                if (!isMe) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.sync_member_remove), color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            open = false
                            onRemove()
                        },
                    )
                }
            }
        }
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
                onValueChange = { text = it.take(80) },
                singleLine = true,
                label = { Text(stringResource(label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { Button(enabled = text.isNotBlank(), onClick = { onConfirm(text) }) { Text(stringResource(title)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** Which group gets the camp, and what goes along. */
@Composable
internal fun ShareCampDialog(
    campName: String,
    groups: List<CloudGroup>,
    onPick: (groupId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.sync_share)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.sync_share_text, campName))
                groups.forEach { group ->
                    OutlinedButton(
                        onClick = { onPick(group.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(group.name) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** The groups this camp can go to; none when it already is in one. */
internal fun SyncState.groupsFor(campId: String): List<CloudGroup> =
    if (teamOf(campId) != null) emptyList() else teams.filter { it.roleOf(account?.id.orEmpty())?.canPlan == true }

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
            CloudProblem.LOCKED -> Res.string.sync_problem_locked
            CloudProblem.LAST_LEAD -> Res.string.sync_problem_last_lead
            CloudProblem.SIGN_IN_AGAIN -> Res.string.sync_problem_sign_in
            CloudProblem.OUTDATED, CloudProblem.OTHER -> Res.string.sync_problem_other
        }
