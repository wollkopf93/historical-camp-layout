package de.voculupo.historicalcamplayout.sync

import kotlinx.coroutines.flow.Flow

/** What somebody may do in a group. */
enum class GroupRole {
    /** Plans, invites and decides who may do what. */
    LEAD,
    PLANNER,

    /** Sees the camps and changes nothing. */
    VIEWER,
    ;

    val canPlan: Boolean get() = this != VIEWER
}

data class CloudAccount(
    val id: String,
    val name: String,
)

data class GroupMember(
    val id: String,
    val name: String,
    val role: GroupRole,
)

data class CloudGroup(
    val id: String,
    val name: String,
    val members: List<GroupMember>,
    /** For the user's own devices; nobody else can join. */
    val personal: Boolean = false,
) {
    fun roleOf(accountId: String): GroupRole? = members.firstOrNull { it.id == accountId }?.role

    /** Nobody else could take care of the group. */
    fun isOnlyLead(accountId: String): Boolean = members.filter { it.role == GroupRole.LEAD }.map { it.id } == listOf(accountId)
}

/** A camp on the server; [rev] goes up with every [CampCloud.push]. */
data class CloudCamp(
    val groupId: String,
    val id: String,
    val rev: Long = 0,
    /** The devices that have it open, each with the time in milliseconds when it said so last. */
    val here: Map<String, Long> = emptyMap(),
) {
    /** Only what tells it from other camps. */
    val key: CloudCamp get() = CloudCamp(groupId, id)
}

enum class CloudProblem {
    OFFLINE,
    DENIED,

    /** Something that should have been changed is gone. */
    OUTDATED,
    BAD_INVITE,
    LAST_LEAD,

    /** Deleting an account needs a fresh sign-in. */
    SIGN_IN_AGAIN,
    OTHER,
}

class CloudException(
    val problem: CloudProblem,
    cause: Throwable? = null,
) : Exception(problem.name, cause)

/**
 * The server behind syncing. Everything the app needs of it is in here and nothing says which one it is, so it can be
 * replaced: only the package of an implementation may use the provider's libraries.
 *
 * Lists come from the server only, never from a cache: something missing in them is really gone. Calls that fail
 * throw a [CloudException]. Without a connection a call may also wait until there is one.
 */
internal interface CampCloud {
    /** Not the server of the released app. */
    val isTest: Boolean get() = false

    /** Null while nobody is signed in. Stays signed in over a restart, also without a connection. */
    val account: Flow<CloudAccount?>

    /** Lets the user sign in. Returns false when they changed their mind. */
    suspend fun signIn(): Boolean

    suspend fun signOut()

    /** Deletes the account of the one signed in, who must have left all groups before. */
    suspend fun deleteAccount()

    /** Whether the sign-in is fresh enough for [deleteAccount], so nothing else is deleted before that fails. */
    fun canDeleteAccount(): Boolean

    // --- Groups

    /** The groups the user is in. */
    fun groups(): Flow<List<CloudGroup>>

    /** The user is its lead. Returns the id of the group. */
    suspend fun createGroup(name: String): String

    /** The [CloudGroup.personal] one. Does nothing when there is one. */
    suspend fun createOwnGroup()

    /**
     * What the names of the people in the group's camps are sealed with. Kept apart from the camps, and only members get
     * it. The first one who asks gives the group its [new] key.
     */
    suspend fun nameKey(
        groupId: String,
        new: String,
    ): String

    suspend fun setRole(
        group: CloudGroup,
        memberId: String,
        role: GroupRole,
    )

    /**
     * Takes somebody out, or the user themselves. A group keeps at least one lead. Open invitations end when a lead
     * takes somebody out, who could come back with them otherwise.
     */
    suspend fun removeMember(
        group: CloudGroup,
        memberId: String,
    )

    /** With all its camps; for leads. */
    suspend fun deleteGroup(groupId: String)

    /** A code to join with, valid for a few days; the same one again while it is. */
    suspend fun invite(groupId: String): String

    /** Nobody can join with a code from before any more. */
    suspend fun endInvitations(groupId: String)

    /** Joins as a [GroupRole.VIEWER], and returns the id of the group. Whoever is in it already keeps their role. */
    suspend fun join(code: String): String

    // --- Camps

    fun camps(groupId: String): Flow<List<CloudCamp>>

    /** The caller picks the id, so it can tell its own camp from a new one. A camp already there is replaced. */
    suspend fun addCamp(
        camp: CloudCamp,
        parts: CampParts,
    )

    /** For everybody in the group; the others keep their copy. */
    suspend fun removeCamp(camp: CloudCamp)

    /** The camp now and after every change, once the server has confirmed it. Empty when it is gone. */
    fun watch(camp: CloudCamp): Flow<CampParts>

    suspend fun fetch(camp: CloudCamp): CampParts

    /**
     * Sends own [changes]. When something that should change is gone, none of them count and the call fails as
     * [CloudProblem.OUTDATED].
     */
    suspend fun push(
        camp: CloudCamp,
        changes: List<PartChange>,
    )

    /**
     * Says in [CloudCamp.here] that [device] has the camp open, and forgets the devices in [gone]. Everybody in the
     * group may do this.
     */
    suspend fun arrive(
        camp: CloudCamp,
        device: String,
        gone: Set<String>,
    )

    suspend fun depart(
        camp: CloudCamp,
        device: String,
    )
}
