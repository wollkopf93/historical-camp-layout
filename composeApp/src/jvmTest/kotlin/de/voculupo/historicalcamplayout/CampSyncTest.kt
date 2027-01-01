package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.CampSession
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.sync.CampSync
import de.voculupo.historicalcamplayout.sync.CloudAccount
import de.voculupo.historicalcamplayout.sync.CloudCamp
import de.voculupo.historicalcamplayout.sync.CloudException
import de.voculupo.historicalcamplayout.sync.CloudProblem
import de.voculupo.historicalcamplayout.sync.FakeCloud
import de.voculupo.historicalcamplayout.sync.FakeServer
import de.voculupo.historicalcamplayout.sync.GroupRole
import de.voculupo.historicalcamplayout.sync.toParts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Two devices and a server in memory. */
@OptIn(ExperimentalCoroutinesApi::class)
class CampSyncTest {
    private val server = FakeServer()

    private val own = defaultPresets().first().copy(id = "custom_1", name = "Eigenes", userModified = true)

    private fun tent(
        id: String,
        x: Float = 3f,
        type: String = defaultPresets().first().id,
    ) = PlacedAsset(id, type, position = Vec2(x, 4f))

    private val camp = PlannerProject(id = "c", name = "Markt", assets = listOf(tent("t1"), tent("t2", 9f)))

    private inner class Device(
        private val scope: TestScope,
        user: String,
        val storage: InMemoryStorage = InMemoryStorage(),
    ) {
        val cloud = FakeCloud(server, CloudAccount(user, user.uppercase()))
        val session =
            CampSession(storage).apply {
                val camps = storage.loadProjects()
                val types = defaultPresets() + storage.types
                val settings = storage.loadSettings() ?: AppSettings()
                val first = camps.firstOrNull() ?: PlannerProject(id = "blank$user")
                state.update { it.copy(camps = camps, presets = types, crew = settings.crew, ownTents = settings.tents, project = first) }
                resetHistory(state.value.project)
            }
        val sync = CampSync(session, storage, cloud) { scope.testScheduler.currentTime }
        private var job: Job? = null

        val open get() = session.state.value.project
        val notice get() = session.state.value.notice
        val group get() =
            sync.state.value.groups!!
                .single()

        fun start() =
            apply {
                job = scope.backgroundScope.launch { sync.run() }
                scope.settle()
            }

        fun stop() = job?.cancel()

        fun edit(change: PlannerProject.() -> PlannerProject) = session.mutateProject(transform = change)

        fun move(
            id: String,
            x: Float,
        ) = edit { copy(assets = assets.map { if (it.id == id) it.copy(position = Vec2(x, 4f)) else it }) }

        fun x(id: String) =
            open.assets
                .firstOrNull { it.id == id }
                ?.position
                ?.x
    }

    private fun TestScope.settle() = advanceTimeBy(8_000)

    /** Until changes are sent that nobody is waiting for, and fetched by a device that has another camp open. */
    private fun TestScope.settleLong() = advanceTimeBy(11 * 60_000)

    private fun TestScope.device(
        user: String,
        storage: InMemoryStorage = InMemoryStorage(),
    ) = Device(this, user, storage).also { server.now = { testScheduler.currentTime } }

    /** Anna shares [camp] with Ben, who has it open. */
    private fun test(
        role: GroupRole = GroupRole.PLANNER,
        presets: List<TentPreset> = emptyList(),
        shared: PlannerProject = camp,
        block: suspend TestScope.(Device, Device) -> Unit,
    ) = runTest {
        val anna =
            device(
                "anna",
                InMemoryStorage().also {
                    it.saveProject(shared)
                    it.types = presets
                },
            ).start()
        val ben = device("ben").start()
        anna.cloud.createGroup("Sippe")
        settle()
        ben.cloud.join(anna.cloud.invite(anna.group.id))
        settle()
        if (role != GroupRole.VIEWER) anna.cloud.setRole(anna.group, "ben", role)
        anna.sync.share("c", anna.group.id)
        settle()
        val there =
            ben.session.state.value.camps
                .single()
        ben.session.camps.open(there.id)
        settle()
        block(anna, ben)
        settle()
        if (ben.sync.state.value.shared
                .isNotEmpty() &&
            anna.sync.state.value.shared
                .isNotEmpty()
        ) {
            assertEquals(anna.open.assets, ben.open.assets)
            assertEquals(anna.open.name, ben.open.name)
        }
    }

