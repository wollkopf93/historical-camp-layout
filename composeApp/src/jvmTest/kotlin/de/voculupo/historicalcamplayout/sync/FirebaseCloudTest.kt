package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.AppSettings
import de.voculupo.historicalcamplayout.ClothColor
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.InMemoryStorage
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.defaultPresets
import de.voculupo.historicalcamplayout.features.planner.state.CampSession
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.sync.firebase.EMULATOR_OPTIONS
import de.voculupo.historicalcamplayout.sync.firebase.FirebaseCloud
import de.voculupo.historicalcamplayout.sync.firebase.emulatorToken
import de.voculupo.historicalcamplayout.sync.firebase.firebaseApp
import de.voculupo.historicalcamplayout.sync.firebase.prepareFirebase
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.FieldPath
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * The real libraries and access rules against a local server. Runs only inside
 * `firebase emulators:exec --project demo-lager "./gradlew …"`, called in the folder firebase.
 */
class FirebaseCloudTest {
    @Before
    fun onlyWithAnEmulator() = assumeTrue(System.getenv("FIRESTORE_EMULATOR_HOST") != null)

    internal companion object {
        val ready by lazy { prepareFirebase(Files.createTempDirectory("firebase").toFile()) }
    }

    /** The groups and camps of one test belong to users nobody else has. */
    private val run = Random.nextInt(1_000_000)

    private inner class User(
        name: String,
    ) {
        private val app = ready.let { firebaseApp(EMULATOR_OPTIONS, "$name$run") }
        val cloud = FirebaseCloud(app, { emulatorToken("$name$run") }, "127.0.0.1")
        val db get() = Firebase.firestore(app)

        suspend fun id() = cloud.account.first { it != null }!!.id

        suspend fun group() = cloud.groups().await { it.any { group -> !group.personal } }.first { !it.personal }
    }

    private suspend fun <T> Flow<T>.await(condition: (T) -> Boolean) = withTimeout(10.seconds) { first(condition) }

    private suspend fun user(name: String) = User(name).also { assertTrue(it.cloud.signIn()) }

    private suspend fun denied(block: suspend () -> Unit) =
        assertEquals(
            CloudProblem.DENIED,
            assertFailsWith<CloudException> {
                block()
            }.problem,
        )

    private val parts: CampParts =
        mapOf(
            CAMP_PART to mapOf("name" to "\"Markt\""),
            "tent:t1" to mapOf("color" to "\"RED\"", "label" to "\"\"", "order" to "0"),
        )

    /** Anna leads, Ben plans and Carl looks at [camp]. */
    private fun group(block: suspend (anna: User, ben: User, carl: User, camp: CloudCamp) -> Unit) =
        runBlocking {
            val (anna, ben, carl) = listOf("anna", "ben", "carl").map { user(it) }
            anna.cloud.createGroup("Sippe")
            val id = anna.group().id
            val code = anna.cloud.invite(id)
            ben.cloud.join(code)
            carl.cloud.join(code.lowercase())
            // Their own link again changes nothing.
            anna.cloud.join(code)
            anna.cloud.setRole(anna.group(), ben.id(), GroupRole.PLANNER)
            val camp = CloudCamp(id, "camp$run")
            anna.cloud.addCamp(camp, parts)
            block(anna, ben, carl, camp)
        }

    @Test
    fun whatCannotBeReadIsAFailedCall() =
        group { anna, _, carl, camp ->
            carl.db.collection("groups").document(camp.groupId).collection("camps").document(camp.id).updateFields {
                FieldPath("here", "x") to "no time"
            }
            assertEquals(CloudProblem.OTHER, assertFailsWith<CloudException> { anna.cloud.fetch(camp) }.problem)
            assertEquals(CloudProblem.OTHER, assertFailsWith<CloudException> { anna.cloud.camps(camp.groupId).first() }.problem)
        }

