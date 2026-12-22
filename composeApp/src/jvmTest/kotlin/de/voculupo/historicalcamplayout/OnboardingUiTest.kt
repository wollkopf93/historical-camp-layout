package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
            onNodeWithText("Welcome to Lagerplaner").assertIsDisplayed()
            onNodeWithText("Get started").performClick()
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
    fun intro_usesTwoColumnsOnlyInAWideWindow() {
        fun tops(width: Int): Pair<Dp, Dp> {
            var tops = 0.dp to 0.dp
            runDesktopComposeUiTest(width = width, height = 800) {
                val vm = PlannerViewModel(InMemoryStorage().apply { seenHints = emptySet() })
                setContent { App(viewModel = vm) }
                onNodeWithText("Get started").assertIsDisplayed()
                tops =
                    onNodeWithText("Place tents to scale").getUnclippedBoundsInRoot().top to
                    onNodeWithText("Set up a camp automatically").getUnclippedBoundsInRoot().top
            }
            return tops
        }
        val (wideFirst, wideSecond) = tops(1280)
        assertEquals(wideFirst, wideSecond, "side by side on the desktop")
        val (narrowFirst, narrowSecond) = tops(420)
        assertTrue(narrowSecond > narrowFirst, "below each other on the phone")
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
            vm.saveCampDetails(
                vm.uiState.value.project
                    .copy(name = "Winter"),
            )
            onNode(hasSetTextAction() and hasText("Winter")).assertIsDisplayed()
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