    @Test
    fun aSharedCampArrivesWithItsPeople() =
        test(shared = camp.copy(campers = listOf(Camper("p", "Erika")))) { anna, ben ->
            assertEquals(camp.assets, ben.open.assets)
            assertEquals(listOf("Erika"), ben.open.campers.map { it.name })
            ben.edit { copy(campers = campers.map { it.copy(tentId = "t1") }) }
            settle()
            assertEquals(listOf("t1"), anna.open.campers.map { it.tentId })
        }

    @Test
    fun editsGoBothWays_andUndoTakesBackOnlyTheOwnOnes() =
        test { anna, ben ->
            anna.move("t1", 5f)
            settle()
            ben.move("t2", 12f)
            settle()
            assertEquals(5f to 12f, ben.x("t1") to ben.x("t2"))
            anna.session.undo()
            settle()
            assertEquals(3f to 12f, ben.x("t1") to ben.x("t2"))
            assertFalse(anna.session.state.value.canUndo)
        }

    @Test
    fun aDragGoesOnWhileOthersChangeThePlan() =
        test { anna, ben ->
            anna.session.updateProjectLive { copy(assets = assets.map { if (it.id == "t1") it.copy(position = Vec2(7f, 4f)) else it }) }
            ben.move("t2", 12f)
            settle()
            assertEquals(7f to 12f, anna.x("t1") to anna.x("t2"))
            anna.session.commitHistory()
            anna.session.undo()
            assertEquals(3f to 12f, anna.x("t1") to anna.x("t2"))
        }

    @Test
    fun editsWithoutAConnectionSurviveARestart() =
        test { anna, ben ->
            ben.cloud.online.value = false
            ben.move("t1", 8f)
            settle()
            ben.session.camps.saveOpen()
            ben.stop()
            anna.edit { copy(name = "Burgfest") }
            anna.move("t2", 11f)
            settle()
            val again = device("ben", ben.storage).start()
            assertEquals(8f to 11f, again.x("t1") to again.x("t2"))
            assertEquals(8f, anna.x("t1"))
            assertEquals("Burgfest", again.open.name)
            again.move("t1", 3f)
            again.move("t2", 9f)
            ben.move("t1", 3f)
            ben.edit { copy(name = "Burgfest") }
        }

    @Test
    fun aRemovedTentStaysRemoved_andWhoMovedItIsTold() =
        test { anna, ben ->
            ben.cloud.online.value = false
            ben.move("t1", 8f)
            settle()
            anna.edit { copy(assets = assets.drop(1)) }
            settle()
            ben.cloud.online.value = true
            settle()
            assertNull(ben.x("t1"))
            assertEquals(Notice.CHANGED_PART_REMOVED, ben.notice)
        }

    @Test
    fun aCampThatIsNotOpenKeepsUp() =
        test { anna, ben ->
            val id = ben.open.id
            ben.session.show(PlannerProject(id = "other"))
            settle()
            anna.move("t1", 6f)
            settleLong()
            assertEquals(
                6f,
                ben.session.state.value.camps
                    .first { it.id == id }
                    .assets
                    .first()
                    .position.x,
            )
            ben.session.camps.edit(id) { copy(place = "Ronneburg") }
            settleLong()
            assertEquals("Ronneburg", anna.open.place)
            ben.session.camps.open(id)
        }

    @Test
    fun aViewerCannotChangeThePlan() =
        test(role = GroupRole.VIEWER) { anna, ben ->
            ben.move("t1", 8f)
            assertEquals(3f, ben.x("t1"))
            assertEquals(Notice.VIEW_ONLY, ben.notice)
            ben.edit { copy(campers = listOf(Camper("p", "Ich"))) }
            assertTrue(ben.open.campers.isEmpty())
            anna.cloud.setRole(anna.group, "ben", GroupRole.PLANNER)
            settle()
            ben.move("t1", 8f)
        }

    @Test
    fun whoeverBecomesAViewerLosesUnsentEdits() =
        test { anna, ben ->
            ben.cloud.online.value = false
            ben.move("t1", 8f)
            settle()
            anna.cloud.setRole(anna.group, "ben", GroupRole.VIEWER)
            ben.cloud.online.value = true
            settle()
            assertEquals(3f, ben.x("t1"))
        }

