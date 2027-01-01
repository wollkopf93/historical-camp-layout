package de.voculupo.historicalcamplayout.sync.firebase

import de.voculupo.historicalcamplayout.sync.CampCloud
import de.voculupo.historicalcamplayout.sync.CampParts
import de.voculupo.historicalcamplayout.sync.CloudAccount
import de.voculupo.historicalcamplayout.sync.CloudCamp
import de.voculupo.historicalcamplayout.sync.CloudException
import de.voculupo.historicalcamplayout.sync.CloudGroup
import de.voculupo.historicalcamplayout.sync.CloudProblem
import de.voculupo.historicalcamplayout.sync.GroupMember
import de.voculupo.historicalcamplayout.sync.GroupRole
import de.voculupo.historicalcamplayout.sync.PartChange
import de.voculupo.historicalcamplayout.sync.whole
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseApp
import dev.gitlive.firebase.FirebaseException
import dev.gitlive.firebase.FirebaseNetworkException
import dev.gitlive.firebase.auth.FirebaseAuthRecentLoginRequiredException
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.GoogleAuthProvider
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.FieldPath
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.Query
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.code
import dev.gitlive.firebase.firestore.firestore
import dev.gitlive.firebase.firestore.firestoreSettings
import dev.gitlive.firebase.firestore.memoryCacheSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Asks the user for their Google account; each system does that in its own way. */
fun interface GoogleLogin {
    /** An ID token for Firebase, or null when the user changed their mind. */
    suspend fun idToken(): String?
}

