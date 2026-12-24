package de.voculupo.historicalcamplayout

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.properties.mostUsed
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The auto setup on a phone's screen, step by step. */
@OptIn(ExperimentalTestApi::class)
class AutoSetupFlowUiTest {
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private fun setup(
        prepare: PlannerViewModel.() -> Unit = {},
        test: DesktopComposeUiTest.(PlannerViewModel) -> Unit,
    ) = runDesktopComposeUiTest(width = 411, height = 915) {
        val vm = PlannerViewModel(InMemoryStorage().apply { seenHints = setOf(OnboardingHint.INTRO) }).apply(prepare)
        setContent { App(viewModel = vm, isAndroid = true) }
        waitForIdle()
        onAllNodesWithText("Auto setup")[0].performClick()
        waitForIdle()
        test(vm)
    }

    private fun DesktopComposeUiTest.click(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.clickIcon(description: String) {
        onNodeWithContentDescription(description).performScrollTo().performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.await(text: String) =
        waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun DesktopComposeUiTest.awaitGone(text: String) =
        waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private fun PlannerViewModel.project() = uiState.value.project

    @Test
    fun fromNothingToACamp() =
        setup { vm ->
            onNodeWithText("Pick a tent").assertIsNotEnabled()
            clickIcon("Add Saxon tent 4×6 with porch")
            clickIcon("Add Saxon tent 4×6 with porch")
            clickIcon("Add Sun sail 6×6 flat")
            click("Next with 2 tents")
            click("Not known yet")
            await("Needed at least")
            click("See suggestions")
            // On the tightest site that is enough, tents may have to leave the ring; the text then says so.
            waitUntil(timeoutMillis = 30_000) {
                onAllNodesWithText("Everything fits", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            click("Apply")
            awaitGone("Apply")
            assertEquals(
                listOf("saxon_4x6", "saxon_4x6", "sun_sail_6x6_flat"),
                vm
                    .project()
                    .assets
                    .map { it.presetId }
                    .sorted(),
            )
        }

    @Test
    fun suggestionsStayInPlaceWhenOneIsChosen() =
        setup(prepare = {
            autoSetup(
                AutoSetupRequest(
                    Parcel(30f, 22f),
                    listOf("saxon_4x6", "round_5", "saxon_3x5", "round_4"),
                    listOf("sun_sail_6x6_flat"),
                    VisitorSide.BOTTOM,
                    // Fits badly, so it is shown beside the three best.
                    shape = RingShape.EDGE,
                ),
            )
        }) {
            click("Next with 4 tents")
            click("See suggestions")
            await("Suggestions for your site")

            fun places() =
                onAllNodes(hasText("Walkway", substring = true))
                    .fetchSemanticsNodes()
                    .map { n -> n.config[SemanticsProperties.Text].joinToString() to n.boundsInRoot.topLeft }
            val before = places()
            repeat(before.size.coerceAtMost(2)) { i ->
                onAllNodes(hasText("Walkway", substring = true))[i].performClick()
                waitForIdle()
                Thread.sleep(1500)
                waitForIdle()
                assertEquals(before, places())
            }
        }

    @Test
    fun aSeamOpensAndClosesAgain() =
        setup { vm ->
            repeat(2) { clickIcon("Add Sun sail 4×4 flat") }
            onNodeWithText("Combine sails").performScrollTo().performClick()
            waitForIdle()
            onNodeWithText("One area", substring = true).assertExists()
            clickIcon("Separate sails 1 and 2")
            onNodeWithText("All stand on their own").assertExists()
            clickIcon("Join sails 1 and 2")
            onNodeWithText("One area", substring = true).assertExists()
            clickIcon("Separate sails 1 and 2")
            click("Done")
            click("Next")
            click("See suggestions")
            await("Everything fits.")
            click("Apply")
            awaitGone("Apply")
            assertEquals(listOf(0), vm.project().autoSetup!!.sailCuts)
            assertEquals(true, vm.project().autoSetup!!.joinSails)
        }

    @Test
    fun whatWasUsedMostComesFirst() {
        fun camp(vararg presets: String) =
            PlannerProject(assets = presets.mapIndexed { i, id -> PlacedAsset("$i", id, position = Vec2(0f, 0f)) })
        assertEquals(
            listOf("round_4", "saxon_2x4", "round_5"),
            mostUsed(listOf(camp("round_4", "saxon_2x4", "saxon_2x4"), camp("round_4", "round_5"), camp("round_4"))),
        )
        assertEquals(emptyList(), mostUsed(emptyList()))
    }

    @Test
    fun theCardsStartWithWhatWasUsedMost() =
        setup(prepare = {
            repeat(3) { placePresetAt("a_tent_2x3_basic", Vec2(4f + 5f * it, 5f)) }
            placePresetAt("sun_sail_3x3_diamond", Vec2(12f, 11f))
            camps.saveOpen()
        }) {
            onNodeWithContentDescription("Add Wedge tent 2×3").assertExists()
            onNodeWithContentDescription("Add Sun sail 3×3 as a diamond").assertExists()
            // The usual ones fill up what is left.
            onNodeWithContentDescription("Add Saxon tent 4×6 with porch").assertExists()
            onNodeWithContentDescription("Add Wedge tent 3×4").assertDoesNotExist()
        }
}
