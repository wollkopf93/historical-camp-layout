package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.sync.CloudGroup
import de.voculupo.historicalcamplayout.sync.GroupRole
import de.voculupo.historicalcamplayout.sync.SyncNews
import de.voculupo.historicalcamplayout.sync.SyncState
import de.voculupo.historicalcamplayout.sync.SyncViewModel
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.sync_connecting
import lagerplaner.composeapp.generated.resources.sync_done
import lagerplaner.composeapp.generated.resources.sync_group_name
import lagerplaner.composeapp.generated.resources.sync_group_new
import lagerplaner.composeapp.generated.resources.sync_invite
import lagerplaner.composeapp.generated.resources.sync_joined_empty
import lagerplaner.composeapp.generated.resources.sync_joined_planner
import lagerplaner.composeapp.generated.resources.sync_joined_title
import lagerplaner.composeapp.generated.resources.sync_joined_viewer
import lagerplaner.composeapp.generated.resources.sync_member_new_planner
import lagerplaner.composeapp.generated.resources.sync_member_new_text
import lagerplaner.composeapp.generated.resources.sync_member_new_title
import lagerplaner.composeapp.generated.resources.sync_member_new_viewer
import lagerplaner.composeapp.generated.resources.sync_own_ask_no
import lagerplaner.composeapp.generated.resources.sync_own_ask_text
import lagerplaner.composeapp.generated.resources.sync_own_ask_title
import lagerplaner.composeapp.generated.resources.sync_own_ask_yes
import lagerplaner.composeapp.generated.resources.sync_share_confirm
import lagerplaner.composeapp.generated.resources.sync_share_sign_in
import lagerplaner.composeapp.generated.resources.sync_share_text
import lagerplaner.composeapp.generated.resources.sync_share_title
import lagerplaner.composeapp.generated.resources.sync_shared_text
import lagerplaner.composeapp.generated.resources.sync_shared_text_lead
import lagerplaner.composeapp.generated.resources.sync_shared_title
import lagerplaner.composeapp.generated.resources.sync_sign_in
import lagerplaner.composeapp.generated.resources.sync_understood
import org.jetbrains.compose.resources.stringResource

private const val NEW_GROUP = ""

/** The groups this camp can go to; none when it already is in one. */
private fun SyncState.groupsFor(campId: String): List<CloudGroup> =
    if (teamOf(campId) != null) emptyList() else teams.filter { it.roleOf(account?.id.orEmpty())?.canPlan == true }

/** From the camp to the group: signing in when needed, then which group gets it. Closes once the camp is shared. */
@Composable
internal fun ShareCampDialog(
    camp: PlannerProject,
    viewModel: SyncViewModel,
    onDismiss: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val request by viewModel.request.collectAsStateWithLifecycle()
    val isShared = state.teamOf(camp.id) != null
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(isShared) { if (isShared) currentOnDismiss() }
    if (isShared) return
    if (state.accountKnown && state.account != null && state.groups != null) {
        return PickGroupDialog(
            camp.name,
            state.groupsFor(camp.id),
            running = request.running,
            onPick = { viewModel.share(camp.id, it) },
            onNew = { viewModel.shareWithNew(camp.id, it) },
            onDismiss = onDismiss,
        )
    }
    val signedOut = state.accountKnown && state.account == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.sync_share_title, camp.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(if (signedOut) Res.string.sync_share_sign_in else Res.string.sync_connecting))
                if (signedOut) PrivacyLink()
                if (request.running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            if (signedOut) {
                Button(enabled = !request.running, onClick = viewModel::signInFirst) { Text(stringResource(Res.string.sync_sign_in)) }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (request.running) viewModel.cancel()
                    onDismiss()
                },
            ) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

/** Which group gets the camp, and what goes along. A new group can be made right here. */
@Composable
private fun PickGroupDialog(
    campName: String,
    groups: List<CloudGroup>,
    running: Boolean,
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
                if (running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = !running && (picked != NEW_GROUP || name.isNotBlank()),
                onClick = { if (picked == NEW_GROUP) onNew(name) else onPick(picked) },
            ) { Text(stringResource(Res.string.sync_share_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** What worked, and the likely next step: see [SyncNews]. */
@Composable
internal fun SyncNewsDialog(
    viewModel: SyncViewModel,
    camps: List<PlannerProject>,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val request by viewModel.request.collectAsStateWithLifecycle()
    when (val news = request.news) {
        null -> {
            NewMemberDialog(viewModel, state)
        }

        SyncNews.SignedIn -> {
            NewsDialog(
                title = stringResource(Res.string.sync_own_ask_title),
                text = stringResource(Res.string.sync_own_ask_text),
                confirm = stringResource(Res.string.sync_own_ask_yes),
                onConfirm = {
                    viewModel.syncOwnCamps(true)
                    viewModel.dismissNews()
                },
                dismiss = stringResource(Res.string.sync_own_ask_no),
                onDismiss = viewModel::dismissNews,
            )
        }

        is SyncNews.Shared -> {
            val group = state.teams.firstOrNull { it.id == news.groupId } ?: return
            val leads = group.roleOf(state.account?.id.orEmpty()) == GroupRole.LEAD
            val name = camps.firstOrNull { it.id == news.campId }?.name.orEmpty()
            NewsDialog(
                title = stringResource(Res.string.sync_shared_title, name, group.name),
                text = stringResource(if (leads) Res.string.sync_shared_text_lead else Res.string.sync_shared_text),
                confirm = stringResource(if (leads) Res.string.sync_invite else Res.string.sync_done),
                onConfirm = if (leads) ({ viewModel.invite(group.id) }) else viewModel::dismissNews,
                dismiss = if (leads) stringResource(Res.string.sync_done) else null,
                onDismiss = viewModel::dismissNews,
                running = request.running,
            )
        }

        is SyncNews.Joined -> {
            val group = state.teams.firstOrNull { it.id == news.groupId } ?: return
            val isEmpty = state.shared.values.none { it.groupId == group.id }
            val looksOn = group.roleOf(state.account?.id.orEmpty()) == GroupRole.VIEWER
            NewsDialog(
                title = stringResource(Res.string.sync_joined_title, group.name),
                text =
                    listOfNotNull(
                        stringResource(if (looksOn) Res.string.sync_joined_viewer else Res.string.sync_joined_planner),
                        if (isEmpty) stringResource(Res.string.sync_joined_empty) else null,
                    ).joinToString(" "),
                confirm = stringResource(Res.string.sync_understood),
                onConfirm = viewModel::dismissNews,
                onDismiss = viewModel::dismissNews,
            )
        }
    }
}

/** One after the other, for whoever leads the group. */
@Composable
private fun NewMemberDialog(
    viewModel: SyncViewModel,
    state: SyncState,
) {
    val (groupId, members) = state.newMembers.entries.firstOrNull() ?: return
    val group = state.teams.firstOrNull { it.id == groupId } ?: return
    val member = members.first()
    NewsDialog(
        title = stringResource(Res.string.sync_member_new_title, member.name, group.name),
        text = stringResource(Res.string.sync_member_new_text, member.name),
        confirm = stringResource(Res.string.sync_member_new_planner),
        onConfirm = { viewModel.greet(group, member.id, GroupRole.PLANNER) },
        dismiss = stringResource(Res.string.sync_member_new_viewer),
        onDismiss = { viewModel.greet(group, member.id) },
    )
}

@Composable
private fun NewsDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String? = null,
    running: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text)
                if (running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(enabled = !running, onClick = onConfirm) { Text(confirm) } },
        dismissButton = { if (dismiss != null) TextButton(onClick = onDismiss) { Text(dismiss) } },
    )
}