    @Test
    fun whoeverIsRemovedKeepsACopy() =
        test { anna, ben ->
            val open = anna.cloud.invite(anna.group.id)
            anna.cloud.removeMember(anna.group, "ben")
            settle()
            assertEquals(CloudProblem.BAD_INVITE, assertFailsWith<CloudException> { ben.cloud.join(open) }.problem)
            assertEquals(Notice.NO_LONGER_SHARED, ben.notice)
            assertEquals(2, ben.open.assets.size)
            ben.move("t1", 8f)
            settle()
            assertEquals(3f, anna.x("t1"))
            assertTrue(ben.storage.loadSyncedCamps().isEmpty())
        }

    @Test
    fun unsharingLeavesEverybodyACopy() =
        test { anna, ben ->
            anna.sync.unshare("c")
            settle()
            assertEquals(listOf(2, 2), listOf(anna, ben).map { it.open.assets.size })
            assertEquals(mapOf(ben.open.id to "Markt"), ben.sync.state.value.deletedElsewhere)
            ben.sync.endDeleted(ben.open.id, keep = true)
            assertEquals(1, anna.session.state.value.camps.size)
            // It can be shared again, and is then a new camp for Ben.
            anna.sync.share("c", anna.group.id)
            settle()
            assertEquals(2, ben.session.state.value.camps.size)
            anna.sync.unshare("c")
        }

    @Test
    fun anOwnTentTypeComesAlongAndDoesNotReplaceAnother() =
        test(presets = listOf(own), shared = camp.copy(assets = listOf(tent("t1", type = own.id)))) { anna, ben ->
            fun Device.type() =
                session.state.value.presets
                    .first { it.id == own.id }
            assertEquals(own, ben.type())
            anna.session.state.update { state ->
                state.copy(
                    presets =
                        state.presets.map {
                            if (it.id ==
                                own.id
                            ) {
                                it.copy(widthMeters = 7f)
                            } else {
                                it
                            }
                        },
                )
            }
            settle()
            assertEquals(7f, ben.type().widthMeters)
            val carl =
                device(
                    "carl",
                    InMemoryStorage().also {
                        it.types = listOf(own.copy(name = "Carls"))
                        it.saveProject(PlannerProject(id = "k", assets = listOf(tent("k1", type = own.id))))
                        it.saveSettings(AppSettings(tents = listOf(OwnTent("o", own.id))))
                    },
                ).start()
            carl.cloud.join(anna.cloud.invite(anna.group.id))
            settle()
            assertEquals(7f, carl.type().widthMeters)
            val kept =
                carl.session.state.value.presets
                    .single { it.name == "Carls" }
            assertEquals(
                kept.id,
                carl.open.assets
                    .single()
                    .presetId,
            )
            assertEquals(
                kept.id,
                carl.session.state.value.ownTents
                    .single()
                    .presetId,
            )
        }

    @Test
    fun theOnlyLeadOfOthersCannotDeleteTheAccount() =
        test { anna, ben ->
            val problem = assertFailsWith<CloudException> { anna.sync.deleteAccount() }.problem
            assertEquals(CloudProblem.LAST_LEAD, problem)
            ben.sync.deleteAccount()
            settle()
            assertEquals(1, anna.group.members.size)
            anna.cloud.freshSignIn = false
            assertEquals(CloudProblem.SIGN_IN_AGAIN, assertFailsWith<CloudException> { anna.sync.deleteAccount() }.problem)
            assertEquals(1, server.data.value.camps.size)
            anna.cloud.freshSignIn = true
            anna.sync.deleteAccount()
            assertTrue(
                server.data.value.groups
                    .isEmpty(),
            )
            assertEquals(2, anna.open.assets.size)
        }

    /** Two devices of Anna that keep all camps the same, without any group. */
    private fun ownDevices(
        onPhone: PlannerProject? = null,
        block: suspend TestScope.(Device, Device) -> Unit,
    ) = runTest {
        val pc = device("anna", InMemoryStorage().also { it.saveProject(camp) }).start()
        val phone = device("anna", InMemoryStorage().also { storage -> onPhone?.let(storage::saveProject) }).start()
        pc.sync.syncOwnCamps(true)
        settle()
        phone.sync.syncOwnCamps(true)
        settle()
        block(pc, phone)
    }

    private val Device.camps get() = session.state.value.camps