/** firebase/firestore.rules describes the documents and decides who may do what. */
internal class FirebaseCloud(
    app: FirebaseApp,
    private val login: GoogleLogin,
    /** Host of a local emulator instead of the real server. */
    emulator: String? = null,
    override val isTest: Boolean = false,
) : CampCloud {
    private val auth = Firebase.auth(app)
    private val db = Firebase.firestore(app)

    init {
        // Nothing of the camps is kept twice: the app has its own database and knows itself what is still to be sent.
        db.settings = firestoreSettings { cacheSettings = memoryCacheSettings { } }
        if (emulator != null) {
            auth.useEmulator(emulator, 9099)
            db.useEmulator(emulator, 8080)
        }
    }

    override val account: Flow<CloudAccount?> = auth.authStateChanged.map { it?.toAccount() }.distinctUntilChanged()

    private fun FirebaseUser.toAccount() =
        CloudAccount(
            uid,
            displayName
                .orEmpty()
                .ifBlank {
                    email?.substringBefore('@')
                }.orEmpty()
                .take(MAX_NAME),
        )

    /** Null when the app started with somebody signed in. */
    private var signedIn: TimeSource.Monotonic.ValueTimeMark? = null

    private val me get() = auth.currentUser?.toAccount() ?: throw CloudException(CloudProblem.DENIED)

    override suspend fun signIn(): Boolean {
        val token = login.idToken() ?: return false
        request { auth.signInWithCredential(GoogleAuthProvider.credential(token, null)) }
        signedIn = TimeSource.Monotonic.markNow()
        return true
    }

    override suspend fun signOut() = request { auth.signOut() }

    override fun canDeleteAccount() = signedIn?.let { it.elapsedNow() < FRESH } == true

    override suspend fun deleteAccount() = request { auth.currentUser?.delete() ?: Unit }

    // --- Groups

    @Serializable
    private data class GroupDoc(
        val name: String,
        val memberIds: List<String>,
        val leads: List<String>,
        val planners: List<String>,
        val names: Map<String, String>,
    )

    @Serializable
    private data class InviteDoc(
        val group: String,
        val expires: Timestamp,
    )

    @Serializable
    private data class CampDoc(
        val rev: Long,
        /** The whole plan in one document, as the server counts every document that is read or written. */
        val parts: CampParts,
        val here: Map<String, Timestamp> = emptyMap(),
    )

    private fun group(id: String) = db.collection("groups").document(id)

    override fun groups(): Flow<List<CloudGroup>> {
        val id = me.id
        return db
            .collection("groups")
            .where { "memberIds" contains id }
            .confirmed { doc ->
                doc.read(GroupDoc.serializer()).run {
                    val members =
                        memberIds.map {
                            val role =
                                if (it in leads) {
                                    GroupRole.LEAD
                                } else if (it in planners) {
                                    GroupRole.PLANNER
                                } else {
                                    GroupRole.VIEWER
                                }
                            GroupMember(it, names[it].orEmpty(), role)
                        }
                    CloudGroup(doc.id, name, members, personal = doc.id == id)
                }
            }
    }

    override suspend fun createGroup(name: String): String =
        request {
            val group = db.collection("groups").document
            create(group, name)
            group.id
        }

    override suspend fun createOwnGroup() =
        request {
            val own = group(me.id)
            // Reading a group that does not exist is not allowed, as nobody is in it.
            val there =
                try {
                    own.get(Source.SERVER).exists
                } catch (e: FirebaseFirestoreException) {
                    if (e.code != FirestoreExceptionCode.PERMISSION_DENIED) throw e
                    false
                }
            if (!there) create(own, "")
        }

    private suspend fun create(
        group: DocumentReference,
        name: String,
    ) = me.let {
        group.set(
            GroupDoc.serializer(),
            GroupDoc(
                name.take(MAX_NAME),
                listOf(it.id),
                listOf(it.id),
                emptyList(),
                mapOf(it.id to it.name),
            ),
        )
    }

    @Serializable
    private data class KeyDoc(
        val key: String,
    )

    private fun nameKey(groupId: String) = group(groupId).collection("keys").document("names")

    override suspend fun nameKey(
        groupId: String,
        new: String,
    ): String {
        val doc = nameKey(groupId)
        return request {
            db.runTransaction {
                get(doc).takeIf { it.exists }?.read(KeyDoc.serializer())?.key ?: new.also { set(doc, KeyDoc.serializer(), KeyDoc(it)) }
            }
        }
    }

    override suspend fun setRole(
        group: CloudGroup,
        memberId: String,
        role: GroupRole,
    ) {
        if (role != GroupRole.LEAD) keepLead(group, memberId)
        request {
            group(group.id).updateFields {
                "leads" to if (role == GroupRole.LEAD) FieldValue.arrayUnion(memberId) else FieldValue.arrayRemove(memberId)
                "planners" to if (role == GroupRole.PLANNER) FieldValue.arrayUnion(memberId) else FieldValue.arrayRemove(memberId)
            }
        }
    }

    override suspend fun removeMember(
        group: CloudGroup,
        memberId: String,
    ) {
        keepLead(group, memberId)
        request {
            if (memberId != me.id) invites(group.id).forEach { it.reference.delete() }
            group(group.id).updateFields {
                listOf("memberIds", "leads", "planners").forEach { it to FieldValue.arrayRemove(memberId) }
                FieldPath("names", memberId) to FieldValue.delete
            }
        }
    }

    /** The rules refuse it as well, but without saying why. */
    private fun keepLead(
        group: CloudGroup,
        memberId: String,
    ) {
        if (group.isOnlyLead(memberId)) throw CloudException(CloudProblem.LAST_LEAD)
    }

    override suspend fun deleteGroup(groupId: String) =
        request {
            invites(groupId).forEach { it.reference.delete() }
            group(groupId)
                .collection("camps")
                .get(Source.SERVER)
                .documents
                .forEach { it.reference.delete() }
            nameKey(groupId).delete()
            group(groupId).delete()
        }

    private suspend fun invites(groupId: String) =
        db
            .collection("invites")
            .where { "group" equalTo groupId }
            .get(Source.SERVER)
            .documents

    override suspend fun invite(groupId: String): String =
        request {
            val there = invites(groupId)
            // A link the user sent before must not stop working because they send it to somebody else.
            val usable = Clock.System.now() + 1.days
            val open = there.firstOrNull { it.read(InviteDoc.serializer()).expires.seconds > usable.epochSeconds }
            val code = open?.id ?: newCode()
            if (open == null) {
                there.forEach { it.reference.delete() }
                val expires = Clock.System.now() + 7.days
                db.collection("invites").document(code).set(InviteDoc.serializer(), InviteDoc(groupId, Timestamp(expires.epochSeconds, 0)))
            }
            code.chunked(CODE_LENGTH / 2).joinToString("-")
        }

    override suspend fun endInvitations(groupId: String) = request { invites(groupId).forEach { it.reference.delete() } }

    /** From a random UUID, which nobody can guess; its bytes 6 to 9 are not all random. */
    @OptIn(ExperimentalUuidApi::class)
    private fun newCode(): String =
        (Uuid.random().toByteArray() + Uuid.random().toByteArray())
            .filterIndexed { i, _ -> i % 16 !in 6..9 }
            .take(CODE_LENGTH)
            .joinToString("") { CODE_LETTERS[it.toUByte().toInt() % CODE_LETTERS.length].toString() }

    /** Only members may read a group. */
    private suspend fun isMember(groupId: String): Boolean =
        try {
            request { group(groupId).get(Source.SERVER).exists }
        } catch (e: CloudException) {
            if (e.problem != CloudProblem.DENIED) throw e
            false
        }

    override suspend fun join(code: String): String {
        val clean = code.uppercase().filter { it in CODE_LETTERS }
        if (clean.length != CODE_LENGTH) throw CloudException(CloudProblem.BAD_INVITE)
        val invite =
            request {
                db
                    .collection("invites")
                    .document(clean)
                    .get(Source.SERVER)
                    .takeIf { it.exists }
                    ?.read(InviteDoc.serializer())
            }
        if (invite == null || invite.expires.seconds <= Clock.System.now().epochSeconds) throw CloudException(CloudProblem.BAD_INVITE)
        if (isMember(invite.group)) return invite.group
        val me = me
        request {
            group(invite.group).updateFields {
                "memberIds" to FieldValue.arrayUnion(me.id)
                FieldPath("names", me.id) to me.name
                "joinedWith" to "$clean:${me.id}"
            }
        }
        return invite.group
    }

    // --- Camps

    private fun CloudCamp.doc() = group(groupId).collection("camps").document(id)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val contents = mutableMapOf<String, SharedFlow<Result<Map<CloudCamp, CampParts>>>>()

    /** The camps of a group with their plans. Everybody shares one listener, as the server counts what each one reads. */
    private fun contents(groupId: String): Flow<Map<CloudCamp, CampParts>> =
        contents
            .getOrPut(groupId) {
                group(groupId)
                    .collection("camps")
                    .confirmed { doc ->
                        doc.read(CampDoc.serializer()).run {
                            CloudCamp(groupId, doc.id, rev, here.mapValues { it.value.seconds * 1000 }) to parts.whole()
                        }
                    }.map { Result.success(it.toMap()) }
                    .catch { emit(Result.failure(it)) }
                    .shareIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)
            }.map { it.getOrThrow() }

    override fun camps(groupId: String): Flow<List<CloudCamp>> = contents(groupId).map { it.keys.toList() }.distinctUntilChanged()

    override suspend fun addCamp(
        camp: CloudCamp,
        parts: CampParts,
    ) = request {
        // Higher than any number it had before, should it come back.
        camp.doc().set(CampDoc.serializer(), CampDoc(Clock.System.now().toEpochMilliseconds(), parts))
    }

    override suspend fun removeCamp(camp: CloudCamp) = request { camp.doc().delete() }

    override fun watch(camp: CloudCamp): Flow<CampParts> =
        contents(camp.groupId)
            .map { camps ->
                camps.entries
                    .firstOrNull { it.key.key == camp.key }
                    ?.value
                    .orEmpty()
            }.distinctUntilChanged()

    override suspend fun fetch(camp: CloudCamp): CampParts =
        request {
            camp
                .doc()
                .get(Source.SERVER)
                .takeIf { it.exists }
                ?.read(CampDoc.serializer())
                ?.parts
                ?.whole()
                .orEmpty()
        }

    /** What the listener of the group says about the camp at this moment; null without one. */
    private fun heard(camp: CloudCamp): CampParts? =
        contents[camp.groupId]
            ?.replayCache
            ?.lastOrNull()
            ?.getOrNull()
            ?.entries
            ?.firstOrNull { it.key.key == camp.key }
            ?.value

    override suspend fun push(
        camp: CloudCamp,
        changes: List<PartChange>,
    ) {
        val doc = camp.doc()
        val done =
            request {
                db.runTransaction {
                    // Asking the server again would cost two more reads for each push. If a part was removed this very
                    // moment, only the changed fields of it arrive, and [whole] leaves those out.
                    val there = heard(camp) ?: get(doc).takeIf { it.exists }?.read(CampDoc.serializer())?.parts
                    // Nobody writes into a camp that was taken away, or brings half a tent back.
                    val fits = there != null && changes.all { it !is PartChange.Change || it.id in there }
                    if (fits) {
                        updateFields(doc) {
                            "rev" to FieldValue.increment(1)
                            changes.forEach { change ->
                                when (change) {
                                    is PartChange.Add -> {
                                        FieldPath("parts", change.id) to change.part
                                    }

                                    is PartChange.Remove -> {
                                        FieldPath("parts", change.id) to FieldValue.delete
                                    }

                                    is PartChange.Change -> {
                                        change.fields.forEach { (name, value) ->
                                            FieldPath("parts", change.id, name) to
                                                value
                                        }
                                    }
                                }
                            }
                        }
                    }
                    fits
                }
            }
        if (!done) throw CloudException(CloudProblem.OUTDATED)
    }

    override suspend fun arrive(
        camp: CloudCamp,
        device: String,
        gone: Set<String>,
    ) = request {
        camp.doc().updateFields {
            gone.forEach { FieldPath("here", it) to FieldValue.delete }
            FieldPath("here", device) to FieldValue.serverTimestamp
        }
    }

    override suspend fun depart(
        camp: CloudCamp,
        device: String,
    ) = request { camp.doc().updateFields { FieldPath("here", device) to FieldValue.delete } }

    // --- Firestore

    /** What the server has confirmed: neither the cache's guess while offline nor own writes that are on their way. */
    private fun <T> Query.confirmed(read: (DocumentSnapshot) -> T): Flow<List<T>> =
        snapshots(includeMetadataChanges = true)
            .filterNot { it.metadata.isFromCache || it.metadata.hasPendingWrites }
            .map { it.documents.map(read) }
            .distinctUntilChanged()
            .catch { throw it.toCloudException() }

    /** Any member can write nonsense past the app. It counts as a failed call, or it would end the app of everybody in the group. */
    private fun <T> DocumentSnapshot.read(serializer: DeserializationStrategy<T>): T =
        runCatching { data(serializer) }.getOrElse { throw CloudException(CloudProblem.OTHER, it) }

    private suspend fun <T> request(block: suspend () -> T): T =
        try {
            block()
        } catch (e: FirebaseException) {
            throw e.toCloudException()
        }

    private fun Throwable.toCloudException(): Throwable =
        when (this) {
            is CloudException -> this
            is FirebaseFirestoreException -> CloudException(code.problem, this)
            is FirebaseNetworkException -> CloudException(CloudProblem.OFFLINE, this)
            is FirebaseAuthRecentLoginRequiredException -> CloudException(CloudProblem.SIGN_IN_AGAIN, this)
            is FirebaseException -> CloudException(CloudProblem.OTHER, this)
            else -> this
        }

    private val FirestoreExceptionCode.problem
        get() =
            when (this) {
                FirestoreExceptionCode.PERMISSION_DENIED, FirestoreExceptionCode.UNAUTHENTICATED -> CloudProblem.DENIED
                FirestoreExceptionCode.NOT_FOUND -> CloudProblem.OUTDATED
                FirestoreExceptionCode.UNAVAILABLE, FirestoreExceptionCode.DEADLINE_EXCEEDED -> CloudProblem.OFFLINE
                else -> CloudProblem.OTHER
            }

    private companion object {
        const val MAX_NAME = 80

        /** Firebase deletes an account for 5 minutes after signing in. */
        val FRESH = 4.minutes

        const val CODE_LENGTH = 12

        /** Without letters and digits that look alike. */
        const val CODE_LETTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    }
}