    @Test
    fun changesReachTheOthers() =
        group { anna, ben, carl, camp ->
            assertEquals(listOf(GroupRole.LEAD, GroupRole.PLANNER, GroupRole.VIEWER), carl.group().members.map { it.role })
            assertEquals(parts, carl.cloud.fetch(camp))
            val rev =
                ben.cloud
                    .camps(camp.groupId)
                    .await { it.isNotEmpty() }
                    .single()
                    .rev
            val changes =
                listOf(
                    PartChange.Change("tent:t1", mapOf("color" to "\"BLUE\"")),
                    PartChange.Add("zone:a/b%", mapOf("label" to "\"Feuer\"", "order" to "0")),
                )
            ben.cloud.push(camp, changes)
            carl.cloud.watch(camp).await { it == parts.with(changes) }
            assertEquals(
                rev + 1,
                anna.cloud
                    .camps(camp.groupId)
                    .await { it.single().rev != rev }
                    .single()
                    .rev,
            )
            ben.cloud.push(camp, listOf(PartChange.Remove("tent:t1")))
            anna.cloud.watch(camp).await { "tent:t1" !in it }
            val late =
                listOf(
                    PartChange.Change("tent:t1", mapOf("color" to "\"RED\"")),
                    PartChange.Change(
                        CAMP_PART,
                        mapOf("name" to "\"X\""),
                    ),
                )
            assertEquals(CloudProblem.OUTDATED, assertFailsWith<CloudException> { anna.cloud.push(camp, late) }.problem)
            assertEquals("\"Markt\"", carl.cloud.fetch(camp).getValue(CAMP_PART)["name"])
        }

    @Test
    fun rolesLimitWhatSomebodyCanDo() =
        group { anna, ben, carl, camp ->
            val change = listOf(PartChange.Change("tent:t1", mapOf("color" to "\"BLUE\"")))
            denied { carl.cloud.push(camp, change) }
            denied { carl.cloud.addCamp(camp.copy(id = "other"), parts) }
            denied { carl.cloud.addCamp(camp, parts) }
            denied { ben.cloud.removeCamp(camp) }
            denied { ben.cloud.invite(camp.groupId) }
            denied { ben.cloud.setRole(ben.group(), ben.id(), GroupRole.LEAD) }
            denied { carl.cloud.removeMember(carl.group(), ben.id()) }
            denied { ben.cloud.deleteGroup(camp.groupId) }
            assertEquals(
                CloudProblem.LAST_LEAD,
                assertFailsWith<CloudException> { anna.cloud.removeMember(anna.group(), anna.id()) }.problem,
            )

            val stranger = user("dora")
            denied { stranger.cloud.fetch(camp) }
            denied { stranger.cloud.push(camp, change) }
            denied { stranger.cloud.arrive(camp, "x", emptySet()) }
            denied { stranger.cloud.camps(camp.groupId).await { true } }
            assertEquals(emptyList(), stranger.cloud.groups().await { true })
            assertEquals(parts, ben.cloud.fetch(camp))
        }

    @Test
    fun everybodyCanSayThatTheyAreHere() =
        group { anna, _, carl, camp ->
            val list = anna.cloud.camps(camp.groupId)
            carl.cloud.arrive(camp, "phone", emptySet())
            val here = list.await { it.single().here.isNotEmpty() }.single().here
            assertTrue(System.currentTimeMillis() - here.getValue("phone") in -60_000..60_000)
            anna.cloud.arrive(camp, "pc", setOf("phone"))
            list.await { it.single().here.keys == setOf("pc") }
            anna.cloud.depart(camp, "pc")
            list.await { it.single().here.isEmpty() }
            assertEquals(parts, carl.cloud.fetch(camp))
        }