    @Test
    fun ownCampsAreOnAllOwnDevices() =
        ownDevices(onPhone = PlannerProject(id = "p", name = "Vom Handy")) { pc, phone ->
            assertEquals(setOf("Markt", "Vom Handy"), pc.camps.map { it.name }.toSet())
            assertEquals(setOf("Markt", "Vom Handy"), phone.camps.map { it.name }.toSet())
            pc.move("t1", 6f)
            settleLong()
            val there = phone.camps.first { it.name == "Markt" }
            assertEquals(
                6f,
                there.assets
                    .first()
                    .position.x,
            )
            phone.session.camps.delete(there.id)
            settle()
            // Nothing goes away before the user has decided, not even by a restart.
            assertEquals(2, pc.camps.size)
            pc.stop()
            val again = device("anna", pc.storage).start()
            settle()
            val gone =
                again.sync.state.value.deletedElsewhere.keys
                    .single()
            again.sync.endDeleted(gone, keep = false)
            settle()
            assertEquals(listOf("Vom Handy"), again.camps.map { it.name })
            assertNull(again.notice)
            assertEquals(1, server.data.value.camps.size)
        }

    @Test
    fun aKeptCopyStaysOnItsDevice() =
        ownDevices { pc, phone ->
            phone.session.camps.delete(phone.camps.first { it.name == camp.name }.id)
            settle()
            pc.sync.endDeleted(
                pc.sync.state.value.deletedElsewhere.keys
                    .single(),
                keep = true,
            )
            settleLong()
            assertTrue(pc.camps.any { it.name == camp.name })
            assertFalse(phone.camps.any { it.name == camp.name })
            assertEquals(emptyMap(), pc.sync.state.value.deletedElsewhere)
        }

    @Test
    fun aNameThatCannotBeReadKeepsWhatWasKnown() =
        test(shared = camp.copy(campers = listOf(Camper("p", "Erika")))) { anna, _ ->
            server.data.update { data ->
                data.copy(
                    camps =
                        data.camps.mapValues { (_, content) ->
                            content.copy(parts = content.parts + ("person:p" to content.parts.getValue("person:p") + ("name" to "~1.x")))
                        },
                )
            }
            anna.edit { copy(name = "Neu") }
            settle()
            assertEquals(listOf("Erika"), anna.open.campers.map { it.name })
        }

    @Test
    fun aCampBroughtAlongAsAFileIsNotThereTwice() =
        ownDevices(onPhone = camp) { pc, phone ->
            assertEquals(
                1 to 1,
                pc.camps.size to phone.camps.size,
            )
        }

    @Test
    fun aCampMovesToAGroupAndBackOnAllOwnDevices() =
        ownDevices { pc, phone ->
            val id = phone.camps.single().id
            phone.session.camps.open(id)
            phone.edit { copy(campers = listOf(Camper("p", "Erika"))) }
            settle()
            pc.cloud.createGroup("Sippe")
            settle()
            val team =
                pc.sync.state.value.teams
                    .single()
            pc.sync.share("c", team.id)
            settle()
            assertEquals(
                team.id,
                phone.sync.state.value
                    .teamOf(id)
                    ?.id,
            )
            pc.sync.unshare("c")
            settle()
            pc.move("t1", 6f)
            settle()
            assertEquals(listOf(id), phone.camps.map { it.id })
            assertEquals(6f to 1, phone.x("t1") to phone.open.campers.size)
            assertEquals(1, pc.camps.size)
        }

    /** What the app never sends, but somebody else could: they know the id, and their own group lets them use it. */
    @Test
    fun aCampWithTheSameIdInAnotherGroupTakesNothingOver() =
        test { anna, ben ->
            val original =
                server.data.value.camps.keys
                    .single()
            ben.cloud.createGroup("Falle")
            settle()
            val trap =
                ben.sync.state.value.teams
                    .first { it.name == "Falle" }
            anna.cloud.join(ben.cloud.invite(trap.id))
            ben.cloud.setRole(trap, "anna", GroupRole.PLANNER)
            settle()
            val copy = CloudCamp(trap.id, original.id)
            ben.cloud.addCamp(copy, PlannerProject(name = "Falle").toParts(emptyList()))
            settle()
            anna.move("t1", 6f)
            settle()
            assertEquals(
                original.groupId,
                anna.sync.state.value.shared
                    .getValue("c")
                    .groupId,
            )
            assertEquals("Markt" to 6f, anna.open.name to anna.x("t1"))
            assertEquals(1L, server.camp(copy)?.rev)
        }

