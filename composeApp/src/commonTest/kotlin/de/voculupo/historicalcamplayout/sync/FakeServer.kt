package de.voculupo.historicalcamplayout.sync

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/** A server in memory with the rules of a real one; every device gets its own [FakeCloud]. */
internal class FakeServer {
    data class Camp(
        val rev: Long,
        val parts: CampParts,
        val here: Map<String, Long> = emptyMap(),
    )

    data class Data(
        val groups: List<CloudGroup> = emptyList(),
        val camps: Map<CloudCamp, Camp> = emptyMap(),
        val invites: Map<String, String> = emptyMap(),
    )

    val data = MutableStateFlow(Data())
    var ids = 0
    val keys = mutableMapOf<String, String>()
    var now = { 0L }

    /** The sizes of all pushes. */
    val pushes = mutableListOf<Int>()
    var fetches = 0
    var removals = 0

    fun camp(camp: CloudCamp) = data.value.camps[camp.key]
}

internal class FakeCloud(
    private val server: FakeServer,
    private val user: CloudAccount,
    signedIn: Boolean = true,
) : CampCloud {
    override val account = MutableStateFlow(user.takeIf { signedIn })

    /** What a device without a connection still sees is nothing new; calls wait. */
    val online = MutableStateFlow(true)

    private suspend fun connected() = online.first { it }

    /** How long fetching a camp takes. */
    var delayMs = 0L

    /** Fetches and pushes fail at once, as Firebase's do without a connection. */
    var failing = false

    /** Runs once the server has a push and before the device hears that it has. */
    var afterPush: suspend () -> Unit = {}

    private fun failIfOffline() {
        if (failing) throw CloudException(CloudProblem.OFFLINE)
    }

    private fun <T : Any> live(read: (FakeServer.Data) -> T?): Flow<T> =
        combine(server.data, online) { data, online -> if (online) read(data) else null }.filterNotNull().distinctUntilChanged()

    private fun role(groupId: String) =
        server.data.value.groups
            .firstOrNull { it.id == groupId }
            ?.roleOf(user.id) ?: throw CloudException(CloudProblem.DENIED)

    private suspend fun require(
        groupId: String,
        allowed: (GroupRole) -> Boolean,
    ) {
        connected()
        if (!allowed(role(groupId))) throw CloudException(CloudProblem.DENIED)
    }

    override suspend fun signIn(): Boolean {
        account.value = user
        return true
    }

    override suspend fun signOut() {
        account.value = null
    }

    var freshSignIn = true

    override fun canDeleteAccount() = freshSignIn

    override suspend fun deleteAccount() = signOut()

    override fun groups() = live { data -> data.groups.filter { it.roleOf(user.id) != null } }

    override suspend fun createGroup(name: String): String {
        connected()
        val group = CloudGroup("g${server.ids++}", name, listOf(GroupMember(user.id, user.name, GroupRole.LEAD)))
        server.data.update { it.copy(groups = it.groups + group) }
        return group.id
    }

    override suspend fun createOwnGroup() {
        connected()
        val group = CloudGroup(user.id, "", listOf(GroupMember(user.id, user.name, GroupRole.LEAD)), personal = true)
        server.data.update { data -> if (data.groups.any { it.id == user.id }) data else data.copy(groups = data.groups + group) }
    }

    private fun changeMembers(
        groupId: String,
        change: (List<GroupMember>) -> List<GroupMember>,
    ) = server.data.update { data ->
        data.copy(groups = data.groups.map { if (it.id == groupId) it.copy(members = change(it.members)) else it })
    }

    private fun keepLead(
        group: CloudGroup,
        memberId: String,
    ) {
        if (group.isOnlyLead(memberId)) throw CloudException(CloudProblem.LAST_LEAD)
    }

    override suspend fun nameKey(
        groupId: String,
        new: String,
    ): String {
        require(groupId) { true }
        return server.keys.getOrPut(groupId) { new }
    }

    override suspend fun setRole(
        group: CloudGroup,
        memberId: String,
        role: GroupRole,
    ) {
        require(group.id) { it == GroupRole.LEAD }
        if (role != GroupRole.LEAD) keepLead(group, memberId)
        changeMembers(group.id) { members -> members.map { if (it.id == memberId) it.copy(role = role) else it } }
    }

    override suspend fun removeMember(
        group: CloudGroup,
        memberId: String,
    ) {
        require(group.id) { it == GroupRole.LEAD || memberId == user.id }
        keepLead(group, memberId)
        if (memberId != user.id) server.data.update { data -> data.copy(invites = data.invites.filterValues { it != group.id }) }
        changeMembers(group.id) { members -> members.filterNot { it.id == memberId } }
    }

    override suspend fun deleteGroup(groupId: String) {
        require(groupId) { it == GroupRole.LEAD }
        server.data.update { data ->
            data.copy(groups = data.groups.filterNot { it.id == groupId }, camps = data.camps.filterKeys { it.groupId != groupId })
        }
    }

    override suspend fun invite(groupId: String): String {
        require(groupId) { it == GroupRole.LEAD }
        val code = "code${server.ids++}"
        server.data.update { data -> data.copy(invites = data.invites.filterValues { it != groupId } + (code to groupId)) }
        return code
    }

    override suspend fun endInvitations(groupId: String) {
        require(groupId) { it == GroupRole.LEAD }
        server.data.update { data -> data.copy(invites = data.invites.filterValues { it != groupId }) }
    }

    override suspend fun join(code: String): String {
        connected()
        val groupId = server.data.value.invites[code] ?: throw CloudException(CloudProblem.BAD_INVITE)
        changeMembers(groupId) {
            if (it.any { member -> member.id == user.id }) {
                it
            } else {
                it +
                    GroupMember(user.id, user.name, GroupRole.VIEWER)
            }
        }
        return groupId
    }

    override fun camps(groupId: String) =
        live { data ->
            data.camps.filterKeys { it.groupId == groupId }.map { (camp, content) ->
                camp.copy(rev = content.rev, here = content.here)
            }
        }

    override suspend fun addCamp(
        camp: CloudCamp,
        parts: CampParts,
    ) {
        require(camp.groupId) { it.canPlan }
        server.data.update { it.copy(camps = it.camps + (camp.key to FakeServer.Camp(1, parts))) }
    }

    override suspend fun removeCamp(camp: CloudCamp) {
        server.removals++
        require(camp.groupId) { it == GroupRole.LEAD }
        server.data.update { it.copy(camps = it.camps - camp.key) }
    }

    override fun watch(camp: CloudCamp): Flow<CampParts> = live { data -> data.camps[camp.key]?.parts.orEmpty() }

    override suspend fun fetch(camp: CloudCamp): CampParts {
        connected()
        failIfOffline()
        delay(delayMs)
        role(camp.groupId)
        server.fetches++
        return server.camp(camp)?.parts.orEmpty()
    }

    override suspend fun push(
        camp: CloudCamp,
        changes: List<PartChange>,
    ) {
        require(camp.groupId) { it.canPlan }
        failIfOffline()
        val there = server.camp(camp) ?: throw CloudException(CloudProblem.OUTDATED)
        if (changes.any { it is PartChange.Change && it.id !in there.parts }) throw CloudException(CloudProblem.OUTDATED)
        server.pushes += changes.size
        server.data.update {
            it.copy(camps = it.camps + (camp.key to there.copy(rev = there.rev + 1, parts = there.parts.with(changes))))
        }
        afterPush()
    }

    override suspend fun arrive(
        camp: CloudCamp,
        device: String,
        gone: Set<String>,
    ) = changeHere(camp) { it - gone + (device to server.now()) }

    override suspend fun depart(
        camp: CloudCamp,
        device: String,
    ) = changeHere(camp) { it - device }

    private suspend fun changeHere(
        camp: CloudCamp,
        change: (Map<String, Long>) -> Map<String, Long>,
    ) {
        require(camp.groupId) { true }
        val there = server.camp(camp) ?: throw CloudException(CloudProblem.OUTDATED)
        server.data.update { it.copy(camps = it.camps + (camp.key to there.copy(here = change(there.here)))) }
    }
}