    /** What the app never sends, but somebody else could. */
    @Test
    fun theRulesDontTrustTheApp() =
        group { anna, ben, _, camp ->
            val stranger = user("eve")
            val eve = stranger.id()
            val doc = stranger.db.collection("groups").document(camp.groupId)
            assertFailsWith<Exception> { doc.get() }
            assertFailsWith<Exception> {
                doc.updateFields {
                    "memberIds" to
                        dev.gitlive.firebase.firestore.FieldValue
                            .arrayUnion(eve)
                }
            }
            assertFailsWith<Exception> { stranger.db.collection("invites").get() }
            val own = mapOf("memberIds" to listOf(eve), "leads" to listOf(eve), "planners" to emptyList())
            val whole = { ids: Map<String, List<String>> ->
                GroupContent(
                    "X",
                    ids.getValue("memberIds"),
                    ids.getValue("leads"),
                    ids.getValue("planners"),
                    mapOf(eve to "Eve"),
                )
            }
            // The id of Ben's own devices.
            assertFailsWith<Exception> {
                stranger.db
                    .collection("groups")
                    .document(ben.id())
                    .set(GroupContent.serializer(), whole(own))
            }
            stranger.db
                .collection("groups")
                .document
                .set(GroupContent.serializer(), whole(own))
            val code = anna.cloud.invite(camp.groupId).filter { it != '-' }
            // An invitation makes a viewer, not a lead.
            assertFailsWith<Exception> {
                doc.updateFields {
                    "memberIds" to
                        dev.gitlive.firebase.firestore.FieldValue
                            .arrayUnion(eve)
                    "leads" to
                        dev.gitlive.firebase.firestore.FieldValue
                            .arrayUnion(eve)
                    dev.gitlive.firebase.firestore
                        .FieldPath("names", eve) to "Eve"
                    "joinedWith" to "$code:$eve"
                }
            }
            stranger.cloud.join(code)
            assertEquals(GroupRole.VIEWER, stranger.group().let { anna.group() }.roleOf(eve))
        }

    @kotlinx.serialization.Serializable
    private data class GroupContent(
        val name: String,
        val memberIds: List<String>,
        val leads: List<String>,
        val planners: List<String>,
        val names: Map<String, String>,
    )

    @Test
    fun anInvitationWorksUntilItIsWithdrawn() =
        group { anna, _, _, camp ->
            val old = anna.cloud.invite(camp.groupId)
            assertEquals(old, anna.cloud.invite(camp.groupId))
            anna.cloud.endInvitations(camp.groupId)
            val new = anna.cloud.invite(camp.groupId)
            val dora = user("dora")
            listOf(old, "ABCD", "ABCDEFGHJKMN").forEach {
                assertEquals(CloudProblem.BAD_INVITE, assertFailsWith<CloudException> { dora.cloud.join(it) }.problem)
            }
            dora.cloud.join(new)
            assertEquals(
                4,
                anna.cloud
                    .groups()
                    .await { it.single().members.size == 4 }
                    .single()
                    .members.size,
            )
        }

    @Test
    fun whoeverLeavesSeesNothingMore() =
        group { anna, ben, carl, camp ->
            ben.cloud.removeMember(ben.group(), ben.id())
            denied { ben.cloud.fetch(camp) }
            denied { carl.cloud.nameKey(camp.groupId, "x") }
            assertEquals("k", anna.cloud.nameKey(camp.groupId, "k"))
            assertEquals("k", carl.cloud.nameKey(camp.groupId, "x"))
            denied { ben.cloud.nameKey(camp.groupId, "x") }
            assertFailsWith<Exception> {
                anna.db.document("groups/${camp.groupId}/keys/names").updateFields { "key" to "x" }
            }
            val open = anna.cloud.invite(camp.groupId)
            anna.cloud.removeMember(anna.group(), carl.id())
            assertEquals(CloudProblem.BAD_INVITE, assertFailsWith<CloudException> { carl.cloud.join(open) }.problem)
            denied { carl.cloud.nameKey(camp.groupId, "x") }
            carl.cloud.groups().await { it.isEmpty() }
            denied { carl.cloud.watch(camp).await { true } }
            anna.cloud.removeCamp(camp)
            anna.cloud.camps(camp.groupId).await { it.isEmpty() }
            assertEquals(emptyMap(), anna.cloud.fetch(camp))
            anna.cloud.addCamp(camp, parts)
            anna.cloud.deleteGroup(camp.groupId)
            anna.cloud.groups().await { it.isEmpty() }
        }

    /** The group keeps what the last one joined with; that must not let anybody else in. */
    @Test
    fun theInvitationOfSomebodyElseLetsNobodyIn() =
        group { anna, _, carl, camp ->
            val id = carl.id()
            anna.cloud.removeMember(anna.group(), id)
            val code = anna.cloud.invite(camp.groupId).filter { it != '-' }
            val dora = user("dora")
            dora.cloud.join(code)
            val doc = carl.db.collection("groups").document(camp.groupId)
            val proofs = listOf(null, "ABCDEFGHJKMN:$id", "$code:${dora.id()}", code)
            proofs.forEach { proof ->
                assertFailsWith<Exception>("$proof") {
                    doc.updateFields {
                        "memberIds" to
                            dev.gitlive.firebase.firestore.FieldValue
                                .arrayUnion(id)
                        dev.gitlive.firebase.firestore
                            .FieldPath("names", id) to "Carl"
                        if (proof != null) "joinedWith" to proof
                    }
                }
            }
            denied { carl.cloud.fetch(camp) }
            // Whoever has the code themselves gets in, also after somebody else used it.
            carl.cloud.join(code)
            assertEquals(parts, carl.cloud.fetch(camp))
        }