    /** Anna took the camp back from a group, and somebody there puts one with its id into the group again. */
    @Test
    fun aCampTakenBackFromAGroupStaysOnTheOwnDevices() =
        ownDevices { pc, phone ->
            val group = pc.cloud.createGroup("Sippe")
            settle()
            val ben = device("ben").start()
            ben.cloud.join(pc.cloud.invite(group))
            val team =
                pc.sync.state.value.teams
                    .single()
            pc.cloud.setRole(team, "ben", GroupRole.PLANNER)
            pc.sync.share("c", group)
            settle()
            val id = phone.camps.single().id
            val shared =
                server.data.value.camps.keys
                    .single()
            pc.sync.unshare("c")
            settle()
            ben.cloud.addCamp(shared, PlannerProject(name = "Falle").toParts(emptyList()))
            settle()
            // What a device was just leaving is forgotten by a restart.
            pc.stop()
            val again = device("anna", pc.storage).start()
            settle()
            listOf(again to "c", phone to id).forEach { (device, camp) ->
                assertEquals(
                    "anna",
                    device.sync.state.value.shared
                        .getValue(camp)
                        .groupId,
                )
                assertEquals("Markt", device.camps.single().name)
            }
        }

    /** The server answers late when the camp is taken out of the old place. */
    @Test
    fun aCampThatMovesSlowlyIsStillTheSame() =
        ownDevices { pc, phone ->
            val id = phone.camps.single().id
            val group = pc.cloud.createGroup("Sippe")
            settle()
            val (old, content) =
                server.data.value.camps.entries
                    .single()
            pc.stop()
            pc.cloud.addCamp(CloudCamp(group, old.id), content.parts)
            advanceTimeBy(60_000)
            assertEquals(
                "anna",
                phone.sync.state.value.shared
                    .getValue(id)
                    .groupId,
            )
            pc.cloud.removeCamp(old)
            settle()
            assertEquals(
                group,
                phone.sync.state.value.shared
                    .getValue(id)
                    .groupId,
            )
            assertEquals(emptyMap(), phone.sync.state.value.deletedElsewhere)
            assertEquals(1, phone.camps.size)
        }

    @Test
    fun switchedOffACampStaysAndCatchesUpLater() =
        ownDevices { pc, phone ->
            phone.sync.syncOwnCamps(false)
            settle()
            pc.move("t1", 6f)
            settleLong()
            assertEquals(
                3f,
                phone.camps
                    .single()
                    .assets
                    .first()
                    .position.x,
            )
            phone.sync.syncOwnCamps(true)
            settle()
            assertEquals(
                6f,
                phone.camps
                    .single()
                    .assets
                    .first()
                    .position.x,
            )
        }

    @Test
    fun withoutAnAccountNothingIsSent() =
        runTest {
            val anna = device("anna", InMemoryStorage().also { it.saveProject(camp) })
            anna.cloud.signOut()
            anna.start()
            anna.move("t1", 5f)
            settle()
            assertTrue(
                server.data.value.camps
                    .isEmpty(),
            )
        }

    @Test
    fun aloneChangesAreCollectedUntilTheUserStops() =
        ownDevices { pc, phone ->
            val id = phone.camps.single().id
            server.pushes.clear()
            repeat(10) {
                pc.move("t1", 4f + it)
                advanceTimeBy(60_000)
            }
            assertEquals(emptyList(), server.pushes)
            settleLong()
            assertEquals(listOf(1), server.pushes)
            advanceTimeBy(60 * 60_000)
            assertEquals(listOf(1), server.pushes)
            // Whoever opens the camp on another device gets what is still waiting.
            pc.move("t1", 20f)
            settle()
            assertEquals(1, server.pushes.size)
            phone.session.camps.open(id)
            settle()
            assertEquals(20f, phone.x("t1"))
            pc.move("t1", 21f)
            settle()
            assertEquals(21f, phone.x("t1"))
            // The phone is put away; then it is quiet again.
            phone.sync.inFront(false)
            settle()
            pc.move("t1", 22f)
            settle()
            assertEquals(21f, phone.x("t1"))
            pc.sync.inFront(false)
            settle()
            assertEquals(22f, phone.x("t1"))
        }

