package de.voculupo.historicalcamplayout.sync

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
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
import de.voculupo.historicalcamplayout.InMemoryStorage
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.sync.firebase.EMULATOR_OPTIONS
import de.voculupo.historicalcamplayout.sync.firebase.FirebaseCloud
import de.voculupo.historicalcamplayout.sync.firebase.emulatorToken
import de.voculupo.historicalcamplayout.sync.firebase.firebaseApp
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals

/** Two invented people use the app one after the other, with the real libraries and access rules; see [FirebaseCloudTest]. */
@OptIn(ExperimentalTestApi::class)
class TwoPeopleUiTest {
    @Before
    fun onlyWithAnEmulator() = assumeTrue(System.getenv("FIRESTORE_EMULATOR_HOST") != null)

    private val run = Random.nextInt(1_000_000)

    private inner class Person(
        val name: String,
    ) {
        val cloud =
            FirebaseCloudTest.ready.let {
                FirebaseCloud(firebaseApp(EMULATOR_OPTIONS, "$name$run"), { emulatorToken("$name$run") }, "127.0.0.1")
            }
        val storage = InMemoryStorage()

        /** One start of the app. */
        fun app(block: suspend ComposeUiTest.() -> Unit) =
            runDesktopComposeUiTest(width = 400, height = 900) {
                setContent {
                    App(
                        viewModel = viewModel { PlannerViewModel(storage) },
                        sync = { viewModel { it.syncWith(cloud) } },
                        today = LocalDate(2027, 4, 1),
                        isAndroid = true,
                    )
                }
                block()
            }
    }

    private fun ComposeUiTest.waitForText(text: String) =
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.waitForMenu() =
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithContentDescription("Mehr zu Burgfest").fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.openGroup() {
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithContentDescription("Geräte und Gruppen").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Geräte und Gruppen").performClick()
        waitForText("Leute: ")
        // The list behind the dialog has a heading with the same name.
        onAllNodesWithText("Sippe").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
        waitForText("Gemeinsame Lager")
    }

    @Test
    fun invitingJoiningAndDeleting() {
        val anna = Person("Anna")
        val ben = Person("Ben")
        anna.storage.saveProject(PlannerProject(id = "b", name = "Burgfest", startDate = LocalDate(2027, 6, 1)))
        anna.storage.saveProject(PlannerProject(id = "f", name = "Frühlingsmarkt", startDate = LocalDate(2027, 5, 1)))
        // With a single camp the app would start with its plan.
        listOf("Maimarkt", "Erntefest").forEach { anna.storage.saveProject(PlannerProject(id = it, name = it)) }
        ben.storage.saveProject(PlannerProject(id = "u", name = "Übungslager"))
        runBlocking { anna.cloud.signIn() }

        anna.app {
            waitForMenu()
            // Until the groups have arrived, sharing opens the dialog of the groups.
            waitUntil(timeoutMillis = 20_000) {
                onNodeWithContentDescription("Mehr zu Burgfest").performClick()
                onNodeWithText("In Gruppe teilen").performClick()
                waitForIdle()
                val ready = onAllNodesWithText("Teilen").fetchSemanticsNodes().isNotEmpty()
                if (!ready) onNodeWithContentDescription("Schließen").performClick()
                ready
            }
            onNode(hasSetTextAction()).performTextInput("Sippe")
            onNodeWithText("Teilen").performClick()
            waitUntil(timeoutMillis = 20_000) { anna.storage.loadSyncedCamps().isNotEmpty() }
        }
        val group =
            anna.storage
                .loadSyncedCamps()
                .single()
                .groupId
        val code = runBlocking { anna.cloud.invite(group) }
        assertEquals(code, runBlocking { anna.cloud.invite(group) })

        ben.app {
            OpenedInvitation.open(inviteLink(code, isTest = true))
            waitForText("Du bist in eine Gruppe eingeladen")
            onNodeWithText("Anmelden und beitreten").performClick()
            waitForText("Leute: 2, Lager: 1")
            onNodeWithText("Sippe").performScrollTo().performClick()
            waitForText("Burgfest")
            waitUntil(timeoutMillis = 20_000) {
                ben.storage
                    .loadSyncedCamps()
                    .singleOrNull()
                    ?.role == GroupRole.VIEWER
            }
        }

        anna.app {
            openGroup()
            onNodeWithText("Ben$run").performScrollTo().performClick()
            onNode(hasText("Ändert alle Lager")).performClick()
            waitForText("Plant mit")
        }
        ben.app {
            waitUntil(timeoutMillis = 20_000) {
                ben.storage
                    .loadSyncedCamps()
                    .singleOrNull()
                    ?.role == GroupRole.PLANNER
            }
        }

        anna.app {
            waitForMenu()
            waitForText("Sippe")
            onNodeWithContentDescription("Mehr zu Burgfest").performClick()
            onNodeWithText("Löschen").performClick()
            waitForText("Die anderen werden gefragt")
            onNodeWithText("Löschen").performClick()
            waitUntil(timeoutMillis = 20_000) { anna.storage.loadProjects().none { it.name == "Burgfest" } }
        }
        ben.app {
            waitForText("„Burgfest“ ist nicht mehr in der Gruppe")
            onNodeWithText("Kopie behalten").performClick()
            waitUntil(timeoutMillis = 20_000) { ben.storage.loadSyncedCamps().isEmpty() }
            assertEquals(
                setOf("Burgfest", "Übungslager"),
                ben.storage
                    .loadProjects()
                    .map { it.name }
                    .toSet(),
            )
        }

        anna.app {
            openGroup()
            onNodeWithText("Ben$run").performScrollTo().performClick()
            onNodeWithText("Aus der Gruppe nehmen").performClick()
            waitForText("aus der Gruppe nehmen?")
            onNodeWithText("Aus der Gruppe nehmen").performClick()
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Ben$run").fetchSemanticsNodes().isEmpty() }
        }
    }
}
