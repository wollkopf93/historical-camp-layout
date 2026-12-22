package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OnboardingUiTest {
    private val locale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    // The default locale is JVM-wide; later test classes resolve strings with it.
    @AfterTest
    fun restoreLocale() = Locale.setDefault(locale)

    @Test
    fun firstStart_introThenStartCard_andSizeIsTaken() {
        val storage = InMemoryStorage().apply { seenHints = emptySet() }
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val vm = PlannerViewModel(storage)
            setContent { App(viewModel = vm) }
            onNodeWithText("Plan your camp before you stand on the field").assertIsDisplayed()
            onNodeWithText("Plan your first camp").performClick()
            onNodeWithText("No tents yet").assertIsDisplayed()
            onNodeWithText("Width (m)").performTextReplacement("40")
            onNodeWithText("Depth (m)").performTextReplacement("")
            waitForIdle()
            assertEquals(Parcel(40f, 15f), vm.uiState.value.project.parcel)
            onNodeWithText("Add a tent").performClick()
            onNodeWithText("No tents yet").assertDoesNotExist()
        }
        assertFalse(PlannerViewModel(storage).uiState.value.showIntro, "the intro shows once")
    }

    @Test
    fun intro_showsTheExampleCampOnlyInAWideWindow() {
        fun intro(
            width: Int,
            height: Int,
            check: DesktopComposeUiTest.() -> Unit,
        ) = runDesktopComposeUiTest(width = width, height = height) {
            val vm = PlannerViewModel(InMemoryStorage().apply { seenHints = emptySet() })
            setContent { App(viewModel = vm) }
            check()
        }
        // The smallest wide window: the button stays in view, the text above it scrolls.
        listOf(1440 to 780, 840 to 500).forEach { (width, height) ->
            intro(width, height) {
                onNodeWithText("Plan your first camp").assertIsDisplayed()
                onNodeWithText("Welcome to Lagerplaner").assertDoesNotExist()
            }
        }
        intro(420, 800) {
            onNodeWithText("Welcome to Lagerplaner").assertIsDisplayed()
            onNodeWithText("Get started").assertIsDisplayed()
        }
    }

    @Test
    fun emptyOverview_leadsToANamedCampWithTheStartCard() {
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val vm = PlannerViewModel(InMemoryStorage())
            setContent { App(viewModel = vm) }
            onNodeWithContentDescription("Back to my camps").performClick()
            onNodeWithText("No camp yet").assertIsDisplayed()
            onNodeWithText("New camp").performClick()
            onNode(hasSetTextAction() and hasText("Name")).performTextInput("Autumn")
            onNodeWithText("Create").performClick()
            onNodeWithText("No tents yet").assertIsDisplayed()
            // The details dialog renames the camp; the start card must not write the old name back.
            vm.camps.saveDetails(
                vm.uiState.value.project
                    .copy(name = "Winter"),
            )
            onNode(hasSetTextAction() and hasText("Winter")).assertIsDisplayed()
        }
    }

    @Test
    fun anOutdatedPlanDoesNotOverwriteWhatIsBeingTyped() {
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val vm = PlannerViewModel(InMemoryStorage().apply { seenHints = setOf(OnboardingHint.INTRO) })
            setContent { App(viewModel = vm) }
            onNodeWithText("Project name").performTextReplacement("Ronneburg")
            onNodeWithText("Width (m)").performTextReplacement("40")
            // On phones the state arrives a few keystrokes late.
            vm.editStart(widthMeters = 4f)
            waitForIdle()
            onNode(hasSetTextAction() and hasText("40")).assertIsDisplayed()
            onNodeWithText("Project name").performTextReplacement("Ronneburg 2027")
            vm.editStart(name = "Ronn")
            waitForIdle()
            onNode(hasSetTextAction() and hasText("Ronneburg 2027")).assertIsDisplayed()
        }
    }

    @Test
    fun theFocusedNameFollowsAnImportAndARename() {
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val storage = InMemoryStorage().apply { seenHints = setOf(OnboardingHint.INTRO) }
            val vm = PlannerViewModel(storage)
            setContent { App(viewModel = vm) }
            onNodeWithText("Project name").performTextReplacement("Ronneburg")
            storage.importResult = Result.success(PlannerProject(name = "Imported", parcel = Parcel(33f, 22f)))
            vm.camps.importFile()
            waitForIdle()
            onNode(hasSetTextAction() and hasText("Imported")).assertIsDisplayed()
            onNode(hasSetTextAction() and hasText("33")).assertIsDisplayed()

            onNodeWithText("Project name").performTextReplacement("Typed")
            onNodeWithText("Typed ▾").performClick()
            onNodeWithText("Edit details").performClick()
            onNode(hasSetTextAction() and hasText("Name")).performTextReplacement("Renamed")
            onNodeWithText("Save").performClick()
            waitForIdle()
            onNode(hasSetTextAction() and hasText("Renamed")).assertIsDisplayed()
        }
    }

    @Test
    fun everyAutoSetupStepStartsAtTheTop() {
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val vm = PlannerViewModel(InMemoryStorage().apply { seenHints = setOf(OnboardingHint.INTRO) })
            setContent { App(viewModel = vm) }
            onNodeWithText("Auto setup camp").performClick()
            onNodeWithText("Next").performClick()
            onAllNodesWithText("Sun sail 3x3 (lean-to)").onLast().performScrollTo()
            onNodeWithText("Next").performClick()
            // The tent list behind the dialog has the same names.
            onAllNodesWithText("Saxon tent 2x4").onLast().assertIsDisplayed()
        }
    }

    @Test
    fun firstWarning_explainsColoursOnce() {
        val storage = InMemoryStorage().apply { seenHints = setOf(OnboardingHint.INTRO) }
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val vm =
                PlannerViewModel(storage).apply {
                    placePresetAt("round_4", Vec2(5f, 5f))
                    placePresetAt("round_4", Vec2(6f, 5f))
                }
            setContent { App(viewModel = vm) }
            onNodeWithText("Red = error, yellow = hint").assertIsDisplayed()
            onNodeWithText("Got it").performClick()
            onNodeWithText("Red = error, yellow = hint").assertDoesNotExist()
        }
        assertTrue(OnboardingHint.WARNING_LEGEND in storage.seenHints)
    }

    @Test
    fun resetBringsTheStartCardBack() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.dismissStartCard()
        vm.resetProject()
        assertFalse(vm.uiState.value.startCardDismissed)
    }
}