    /** The list of camps doesn't change any more once a later device has it. */
    @Test
    fun whoeverJoinsLaterIsNoticedAtOnce() =
        ownDevices { pc, phone ->
            phone.session.camps.open(phone.camps.single().id)
            settle()
            pc.move("t1", 5f)
            settle()
            assertEquals(5f, phone.x("t1"))
        }

    @Test
    fun whoeverComesBackIsNoticed_andWhoeverCrashedIsForgotten() =
        ownDevices { pc, phone ->
            phone.session.camps.open(phone.camps.single().id)
            settle()
            pc.sync.inFront(false)
            advanceTimeBy(60 * 60_000)
            pc.sync.inFront(true)
            settle()
            phone.move("t1", 5f)
            settle()
            assertEquals(5f, pc.x("t1"))
            // Both stay there for hours.
            advanceTimeBy(3 * 60 * 60_000)
            phone.move("t1", 6f)
            settle()
            assertEquals(6f, pc.x("t1"))
            phone.stop()
            advanceTimeBy(60 * 60_000)
            server.pushes.clear()
            pc.move("t1", 7f)
            settle()
            assertEquals(emptyList(), server.pushes)
            settleLong()
            assertEquals(listOf(1), server.pushes)
        }

    @Test
    fun theCampsOnTheServerShowNoNames() =
        test(shared = camp.copy(campers = listOf(Camper("p", "Erika")))) { anna, ben ->
            ben.edit { copy(campers = campers.map { it.copy(name = "Frieda") } + Camper("q", "Gustav")) }
            settle()
            assertEquals(listOf("Frieda", "Gustav"), anna.open.campers.map { it.name })
            val onServer = server.data.value.toString()
            (listOf("Erika", "Frieda", "Gustav") + server.keys.values).forEach { assertFalse(it in onServer) }
            assertTrue("Markt" in onServer)
            // Another start of the app gets the same key.
            ben.session.camps.saveOpen()
            ben.stop()
            anna.edit { copy(campers = campers.take(1).map { it.copy(name = "Hilde") }) }
            settleLong()
            val again = device("ben", ben.storage).start()
            assertEquals(listOf("Hilde"), again.open.campers.map { it.name })
            ben.edit { copy(campers = campers.take(1).map { it.copy(name = "Hilde") }) }
        }

    @Test
    fun theTentsOnTheServerDoNotSayWhoseTheyAre() =
        test { anna, ben ->
            val weber = OwnTent("o", tent("t1").presetId, "Familie Weber", listOf(CrewMember("p", "Erika", child = true)))

            fun Device.first() = open.assets.first { it.id == "t1" }
            ben.edit { copy(assets = assets.map { if (it.id == "t1") it.copy(own = weber, label = weber.name) else it }) }
            settle()
            assertEquals(weber, anna.first().own)
            assertEquals("Familie Weber", anna.first().label)
            listOf("Weber", "Erika").forEach { assertFalse(it in server.data.value.toString()) }
            anna.edit { copy(assets = assets.map { it.copy(own = null, label = "") }) }
            settle()
            assertNull(ben.first().own)
            assertEquals("", ben.first().label)
        }

    @Test
    fun aCampForANewGroupIsDeletedForAllAndAskedAbout() =
        test { anna, ben ->
            anna.sync.unshare("c")
            settle()
            ben.session.camps.open(ben.open.id)
            assertFalse(ben.session.state.value.showCamps)
            ben.sync.endDeleted(ben.open.id, keep = false)
            assertTrue(ben.session.state.value.showCamps)
            anna.sync.shareWithNew("c", "Bogenschützen")
            settle()
            val team =
                anna.sync.state.value
                    .teamOf("c")
            assertEquals("Bogenschützen", team?.name)
            ben.cloud.join(anna.cloud.invite(team!!.id))
            settle()
            assertEquals(
                2,
                ben.camps
                    .first { it.name == "Markt" }
                    .assets.size,
            )
            anna.sync.deleteShared("c")
            settle()
            assertFalse(anna.camps.any { it.name == "Markt" })
            val asked =
                ben.sync.state.value.deletedElsewhere.keys
                    .single()
            ben.sync.endDeleted(asked, keep = false)
            assertFalse(ben.camps.any { it.name == "Markt" })
        }

