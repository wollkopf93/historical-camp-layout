package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import java.util.Locale
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OnboardingUiTest {
    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @Test
    fun firstStart_introThenStartCard_andSizeIsTaken() {
        val storage = InMemoryStorage().apply { seenHints = emptySet() }
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val vm = PlannerViewModel(storage)
            setContent { App(viewModel = vm) }
            onNodeWithText("Welcome to Lagerplaner").assertIsDisplayed()
            onNodeWithText("Get started").performClick()
            onNodeWithText("No camp yet?").assertIsDisplayed()
            onNodeWithText("Width (m)").performTextReplacement("40")
            onNodeWithText("Depth (m)").performTextReplacement("")
            waitForIdle()
            assertEquals(Parcel(40f, 15f), vm.uiState.value.project.parcel)
            onNodeWithText("Add a tent").performClick()
            onNodeWithText("No camp yet?").assertDoesNotExist()
        }
        assertFalse(PlannerViewModel(storage).uiState.value.showIntro, "the intro shows once")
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
