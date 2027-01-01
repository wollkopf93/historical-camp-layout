package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.lifecycle.viewmodel.compose.viewModel
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.sync.CampCloud
import de.voculupo.historicalcamplayout.sync.CloudAccount
import de.voculupo.historicalcamplayout.sync.CloudCamp
import de.voculupo.historicalcamplayout.sync.FakeCloud
import de.voculupo.historicalcamplayout.sync.FakeServer
import de.voculupo.historicalcamplayout.sync.GroupRole
import de.voculupo.historicalcamplayout.sync.OpenedInvitation
import de.voculupo.historicalcamplayout.sync.inviteLink
import de.voculupo.historicalcamplayout.sync.toParts
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SyncUiTest {
    private val server = FakeServer()
    private val cloud = FakeCloud(server, CloudAccount("anna", "Anna"), signedIn = false)
    private val storage =
        InMemoryStorage().apply {
            saveProject(PlannerProject(id = "a", name = "Maimarkt", startDate = LocalDate(2027, 5, 1)))
            saveProject(PlannerProject(id = "b", name = "Burgfest", startDate = LocalDate(2027, 6, 1)))
        }

    private fun app(
        width: Int,
        offered: Boolean = true,
        cloud: CampCloud = this.cloud,
        block: suspend ComposeUiTest.() -> Unit,
    ) = runDesktopComposeUiTest(width = width, height = 900) {
        val planner = PlannerViewModel(storage)
        setContent {
            App(
                viewModel = planner,
                sync = { if (offered) viewModel { it.syncWith(cloud) } else null },
                today = LocalDate(2027, 4, 1),
                isAndroid = width < 600,
            )
        }
        block()
    }

    private fun ComposeUiTest.waitForText(text: String) =
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun fromSigningInToASharedCamp() =
        app(width = 1400) {
            onNodeWithText("Geräte und Gruppen").performClick()
            onNodeWithText("Mit Google anmelden").performClick()
            waitForText("Deine Lager auf allen Geräten?")
            onNodeWithText("Nur auf diesem Gerät").performClick()
            waitForText("Angemeldet als Anna")
            onNodeWithText("Gruppe anlegen").performScrollTo().performClick()
            onNode(hasSetTextAction()).performTextInput("Sippe")
            onAllNodesWithText("Gruppe anlegen").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
            waitForText("Leute: 1, Lager: 0")
            onNodeWithText("Sippe").performScrollTo().performClick()
            waitForText("Anna (du)")
            onNodeWithText("Jemanden einladen").performScrollTo().performClick()
            waitForText("join.html#")
            onNodeWithText("Link kopieren").assertExists()
            repeat(3) { onAllNodesWithContentDescription("Schließen").let { it[it.fetchSemanticsNodes().size - 1] }.performClick() }

            onNodeWithContentDescription("Mehr zu Burgfest").performClick()
            onNodeWithText("In Gruppe teilen").performClick()
            onNodeWithText("Teilen").performClick()
            waitUntil(timeoutMillis = 10_000) {
                server.data.value.camps
                    .isNotEmpty()
            }
            waitForText("„Burgfest“ ist jetzt in „Sippe“")
            onNodeWithText("Fertig").performClick()
            onNodeWithContentDescription("Mehr zu Burgfest").performClick()
            onNode(hasText("Löschen")).assertExists()
            onNodeWithText("Nicht mehr teilen").performClick()
            waitUntil(timeoutMillis = 10_000) {
                server.data.value.camps
                    .isEmpty()
            }
            assertEquals(2, storage.loadProjects().size)
        }

    /** Signing in on the way doesn't lose the camp, and the invitation is the next step. */
    @Test
    fun sharingLeadsFromTheCampToTheInvitation() =
        app(width = 400) {
            onNodeWithContentDescription("Mehr zu Burgfest").performClick()
            onNodeWithText("In Gruppe teilen").performScrollTo().performClick()
            waitForText("Zum Teilen brauchst du ein Google-Konto")
            onNodeWithText("Mit Google anmelden").performClick()
            waitForText("Name der Gruppe")
            onNode(hasSetTextAction()).performTextInput("Sippe")
            onNodeWithText("Teilen").performClick()
            waitForText("„Burgfest“ ist jetzt in „Sippe“")
            onNodeWithText("Jemanden einladen").performClick()
            waitForText("join.html#")
            assertEquals(1, server.data.value.camps.size)
        }

    @Test
    fun aPlanCanBeSharedFromItsMenu() =
        app(width = 400) {
            onNodeWithText("Burgfest").performClick()
            onNodeWithText("Mehr").performClick()
            onNodeWithText("In Gruppe teilen").performScrollTo().performClick()
            waitForText("„Burgfest“ teilen")
        }

    @Test
    fun aNewMemberMayPlanWithOneTap() =
        app(width = 1400) {
            val ben = FakeCloud(server, CloudAccount("ben", "Ben"))
            cloud.signIn()
            val id = cloud.createGroup("Sippe")
            waitUntil(timeoutMillis = 10_000) { storage.loadSettings()?.knownMembers?.get(id) != null }
            ben.join(cloud.invite(id))
            waitForText("Ben ist jetzt in „Sippe“")
            onNodeWithText("Darf mitplanen").performClick()
            waitUntil(timeoutMillis = 10_000) {
                server.data.value.groups
                    .single()
                    .roleOf("ben") == GroupRole.PLANNER
            }
            onNodeWithText("Ben ist jetzt in „Sippe“").assertDoesNotExist()
        }

    @Test
    fun onePhoneSwitchSendsAllCamps() =
        app(width = 400) {
            onNodeWithText("Gruppen").performClick()
            onNodeWithText("Mit Google anmelden").performClick()
            waitForText("Deine Lager auf allen Geräten?")
            onNodeWithText("Nur auf diesem Gerät").performClick()
            waitForText("Meine Lager auf allen Geräten")
            assertTrue(
                server.data.value.camps
                    .isEmpty(),
            )
            onNodeWithText("Meine Lager auf allen Geräten").performClick()
            waitUntil(timeoutMillis = 10_000) { server.data.value.camps.size == 2 }
            onNodeWithText("Gruppe beitreten").performScrollTo().performClick()
            onNode(hasSetTextAction()).performTextInput("falsch")
            onAllNodesWithText("Gruppe beitreten").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
            waitForText("Der Link stimmt nicht")
        }

    @Test
    fun anOpenedLinkAsksBeforeJoining() =
        app(width = 400) {
            val ben = FakeCloud(server, CloudAccount("ben", "Ben"))
            ben.createGroup("Sippe")
            val group =
                server.data.value.groups
                    .single()
            OpenedInvitation.open(inviteLink(ben.invite(group.id), isTest = true))
            waitForText("Du bist in eine Gruppe eingeladen")
            assertEquals(
                1,
                server.data.value.groups
                    .single()
                    .members.size,
            )
            onNodeWithText("Anmelden und beitreten").performClick()
            waitForText("Du bist in „Sippe“ dabei")
            waitForText("Bisher hat noch niemand ein Lager geteilt.")
            assertEquals(
                listOf(GroupRole.LEAD, GroupRole.VIEWER),
                server.data.value.groups
                    .single()
                    .members
                    .map { it.role },
            )
        }

    /** Somebody new sees the camp they were invited for, without the intro and without buttons that do nothing. */
    @Test
    fun whoeverJoinsLandsInTheOnlyCamp() {
        val ben = FakeCloud(server, CloudAccount("ben", "Ben"))
        listOf(400, 1400).forEach { width ->
            runDesktopComposeUiTest(width = width, height = 900) {
                val id = ben.createGroup("Sippe $width")
                val markt =
                    PlannerProject(id = "x", name = "Markt", assets = listOf(PlacedAsset("t", "saxon_2x4", position = Vec2(3f, 3f))))
                ben.addCamp(CloudCamp(id, "m$width"), markt.toParts(defaultPresets()))
                val planner = PlannerViewModel(InMemoryStorage().apply { seenHints = emptySet() })
                val anna = FakeCloud(server, CloudAccount("anna", "Anna"), signedIn = false)
                setContent {
                    App(
                        viewModel = planner,
                        sync = { viewModel { it.syncWith(anna) } },
                        today = LocalDate(2027, 4, 1),
                        isAndroid = width < 600,
                    )
                }
                OpenedInvitation.open(inviteLink(ben.invite(id), isTest = true))
                waitForText("Du bist in eine Gruppe eingeladen")
                onNodeWithText("Anmelden und beitreten").performClick()
                waitForText("Du bist in „Sippe $width“ dabei")
                onNodeWithText("Alles klar").performClick()
                assertEquals(false to "Markt", planner.uiState.value.run { showIntro to project.name })
                onNodeWithText("Nur ansehen").assertIsDisplayed()
                onNodeWithText("Messen").assertIsDisplayed()
                listOf("Fläche", "Mehrere", "Zelte").forEach { onNodeWithText(it).assertDoesNotExist() }
                onNodeWithText("Nur ansehen").performClick()
                waitForText("Du schaust in „Sippe $width“ zu")
            }
        }
    }

    /** The account arrives a moment after the start; until then the button could say the wrong thing. */
    @Test
    fun anOpenedLinkWaitsForTheAccount() {
        val accounts = MutableSharedFlow<CloudAccount?>(replay = 1)
        val slow =
            object : CampCloud by cloud {
                override val account = accounts
            }
        app(width = 400, cloud = slow) {
            OpenedInvitation.open("https://example.org/join.html#ABC")
            waitForIdle()
            onNodeWithText("Du bist in eine Gruppe eingeladen").assertDoesNotExist()
            accounts.emit(CloudAccount("anna", "Anna"))
            waitForText("Du bist in eine Gruppe eingeladen")
            onNodeWithText("Beitreten").assertExists()
            onNodeWithText("Anmelden und beitreten").assertDoesNotExist()
            OpenedInvitation.done()
        }
    }

    @Test
    fun whereSyncIsNotOfferedNothingShows() =
        app(width = 1400, offered = false) {
            onNodeWithText("Neues Lager").assertIsDisplayed()
            onNodeWithText("Geräte und Gruppen").assertDoesNotExist()
        }
}