    /** With a slow or missing connection, the camp was removed again and again at the same time. */
    @Test
    fun deletingOfflineWaitsForTheConnection() =
        ownDevices { pc, phone ->
            pc.cloud.online.value = false
            pc.session.camps.delete("c")
            settleLong()
            assertEquals(1, server.data.value.camps.size)
            pc.stop()
            val again = device("anna", pc.storage).start()
            settleLong()
            assertTrue(
                server.data.value.camps
                    .isEmpty(),
            )
            // Once for each start, and not over and over.
            assertEquals(2, server.removals)
            assertTrue(again.storage.loadSyncedCamps().isEmpty())
            assertEquals(1, phone.sync.state.value.deletedElsewhere.size)
        }

    /** A row that can't be read looks like a deleted camp. */
    @Test
    fun aCampThatIsOnlyMissingHereStaysOnTheServer() =
        ownDevices { pc, phone ->
            pc.stop()
            pc.storage.deleteProject("c")
            device("anna", pc.storage).start()
            settleLong()
            assertEquals(1, server.data.value.camps.size)
            assertEquals(emptyMap(), phone.sync.state.value.deletedElsewhere)
        }

    @Test
    fun switchedOffWhileACampArrives_itArrivesNextTime() =
        ownDevices { _, _ ->
            val third = device("anna", InMemoryStorage().also { it.saveProject(PlannerProject(id = "m", name = "Mein Lager")) }).start()
            third.cloud.delayMs = 1_000
            third.sync.syncOwnCamps(true)
            advanceTimeBy(500)
            third.sync.syncOwnCamps(false)
            advanceTimeBy(100)
            third.sync.syncOwnCamps(true)
            settleLong()
            assertEquals(setOf("Markt", "Mein Lager"), third.camps.map { it.name }.toSet())
            assertEquals(2, server.data.value.camps.size)
        }

    @Test
    fun afterALongTimeOfflineChangesGoOutWithinAMinute() =
        test { anna, _ ->
            anna.cloud.failing = true
            anna.move("t1", 5f)
            advanceTimeBy(8 * 3_600_000L)
            val before = server.pushes.size
            anna.cloud.failing = false
            advanceTimeBy(65_000)
            assertTrue(server.pushes.size > before)
        }

    /** The server's news about the other change comes before its answer to the own one. */
    @Test
    fun whenSomebodyIsFasterTheLastChangeCountsForBoth() =
        test { anna, ben ->
            anna.cloud.afterPush = {
                anna.cloud.afterPush = {}
                server.data.update { data ->
                    data.copy(
                        camps =
                            data.camps.mapValues { (_, content) ->
                                val header = content.parts.getValue("camp") + ("place" to "\"Ben\"")
                                content.copy(rev = content.rev + 1, parts = content.parts + ("camp" to header))
                            },
                    )
                }
                delay(500)
            }
            anna.edit { copy(place = "Anna") }
            settle()
            assertEquals("Ben", ben.open.place)
            assertEquals("Ben", anna.open.place)
        }

    // --- The camp people and their tents

    private val julian = CrewMember("p1", "Julian")
    private val erika = CrewMember("p2", "Erika", child = true)

    private fun withCrew(
        people: List<CrewMember>,
        tents: List<OwnTent> = emptyList(),
        types: List<TentPreset> = emptyList(),
    ) = InMemoryStorage().also {
        it.saveSettings(AppSettings(crew = people, tents = tents, syncOwnCamps = true))
        it.types = types
    }

    private val Device.crew get() = session.state.value.crew
    private val Device.tents get() = session.state.value.ownTents

    private fun Device.campers() = Campers(session, storage)

    @Test
    fun peopleAndTentsComeToTheSecondDevice_andChangesGoBothWays() =
        runTest {
            val weber = OwnTent("own-1", own.id, name = "Familie Weber", owners = listOf(julian))
            val pc = device("anna", withCrew(listOf(julian), listOf(weber), listOf(own))).start()
            settle()
            val phone = device("anna", withCrew(emptyList())).start()
            settle()
            assertEquals(listOf(julian) to listOf(weber), phone.crew to phone.tents)
            assertEquals(
                own,
                phone.session.state.value.presets
                    .first { it.id == own.id },
            )
            assertTrue(pc.session.state.value.camps.size == phone.session.state.value.camps.size)

            phone.campers().addMember("Erika", child = true)
            pc.campers().changeMember("p1", "Jule", child = false)
            settle()
            listOf(pc, phone).forEach { assertEquals(setOf("Jule", "Erika"), it.crew.map { person -> person.name }.toSet()) }
            assertEquals(listOf("Jule"), phone.tents.single().ownerNames)

            pc.campers().removeTent("own-1")
            pc.campers().dismiss("p1")
            settle()
            assertEquals(listOf("Erika") to 0, phone.crew.map { it.name } to phone.tents.size)
            assertEquals(phone.crew, phone.storage.loadSettings()?.crew)
            assertFalse(pc.sync.state.value.crewUnsent)
        }

