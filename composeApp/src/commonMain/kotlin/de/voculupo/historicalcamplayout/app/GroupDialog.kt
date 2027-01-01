package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.sync.CloudGroup
import de.voculupo.historicalcamplayout.sync.GroupMember
import de.voculupo.historicalcamplayout.sync.GroupRole
import de.voculupo.historicalcamplayout.sync.SyncViewModel
import kotlinx.coroutines.flow.first
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.application_copied
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.people
import lagerplaner.composeapp.generated.resources.sync_group_camps
import lagerplaner.composeapp.generated.resources.sync_group_delete
import lagerplaner.composeapp.generated.resources.sync_group_delete_title
import lagerplaner.composeapp.generated.resources.sync_group_end_text
import lagerplaner.composeapp.generated.resources.sync_group_end_title
import lagerplaner.composeapp.generated.resources.sync_group_leave
import lagerplaner.composeapp.generated.resources.sync_group_name
import lagerplaner.composeapp.generated.resources.sync_group_new
import lagerplaner.composeapp.generated.resources.sync_group_no_camps
import lagerplaner.composeapp.generated.resources.sync_invite
import lagerplaner.composeapp.generated.resources.sync_invite_copy
import lagerplaner.composeapp.generated.resources.sync_invite_end
import lagerplaner.composeapp.generated.resources.sync_invite_hint
import lagerplaner.composeapp.generated.resources.sync_invite_message
import lagerplaner.composeapp.generated.resources.sync_invite_share
import lagerplaner.composeapp.generated.resources.sync_invite_text
import lagerplaner.composeapp.generated.resources.sync_member_remove
import lagerplaner.composeapp.generated.resources.sync_member_remove_text
import lagerplaner.composeapp.generated.resources.sync_member_remove_title
import lagerplaner.composeapp.generated.resources.sync_member_you
import lagerplaner.composeapp.generated.resources.sync_role_lead
import lagerplaner.composeapp.generated.resources.sync_role_lead_hint
import lagerplaner.composeapp.generated.resources.sync_role_planner
import lagerplaner.composeapp.generated.resources.sync_role_planner_hint
import lagerplaner.composeapp.generated.resources.sync_role_viewer
import lagerplaner.composeapp.generated.resources.sync_role_viewer_hint
import lagerplaner.composeapp.generated.resources.sync_share_confirm
import lagerplaner.composeapp.generated.resources.sync_share_text
import lagerplaner.composeapp.generated.resources.sync_share_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun GroupDialog(
    group: CloudGroup,
    viewModel: SyncViewModel,
    camps: List<PlannerProject>,
    onDismiss: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val request by viewModel.request.collectAsStateWithLifecycle()
    val me = state.account?.id.orEmpty()
    val leads = group.roleOf(me) == GroupRole.LEAD
    var memberId by rememberSaveable { mutableStateOf<String?>(null) }
    var ending by rememberSaveable { mutableStateOf(false) }
    SheetDialog(group.name, onDismiss) {
        if (request.running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Heading(Res.string.people)
        Rows(group.members) { member ->
            // The last lead would leave nobody to take care of the group.
            val canChange = leads && !group.isOnlyLead(member.id)
            MemberRow(member, isMe = member.id == me, onOpen = if (canChange) ({ memberId = member.id }) else null)
        }
        if (leads) {
            Button(onClick = { viewModel.invite(group.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(Res.string.sync_invite))
            }
        }
        Heading(Res.string.sync_group_camps)
        val shared = camps.filter { state.shared[it.id]?.groupId == group.id }.sortedBy { it.startDate }
        if (shared.isEmpty()) Hint(Res.string.sync_group_no_camps)
        Rows(shared) { camp ->
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(camp.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(campDates(camp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextButton(onClick = { ending = true }) {
            Text(
                stringResource(if (group.members.size == 1) Res.string.sync_group_delete else Res.string.sync_group_leave),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
    request.invitation?.takeIf { it.first == group.id }?.let { (_, link) -> InvitationDialog(group, link, viewModel) }
    group.members.firstOrNull { it.id == memberId }?.let { member ->
        MemberDialog(group, member, isMe = member.id == me, viewModel, onDismiss = { memberId = null })
    }
    if (ending) {
        val alone = group.members.size == 1
        DangerDialog(
            title = stringResource(if (alone) Res.string.sync_group_delete_title else Res.string.sync_group_end_title, group.name),
            text = stringResource(Res.string.sync_group_end_text),
            confirm = stringResource(if (alone) Res.string.sync_group_delete else Res.string.sync_group_leave),
            onConfirm = {
                ending = false
                if (alone) viewModel.deleteGroup(group) else viewModel.leave(group)
            },
            onDismiss = { ending = false },
        )
    }
}

@Composable
private fun Heading(text: StringResource) =
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 8.dp, top = 8.dp),
    )

@Composable
private fun <T> Rows(
    items: List<T>,
    row: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column {
            items.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(item)
            }
        }
    }
}

internal val GroupRole.label
    get() =
        when (this) {
            GroupRole.LEAD -> Res.string.sync_role_lead
            GroupRole.PLANNER -> Res.string.sync_role_planner
            GroupRole.VIEWER -> Res.string.sync_role_viewer
        }

private val GroupRole.meaning
    get() =
        when (this) {
            GroupRole.LEAD -> Res.string.sync_role_lead_hint
            GroupRole.PLANNER -> Res.string.sync_role_planner_hint
            GroupRole.VIEWER -> Res.string.sync_role_viewer_hint
        }

@Composable
private fun MemberRow(
    member: GroupMember,
    isMe: Boolean,
    onOpen: (() -> Unit)?,
) {
    Row(
        modifier =
            Modifier
                .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
                .heightIn(min = 60.dp)
                .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text(member.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (isMe) stringResource(Res.string.sync_member_you, member.name) else member.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(member.role.meaning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val color = if (onOpen != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        Text(stringResource(member.role.label), style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** What one person may do, and the way to take them out. */
@Composable
private fun MemberDialog(
    group: CloudGroup,
    member: GroupMember,
    isMe: Boolean,
    viewModel: SyncViewModel,
    onDismiss: () -> Unit,
) {
    var removing by rememberSaveable { mutableStateOf(false) }
    if (removing) {
        return DangerDialog(
            title = stringResource(Res.string.sync_member_remove_title, member.name),
            text = stringResource(Res.string.sync_member_remove_text),
            confirm = stringResource(Res.string.sync_member_remove),
            onConfirm = {
                viewModel.removeMember(group, member.id)
                onDismiss()
            },
            onDismiss = { removing = false },
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(member.name) },
        text = {
            Column {
                GroupRole.entries.forEach { role ->
                    PickRow(role == member.role, stringResource(role.label), stringResource(role.meaning)) {
                        if (role != member.role) viewModel.setRole(group, member.id, role)
                        onDismiss()
                    }
                }
                if (!isMe) {
                    TextButton(onClick = { removing = true }, modifier = Modifier.padding(top = 8.dp)) {
                        Text(stringResource(Res.string.sync_member_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } },
    )
}

@Composable
private fun PickRow(
    picked: Boolean,
    title: String,
    hint: String? = null,
    onPick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(picked, role = Role.RadioButton, onClick = onPick).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = picked, onClick = null)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Suppress("DEPRECATION") // The replacement clipboard has no common way to put plain text on it.
@Composable
private fun InvitationDialog(
    group: CloudGroup,
    link: String,
    viewModel: SyncViewModel,
) {
    val clipboard = LocalClipboardManager.current
    val share = shareLink()
    val message = stringResource(Res.string.sync_invite_message, group.name, link)
    var copied by remember(link) { mutableStateOf(false) }
    val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    val copy = {
        clipboard.setText(AnnotatedString(link))
        copied = true
    }
    val copyText = stringResource(if (copied) Res.string.application_copied else Res.string.sync_invite_copy)
    SheetDialog(Res.string.sync_invite, viewModel::dismissInvitation) {
        Text(stringResource(Res.string.sync_invite_text, group.name), style = MaterialTheme.typography.bodyMedium)
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            SelectionContainer { Text(link, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp)) }
        }
        if (share != null) {
            Button(onClick = { share(message) }, modifier = wide) { Text(stringResource(Res.string.sync_invite_share)) }
            OutlinedButton(onClick = copy, modifier = wide) { Text(copyText) }
        } else {
            Button(onClick = copy, modifier = wide) { Text(copyText) }
        }
        Hint(Res.string.sync_invite_hint)
        TextButton(onClick = { viewModel.endInvitations(group.id) }) {
            Text(stringResource(Res.string.sync_invite_end), color = MaterialTheme.colorScheme.error)
        }
    }
}

private const val NEW_GROUP = ""

/** Which group gets the camp, and what goes along. A new group can be made right here. */
@Composable
internal fun ShareCampDialog(
    campName: String,
    groups: List<CloudGroup>,
    onPick: (groupId: String) -> Unit,
    onNew: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf(groups.firstOrNull()?.id ?: NEW_GROUP) }
    var name by rememberSaveable { mutableStateOf("") }
    TextInputDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.sync_share_title, campName)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.forEach { group -> PickRow(picked == group.id, group.name) { picked = group.id } }
                if (groups.isNotEmpty()) {
                    PickRow(picked == NEW_GROUP, stringResource(Res.string.sync_group_new)) { picked = NEW_GROUP }
                }
                if (picked == NEW_GROUP) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(80) },
                        singleLine = true,
                        label = { Text(stringResource(Res.string.sync_group_name)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(stringResource(Res.string.sync_share_text, campName))
            }
        },
        confirmButton = {
            Button(
                enabled = picked != NEW_GROUP || name.isNotBlank(),
                onClick = { if (picked == NEW_GROUP) onNew(name) else onPick(picked) },
            ) { Text(stringResource(Res.string.sync_share_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
