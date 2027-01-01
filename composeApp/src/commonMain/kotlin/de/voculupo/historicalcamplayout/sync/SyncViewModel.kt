package de.voculupo.historicalcamplayout.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.features.planner.state.CampSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the user asked the server for last. */
data class SyncRequest(
    val running: Boolean = false,
    val problem: CloudProblem? = null,
    /** The link of the newest invitation, by its group. */
    val invitation: Pair<String, String>? = null,
)

/** The dialog for devices and groups, and the sync itself for as long as the app is open. */
class SyncViewModel internal constructor(
    session: CampSession,
    storage: ProjectStorage,
    private val cloud: CampCloud,
) : ViewModel() {
    private val sync = CampSync(session, storage, cloud)
    val state: StateFlow<SyncState> = sync.state

    private val _request = MutableStateFlow(SyncRequest())
    val request: StateFlow<SyncRequest> = _request.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch { sync.run() }
    }

    fun signIn() = ask { cloud.signIn() }

    /** The browser may have been closed, which the app doesn't notice. */
    fun cancel() {
        job?.cancel()
        _request.update { it.copy(running = false) }
    }

    fun signOut() =
        ask {
            sync.sendAll()
            cloud.signOut()
        }

    fun inFront(yes: Boolean) = sync.inFront(yes)

    /** Before the app ends. */
    suspend fun sendAll() = sync.sendAll()

    fun deleteAccount() = ask { sync.deleteAccount() }

    fun syncOwnCamps(on: Boolean) = sync.syncOwnCamps(on)

    /** See [SyncState.deletedElsewhere]. */
    fun endDeleted(
        campId: String,
        keep: Boolean,
    ) = sync.endDeleted(campId, keep)

    fun createGroup(name: String) = ask { cloud.createGroup(name.trim()) }

    fun join(link: String) = ask { cloud.join(inviteCode(link)) }

    /** What came with a link the user opened. Nobody joins before they agreed. */
    val opened: StateFlow<String?> = OpenedInvitation.code

    fun dismissOpened() = OpenedInvitation.done()

    fun joinOpened() {
        val code = opened.value ?: return
        ask {
            if (state.value.account != null || cloud.signIn()) {
                OpenedInvitation.done()
                cloud.join(code)
            }
        }
    }

    fun invite(groupId: String) =
        ask {
            val code = cloud.invite(groupId)
            _request.update { it.copy(invitation = groupId to inviteLink(code, cloud.isTest)) }
        }

    fun endInvitations(groupId: String) =
        ask {
            cloud.endInvitations(groupId)
            dismissInvitation()
        }

    fun dismissInvitation() = _request.update { it.copy(invitation = null) }

    fun setRole(
        group: CloudGroup,
        memberId: String,
        role: GroupRole,
    ) = ask { cloud.setRole(group, memberId, role) }

    fun removeMember(
        group: CloudGroup,
        memberId: String,
    ) = ask { cloud.removeMember(group, memberId) }

    fun leave(group: CloudGroup) = ask { sync.leave(group) }

    fun deleteGroup(group: CloudGroup) = ask { sync.deleteGroup(group) }

    fun share(
        campId: String,
        groupId: String,
    ) = ask { sync.share(campId, groupId) }

    fun shareWithNew(
        campId: String,
        name: String,
    ) = ask { sync.shareWithNew(campId, name.trim()) }

    fun deleteShared(campId: String) = ask { sync.deleteShared(campId) }

    fun unshare(campId: String) = ask { sync.unshare(campId) }

    fun dismissProblem() = _request.update { it.copy(problem = null) }

    /** One thing at a time, so a second tap doesn't do it twice. */
    private fun ask(action: suspend () -> Unit) {
        if (_request.value.running) return
        _request.update { it.copy(running = true, problem = null) }
        job =
            viewModelScope.launch {
                val problem =
                    try {
                        action()
                        null
                    } catch (e: CloudException) {
                        e.problem
                    }
                _request.update { it.copy(running = false, problem = problem) }
            }
    }
}
