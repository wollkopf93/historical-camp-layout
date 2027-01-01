package de.voculupo.historicalcamplayout.sync.firebase

import de.voculupo.historicalcamplayout.sync.CAMP_PART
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
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseApp
import dev.gitlive.firebase.FirebaseException
import dev.gitlive.firebase.FirebaseNetworkException
import dev.gitlive.firebase.auth.FirebaseAuthRecentLoginRequiredException
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.GoogleAuthProvider
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.FieldPath
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.Query
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.WriteBatch
import dev.gitlive.firebase.firestore.code
import dev.gitlive.firebase.firestore.firestore
import dev.gitlive.firebase.firestore.firestoreSettings
import dev.gitlive.firebase.firestore.memoryCacheSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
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

    private val me get() = auth.currentUser?.toAccount() ?: throw CloudException(CloudProblem.DENIED)

    override suspend fun signIn(): Boolean {
        val token = login.idToken() ?: return false
        request { auth.signInWithCredential(GoogleAuthProvider.credential(token, null)) }
        return true
    }

    override suspend fun signOut() = request { auth.signOut() }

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
    )

    private fun group(id: String) = db.collection("groups").document(id)

    override fun groups(): Flow<List<CloudGroup>> {
        val id = me.id
        return db
            .collection("groups")
            .where { "memberIds" contains id }
            .confirmed { doc ->
                doc.data(GroupDoc.serializer()).run {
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

    override suspend fun createGroup(name: String) = request { create(db.collection("groups").document, name) }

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
            invites(groupId).forEach { it.delete() }
            group(groupId)
                .collection("camps")
                .get(Source.SERVER)
                .documents
                .forEach { remove(CloudCamp(groupId, it.id)) }
            group(groupId).delete()
        }

    private suspend fun invites(groupId: String) =
        db
            .collection("invites")
            .where { "group" equalTo groupId }
            .get(Source.SERVER)
            .documents
            .map { it.reference }

    override suspend fun invite(groupId: String): String =
        request {
            invites(groupId).forEach { it.delete() }
            val code = newCode()
            val expires = Clock.System.now() + 7.days
            db.collection("invites").document(code).set(InviteDoc.serializer(), InviteDoc(groupId, Timestamp(expires.epochSeconds, 0)))
            code.chunked(CODE_LENGTH / 2).joinToString("-")
        }

    /** From a random UUID, which nobody can guess; its bytes 6 to 9 are not all random. */
    @OptIn(ExperimentalUuidApi::class)
    private fun newCode(): String =
        (Uuid.random().toByteArray() + Uuid.random().toByteArray())
            .filterIndexed { i, _ -> i % 16 !in 6..9 }
            .take(CODE_LENGTH)
            .joinToString("") { CODE_LETTERS[it.toUByte().toInt() % CODE_LETTERS.length].toString() }

    override suspend fun join(code: String) {
        val clean = code.uppercase().filter { it in CODE_LETTERS }
        if (clean.length != CODE_LENGTH) throw CloudException(CloudProblem.BAD_INVITE)
        val invite =
            request {
                db
                    .collection("invites")
                    .document(clean)
                    .get(Source.SERVER)
                    .takeIf { it.exists }
                    ?.data(InviteDoc.serializer())
            }
        if (invite == null || invite.expires.seconds <= Clock.System.now().epochSeconds) throw CloudException(CloudProblem.BAD_INVITE)
        val me = me
        request {
            group(invite.group).updateFields {
                "memberIds" to FieldValue.arrayUnion(me.id)
                FieldPath("names", me.id) to me.name
                "joinedWith" to clean
            }
        }
    }

    // --- Camps

    private fun CloudCamp.doc() = group(groupId).collection("camps").document(id)

    private fun CloudCamp.parts() = doc().collection("parts")

    private fun CloudCamp.part(partId: String) = parts().document(partId.replace("%", "%25").replace("/", "%2F"))

    override fun camps(groupId: String): Flow<List<CloudCamp>> =
        group(groupId).collection("camps").confirmed { CloudCamp(groupId, it.id, it.data(CampDoc.serializer()).rev) }

    override suspend fun addCamp(
        camp: CloudCamp,
        parts: CampParts,
    ) = request {
        // The part that makes it a camp goes first, together with the camp itself.
        parts.entries.sortedByDescending { it.key == CAMP_PART }.chunked(MAX_WRITES).forEachIndexed { i, chunk ->
            db
                .batch()
                .apply {
                    // Higher than any number it had before, should it come back.
                    if (i == 0) set(camp.doc(), CampDoc.serializer(), CampDoc(Clock.System.now().toEpochMilliseconds()))
                    chunk.forEach { (id, part) -> set(camp.part(id), part) }
                }.commit()
        }
    }

    override suspend fun removeCamp(camp: CloudCamp) = request { remove(camp) }

    private suspend fun remove(camp: CloudCamp) {
        val parts =
            camp
                .parts()
                .get(Source.SERVER)
                .documents
                .map { it.reference }
                .sortedByDescending { it.id == CAMP_PART }
        // Without its first part the others know that the camp went, and not its tents one by one.
        parts.chunked(MAX_WRITES).ifEmpty { listOf(emptyList()) }.forEachIndexed { i, chunk ->
            val batch = db.batch()
            if (i == 0) batch.delete(camp.doc())
            chunk.forEach(batch::delete)
            batch.commit()
        }
    }

    override fun watch(camp: CloudCamp): Flow<CampParts> =
        camp
            .parts()
            .confirmed {
                it.partId to it.data<Map<String, String>>()
            }.map { it.toMap() }

    override suspend fun fetch(camp: CloudCamp): CampParts =
        request {
            camp
                .parts()
                .get(Source.SERVER)
                .documents
                .associate { it.partId to it.data<Map<String, String>>() }
        }

    private val dev.gitlive.firebase.firestore.DocumentSnapshot.partId get() = id.replace("%2F", "/").replace("%25", "%")

    override suspend fun push(
        camp: CloudCamp,
        changes: List<PartChange>,
    ) = request {
        changes.chunked(MAX_WRITES).forEach { chunk ->
            val batch = db.batch()
            // Fails when the camp is gone, so nobody writes into a camp that was taken away.
            batch.updateFields(camp.doc()) { "rev" to FieldValue.increment(1) }
            chunk.forEach { batch.write(camp, it) }
            batch.commit()
        }
    }

    private fun WriteBatch.write(
        camp: CloudCamp,
        change: PartChange,
    ) {
        val doc = camp.part(change.id)
        when (change) {
            is PartChange.Add -> set(doc, change.part)
            is PartChange.Change -> updateFields(doc) { change.fields.forEach { (name, value) -> name to value } }
            is PartChange.Remove -> delete(doc)
        }
    }

    // --- Firestore

    /** What the server has confirmed: neither the cache's guess while offline nor own writes that are on their way. */
    private fun <T> Query.confirmed(read: (dev.gitlive.firebase.firestore.DocumentSnapshot) -> T): Flow<List<T>> =
        snapshots(includeMetadataChanges = true)
            .filterNot { it.metadata.isFromCache || it.metadata.hasPendingWrites }
            .map { it.documents.map(read) }
            .distinctUntilChanged()
            .catch { throw it.toCloudException() }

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

        /** Firestore takes 500 writes at once; one of them is the camp itself. */
        const val MAX_WRITES = 400
        const val CODE_LENGTH = 12

        /** Without letters and digits that look alike. */
        const val CODE_LETTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    }
}