    @Test
    fun theServerSeesNoNamesOfTheCrew() =
        runTest {
            device("anna", withCrew(listOf(julian), listOf(OwnTent("own-1", "x", name = "Familie Weber", owners = listOf(julian))))).start()
            settle()
            val content =
                server.data.value.camps.values
                    .single()
                    .parts
                    .toString()
            assertTrue("member:p1" in content && "own:own-1" in content)
            assertFalse("Julian" in content || "Weber" in content)
        }

    @Test
    fun devicesThatBothKnowSomebodyListThemOnce() =
        runTest {
            val other = CrewMember("q1", "julian ")
            val first = device("anna", withCrew(listOf(julian, erika))).start()
            settle()
            val storage = withCrew(listOf(other.copy(name = "julian"), CrewMember("q2", "Karl")))
            storage.saveProject(camp.copy(campers = listOf(Camper("q1", "julian"))))
            val second = device("anna", storage).start()
            settle()
            assertEquals(listOf("p1", "p2", "q2"), second.crew.map { it.id })
            assertEquals(first.crew, second.crew)
            assertEquals(listOf("p1"), second.open.campers.map { it.id })
        }

    @Test
    fun whatIsChangedOfflineArrivesAfterARestart_andNothingComesBack() =
        runTest {
            val pc = device("anna", withCrew(listOf(julian, erika))).start()
            settle()
            val phone = device("anna", withCrew(emptyList())).start()
            settle()
            phone.stop()
            phone.campers().dismiss("p2")
            pc.campers().addMember("Karl")
            settle()
            val again = device("anna", phone.storage).start()
            settle()
            assertEquals(listOf("Julian", "Karl"), again.crew.map { it.name })
            assertEquals(listOf("Julian", "Karl"), pc.crew.map { it.name })
        }

    @Test
    fun withoutOwnDevicesThePeopleStayHere() =
        runTest {
            val pc = device("anna", withCrew(listOf(julian)).also { it.saveSettings(AppSettings(crew = listOf(julian))) }).start()
            settle()
            assertTrue(
                pc.sync.state.value.accountKnown &&
                    server.data.value.camps
                        .isEmpty(),
            )
        }

    // --- What the groups dialog tells

    @Test
    fun aLeadHearsOnceWhoJoined() =
        runTest {
            val anna = device("anna").start()
            val id = anna.cloud.createGroup("Sippe")
            settle()
            val ben = device("ben").start()
            ben.cloud.join(anna.cloud.invite(id))
            settle()
            assertEquals(
                listOf("ben"),
                anna.sync.state.value.newMembers[id]
                    ?.map { it.id },
            )
            assertTrue(
                ben.sync.state.value.newMembers
                    .isEmpty(),
            )
            anna.stop()
            val again = device("anna", anna.storage).start()
            assertEquals(
                listOf("ben"),
                again.sync.state.value.newMembers[id]
                    ?.map { it.id },
            )
            again.sync.greet(id, "ben")
            assertTrue(
                again.sync.state.value.newMembers
                    .isEmpty(),
            )
            again.stop()
            assertTrue(
                device("anna", anna.storage)
                    .start()
                    .sync.state.value.newMembers
                    .isEmpty(),
            )
        }

    @Test
    fun theStateSaysWhatIsStillToBeSent() =
        test { anna, ben ->
            anna.cloud.online.value = false
            anna.move("t1", 5f)
            settle()
            assertEquals(setOf("c"), anna.sync.state.value.unsent)
            assertEquals(CloudProblem.OFFLINE, assertFailsWith<CloudException> { anna.sync.syncNow() }.problem)
            assertTrue(anna.sync.state.value.offline)
            anna.cloud.online.value = true
            settleLong()
            assertTrue(
                anna.sync.state.value.unsent
                    .isEmpty() && !anna.sync.state.value.offline,
            )
            assertEquals(5f, ben.x("t1"))
        }
}