    @Test
    fun ownDevicesAreAGroupForOneself() =
        runBlocking<Unit> {
            val anna = user("anna")
            anna.cloud.createOwnGroup()
            anna.cloud.createOwnGroup()
            val own =
                anna.cloud
                    .groups()
                    .await { it.isNotEmpty() }
                    .single()
            assertTrue(own.personal)
            // More than any real camp has.
            val many = parts + (1..900).associate { "tent:m$it" to mapOf("color" to "1", "order" to "$it") }
            val camp = CloudCamp(own.id, "big")
            anna.cloud.addCamp(camp, many)
            assertEquals(many, anna.cloud.fetch(camp))
            anna.cloud.deleteGroup(own.id)
            anna.cloud.deleteAccount()
            assertEquals(null, anna.cloud.account.await { it == null })
        }

    /** The whole way: two plans, the sync of each, and the server between them. */
    @Test
    fun twoPlansFollowEachOther() =
        group { anna, ben, _, camp ->
            coroutineScope {
                val devices =
                    listOf(anna, ben).map { user ->
                        val storage = InMemoryStorage()
                        val session = CampSession(storage)
                        launch { CampSync(session, storage, user.cloud).run() }
                        session
                    }
                devices.forEach { session ->
                    session.state.await { it.camps.isNotEmpty() }
                    session.camps.open(
                        session.state.value.camps
                            .single()
                            .id,
                    )
                }
                val (a, b) = devices
                a.mutateProject {
                    copy(
                        name = "Burgfest",
                        assets = listOf(PlacedAsset("new", defaultPresets().first().id, position = Vec2(3f, 4f))),
                    )
                }
                b.state.await { it.project.name == "Burgfest" && it.project.assets.size == 1 }
                // Both at once, in the same tent.
                a.mutateProject { copy(assets = assets.map { it.copy(position = Vec2(6f, 7f)) }) }
                b.mutateProject { copy(assets = assets.map { it.copy(color = ClothColor.BLUE) }) }
                listOf(a, b).forEach { session ->
                    session.state.await { state ->
                        state.project.assets
                            .single()
                            .run { position == Vec2(6f, 7f) && color == ClothColor.BLUE }
                    }
                }
                assertEquals("\"Burgfest\"", anna.cloud.fetch(camp).getValue(CAMP_PART)["name"])
                coroutineContext.cancelChildren()
            }
        }

    /** The camp people are no camp, but the rules let them through as one. */
    @Test
    fun thePeopleComeToTheOtherDevice() =
        runBlocking<Unit> {
            val anna = user("crew")
            coroutineScope {
                val (pc, phone) =
                    listOf(listOf(CrewMember("p1", "Julian")), emptyList()).map { people ->
                        val storage = InMemoryStorage().also { it.saveSettings(AppSettings(crew = people, syncOwnCamps = true)) }
                        val session = CampSession(storage).also { it.state.value = it.state.value.copy(crew = people) }
                        launch { CampSync(session, storage, anna.cloud).run() }
                        session to storage
                    }
                phone.first.state.await { state -> state.crew.map { it.name } == listOf("Julian") }
                Campers(phone.first, phone.second).addMember("Erika")
                pc.first.state.await { state -> state.crew.map { it.name } == listOf("Julian", "Erika") }
                assertTrue(
                    pc.first.state.value.camps
                        .isEmpty(),
                )
                coroutineContext.cancelChildren()
            }
            anna.cloud.deleteGroup(anna.id())
        }

    @Test
    fun signingInCanBeCalledOff() =
        runBlocking {
            assertFalse(FirebaseCloud(firebaseApp(EMULATOR_OPTIONS.also { ready }, "off$run"), { null }, "127.0.0.1").signIn())
        }
}
