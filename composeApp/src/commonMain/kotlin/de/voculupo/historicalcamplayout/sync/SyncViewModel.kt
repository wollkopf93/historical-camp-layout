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
    /** What worked and needs a word, or a next step. */
    val news: SyncNews? = null,
    /** The group the user just joined, until the app has taken them there. */
    val entering: String? = null,
)

/** Something the user asked for is done; each has a dialog of its own. */
sealed interface SyncNews {
    /** From the dialog for devices and groups, while the camps stay on this device. */
    data object SignedIn : SyncNews

    data class Shared(
        val campId: String,
        val groupId: String,
    ) : SyncNews

    data class Joined(
        val groupId: String,
    ) : SyncNews
}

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

    fun signIn() = ask { if (cloud.signIn() && !state.value.syncOwn) tell(SyncNews.SignedIn) }

    /** On the way to something else, which goes on by itself. */
    fun signInFirst() = ask { cloud.signIn() }

    private fun tell(news: SyncNews) = _request.update { it.copy(news = news) }

    fun dismissNews() = _request.update { it.copy(news = null) }

    fun syncNow() = ask { sync.syncNow() }

    /** What a new member of a group may do; null leaves them watching. */
    fun greet(
        group: CloudGroup,
        memberId: String,
        role: GroupRole? = null,
    ) {
        if (role == null) return sync.greet(group.id, memberId)
        ask {
            cloud.setRole(group, memberId, role)
            sync.greet(group.id, memberId)
        }
    }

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

    fun join(link: String) = ask { enter(inviteCode(link)) }

    /** The camps of the group shall be there when the user is told about it. */
    private suspend fun enter(code: String) {
        val groupId = cloud.join(code)
        sync.awaitCamps(groupId)
        _request.update { it.copy(news = SyncNews.Joined(groupId), entering = groupId) }
    }

    fun entered() = _request.update { it.copy(entering = null) }

    /** What came with a link the user opened. Nobody joins before they agreed. */
    val opened: StateFlow<String?> = OpenedInvitation.code

    fun dismissOpened() = OpenedInvitation.done()

    fun joinOpened() {
        val code = opened.value ?: return
        ask {
            if (state.value.account == null && !cloud.signIn()) return@ask
            try {
                enter(code)
                OpenedInvitation.done()
            } catch (e: CloudException) {
                // Any other problem may be gone with the next tap.
                if (e.problem == CloudProblem.BAD_INVITE) OpenedInvitation.done()
                throw e
            }
        }
    }

    fun invite(groupId: String) =
        ask {
            val code = cloud.invite(groupId)
            _request.update { it.copy(invitation = groupId to inviteLink(code, cloud.isTest), news = null) }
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
    ) = ask {
        sync.share(campId, groupId)
        tell(SyncNews.Shared(campId, groupId))
    }

    fun shareWithNew(
        campId: String,
        name: String,
    ) = ask { tell(SyncNews.Shared(campId, sync.shareWithNew(campId, name.trim()))) }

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
