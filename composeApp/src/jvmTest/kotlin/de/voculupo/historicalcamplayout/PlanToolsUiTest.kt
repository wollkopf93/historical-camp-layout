package de.voculupo.historicalcamplayout

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.app.CompactLayout
import de.voculupo.historicalcamplayout.app.ShellActions
import de.voculupo.historicalcamplayout.app.planInsets
import de.voculupo.historicalcamplayout.app.showStartCard
import de.voculupo.historicalcamplayout.features.planner.canvas.PLANNER_CANVAS_TAG
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.canvas.centeredParcelOriginPx
import de.voculupo.historicalcamplayout.features.planner.canvas.parcelSizePx
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.ZoneOps
import de.voculupo.historicalcamplayout.features.planner.state.makeSiteRectangle
import de.voculupo.historicalcamplayout.features.planner.state.startSiteShape
import de.voculupo.historicalcamplayout.features.planner.state.zoomIn
import de.voculupo.historicalcamplayout.features.planner.state.zoomOut
import kotlinx.coroutines.runBlocking
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.apply_area
import lagerplaner.composeapp.generated.resources.issue_collision
import lagerplaner.composeapp.generated.resources.outline_free
import lagerplaner.composeapp.generated.resources.status_warning_one
import lagerplaner.composeapp.generated.resources.status_warnings
import lagerplaner.composeapp.generated.resources.width_m
import lagerplaner.composeapp.generated.resources.zoom_out
import lagerplaner.composeapp.generated.resources.zoom_reset
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Zones, picking several tents, arrow keys and the other tools on the plan, driven through the real app. */
@OptIn(ExperimentalTestApi::class)
class PlanToolsUiTest {
    private fun runApp(
        storage: InMemoryStorage = InMemoryStorage(),
        setup: PlannerViewModel.() -> Unit = {},
        test: DesktopComposeUiTest.(PlannerViewModel) -> Unit,
    ) = runDesktopComposeUiTest(width = 1600, height = 1000) {
        val vm = PlannerViewModel(storage).apply { dismissStartCard() }.apply(setup)
        setContent { App(viewModel = vm) }
        waitForIdle()
        test(vm)
    }

    private fun DesktopComposeUiTest.px(
        vm: PlannerViewModel,
        meters: Vec2,
    ): Offset {
        val bounds = onNodeWithTag(PLANNER_CANVAS_TAG).fetchSemanticsNode().boundsInRoot
        val project = vm.uiState.value.project
        val (left, right) = planInsets(1600.dp, tentsOpen = true)
        val origin = centeredParcelOriginPx(Size(bounds.width, bounds.height), parcelSizePx(project))
        return origin + Offset((left - right).value / 2f, 0f) + Offset(meters.x, meters.y) * project.pixelsPerMeter
    }

    private fun DesktopComposeUiTest.drag(
        vm: PlannerViewModel,
        from: Vec2,
        to: Vec2,
        release: Boolean = true,
    ) {
        val a = px(vm, from)
        val b = px(vm, to)
        onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput {
            down(a)
            (1..10).forEach { moveTo(a + (b - a) * (it / 10f)) }
            if (release) up()
        }
        mainClock.advanceTimeBy(500)
        waitForIdle()
    }

    private fun DesktopComposeUiTest.tap(
        vm: PlannerViewModel,
        at: Vec2,
    ) {
        val p = px(vm, at)
        onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput {
            down(p)
            up()
        }
        mainClock.advanceTimeBy(500)
        waitForIdle()
    }

    private val PlannerViewModel.tents get() = uiState.value.project.assets
    private val PlannerViewModel.zones get() = uiState.value.project.blockZones

    private fun assertNear(
        expected: Vec2,
        actual: Vec2,
        tolerance: Float = 0.06f,
    ) = assertTrue(GeometryEngine.distance(expected, actual) < tolerance, "expected $expected, was $actual")

    @Test
    fun aZone_isDrawnMovedResizedAndDeletedOnItsOwn() =
        runApp(setup = { addBlockZone(Vec2(18f, 10f), Vec2(20f, 12f)) }) { vm ->
            vm.setTool(PlannerToolMode.BlockZone)
            waitForIdle()
            drag(vm, Vec2(3f, 3f), Vec2(7f, 6f))
            assertEquals(2, vm.zones.size)
            assertNear(Vec2(3f, 3f), vm.zones[1].points[0])
            assertNear(Vec2(7f, 6f), vm.zones[1].points[2])
            assertEquals(vm.zones[1], vm.uiState.value.selectedZone, "a new zone is selected, to be named")

            drag(vm, Vec2(5f, 4.5f), Vec2(8f, 6.5f))
            assertNear(Vec2(6f, 5f), vm.zones[1].points[0], 0.1f)
            drag(vm, Vec2(10f, 8f), Vec2(12f, 9f))
            assertNear(Vec2(6f, 5f), vm.zones[1].points[0], 0.1f)
            assertNear(Vec2(12f, 9f), vm.zones[1].points[2], 0.1f)

            vm.undo()
            assertNear(Vec2(10f, 8f), vm.zones[1].points[2], 0.1f)
            tap(vm, Vec2(19f, 11f))
            assertEquals(vm.zones[0], vm.uiState.value.selectedZone)
            onRoot().performKeyInput { pressKey(Key.Backspace) }
            waitForIdle()
            assertNear(Vec2(6f, 5f), vm.zones.single().points[0], 0.1f)
        }

    @Test
    fun aFreeFormZone_getsAndLosesCorners() =
        runApp(setup = { addBlockZone(Vec2(4f, 4f), Vec2(12f, 10f)) }) { vm ->
            onNodeWithText(runBlocking { getString(Res.string.outline_free) }).performClick()
            waitForIdle()
            drag(vm, Vec2(4f, 4f), Vec2(6f, 5f))
            assertNear(Vec2(6f, 5f), vm.zones.single().points[0], 0.1f)
            assertNear(Vec2(12f, 4f), vm.zones.single().points[1], 0.01f)
            // The middle of the bottom side becomes a corner of its own.
            drag(vm, Vec2(8f, 10f), Vec2(8f, 13f))
            assertEquals(
                5,
                vm.zones
                    .single()
                    .points.size,
            )
            assertNear(Vec2(8f, 13f), vm.zones.single().points[3], 0.1f)
            drag(vm, Vec2(8f, 13f), Vec2(8f, 10f))
            assertEquals(
                4,
                vm.zones
                    .single()
                    .points.size,
            )
            vm.undo()
            assertEquals(
                5,
                vm.zones
                    .single()
                    .points.size,
            )
        }

    @Test
    fun theSite_isShapedOnThePlan_andStaysUnderTheFinger() =
        runApp(setup = {
            // Small, so that no panel lies over its corners.
            updateParcel(14f, 10f)
            placePresetAt("round_4", Vec2(7f, 6f))
        }) { vm ->
            vm.startSiteShape()
            waitForIdle()
            val ppm = vm.uiState.value.project.pixelsPerMeter
            val origin = px(vm, Vec2(0f, 0f))
            drag(vm, Vec2(0f, 0f), Vec2(3f, -2f))
            val site = vm.uiState.value.project.parcel
            assertNear(Vec2(14f, 12f), Vec2(site.widthMeters, site.heightMeters), 0.1f)
            assertNear(Vec2(3f, 0f), site.corners[0], 0.1f)
            assertNear(Vec2(7f, 8f), vm.tents.single().position, 0.1f)
            // Dragged by where it is on the screen: the plan has not jumped.
            val canvas = onNodeWithTag(PLANNER_CANVAS_TAG)
            canvas.performTouchInput {
                val corner = origin + Offset(3f, -2f) * ppm
                down(corner)
                (1..10).forEach { moveTo(corner + Offset(0f, 3f * ppm * it / 10f)) }
                up()
            }
            waitForIdle()
            assertEquals(4, vm.uiState.value.project.parcel.corners.size)
            assertNear(Vec2(7f, 6f), vm.tents.single().position, 0.1f)
            vm.undo()
            vm.undo()
            assertEquals(Parcel(14f, 10f), vm.uiState.value.project.parcel)
            assertNear(Vec2(7f, 6f), vm.tents.single().position, 0.001f)
            vm.redo()
            vm.makeSiteRectangle()
            assertTrue(vm.uiState.value.project.parcel.isRectangle)
        }

    @Test
    fun severalTents_byTapsAndByFrame() =
        runApp(setup = {
            listOf(4f, 10f, 16f).forEach { placePresetAt("round_3x3", Vec2(it, 5f)) }
            setSelection(emptySet())
        }) { vm ->
            val (a, b, c) = vm.tents.map { it.id }
            vm.setTool(PlannerToolMode.MultiSelect)
            waitForIdle()
            tap(vm, Vec2(16f, 5f))
            drag(vm, Vec2(1f, 1f), Vec2(10f, 9f))
            assertEquals(setOf(a, b, c), vm.uiState.value.selectedAssetIds)
            tap(vm, Vec2(10f, 5f))
            assertEquals(setOf(a, c), vm.uiState.value.selectedAssetIds)
            assertEquals(PlannerToolMode.MultiSelect, vm.uiState.value.currentTool)

            onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.A) } }
            assertEquals(setOf(a, b, c), vm.uiState.value.selectedAssetIds)
        }

    @Test
    fun arrowKeys_moveByTheGridOrFinely_asOneUndoStepEach() =
        runApp(setup = { placePresetAt("round_4", Vec2(10f, 8f)) }) { vm ->
            onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            assertNear(Vec2(10.5f, 8f), vm.tents.single().position, 0.001f)
            onRoot().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.DirectionUp) } }
            assertNear(Vec2(10.5f, 7.9f), vm.tents.single().position, 0.001f)
            assertNull(vm.uiState.value.dragHints)
            vm.undo()
            assertNear(Vec2(10.5f, 8f), vm.tents.single().position, 0.001f)
        }

    @Test
    fun touchingThePlan_takesTheFocusFromTheNameField() =
        runApp(setup = { placePresetAt("round_4", Vec2(10f, 8f)) }) { vm ->
            onNode(hasSetTextAction() and hasText("Ritterzelt rund 4 m")).performClick()
            waitForIdle()
            tap(vm, Vec2(10f, 8f))
            onRoot().performKeyInput { pressKey(Key.Backspace) }
            waitForIdle()
            assertTrue(vm.tents.isEmpty(), "Backspace deletes the tent, as on a Mac")
        }

    @Test
    fun aDraggedTent_showsItsGapAndSettlesOnTheGuideLine() =
        runApp(setup = {
            placePresetAt("round_4", Vec2(5f, 5f))
            // Off the grid of the other one.
            placePresetAt("round_4", Vec2(12f, 10f))
            nudgeSelection(Vec2(0f, 0.2f))
            finishNudge()
        }) { vm ->
            drag(vm, Vec2(12f, 10.2f), Vec2(12f, 5.1f), release = false)
            val hints = assertNotNull(vm.uiState.value.dragHints)
            assertEquals(5f, hints.guideY)
            assertEquals(3f, hints.gaps.single().meters, 0.1f)
            onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput { up() }
            waitForIdle()
            assertNear(Vec2(12f, 5f), vm.tents[1].position, 0.001f)
            assertNull(vm.uiState.value.dragHints)
        }

    @Test
    fun showWholeSite_fitsItBesideThePanels() =
        runApp(setup = { setZoomLive(150f) }) { vm ->
            vm.setZoomLive(150f)
            waitForIdle()
            onNodeWithContentDescription(runBlocking { getString(Res.string.zoom_reset) }).performClick()
            waitForIdle()
            val (left, right) = planInsets(1600.dp, tentsOpen = true)
            val width = parcelSizePx(vm.uiState.value.project).width
            assertTrue(width in 600f..(1600f - left.value - right.value), "site is $width px wide")
        }

    @Test
    fun zoomingOut_endsALittleAfterTheWholeSite() =
        runApp { vm ->
            vm.fitPlan()
            waitForIdle()
            val fitting = vm.uiState.value.project.pixelsPerMeter
            repeat(40) { vm.zoomOut() }
            waitForIdle()
            val farthest = vm.uiState.value.project.pixelsPerMeter
            assertTrue(farthest in fitting * 0.6f..fitting * 0.7f, "$fitting -> $farthest")
            onNodeWithContentDescription(runBlocking { getString(Res.string.zoom_out) }).assertIsNotEnabled()
            vm.zoomIn()
            assertTrue(vm.uiState.value.project.pixelsPerMeter > farthest)
        }

    @Test
    fun siteSize_saysWhatIsWrong_insteadOfDoingNothing() =
        runApp(setup = { setProjectName("Burgfest") }) {
            onNodeWithText("Burgfest ▾").performClick()
            waitForIdle()
            val apply = onNodeWithText(runBlocking { getString(Res.string.apply_area) })
            apply.assertIsEnabled()
            onNode(hasSetTextAction() and hasText(runBlocking { getString(Res.string.width_m) })).performTextReplacement("0")
            waitForIdle()
            apply.assertIsNotEnabled()
            onNodeWithText("Mehr als 0,5 und höchstens 500 m").assertExists()
        }

    @Test
    fun theThemeChoice_isKept() {
        val storage = InMemoryStorage()
        PlannerViewModel(storage).setDarkTheme(true)
        assertEquals(true, PlannerViewModel(storage).uiState.value.darkTheme)
    }

    @Test
    fun onPhones_aWarningSelectsItsTents() =
        runDesktopComposeUiTest(width = 411, height = 915) {
            val vm =
                PlannerViewModel(InMemoryStorage()).apply {
                    placePresetAt("round_4", Vec2(8f, 8f))
                    placePresetAt("round_4", Vec2(9f, 8f))
                    setSelection(emptySet())
                }
            setContent {
                MaterialTheme {
                    val state by vm.uiState.collectAsState()
                    CompactLayout(state, vm, remember { PresetDrag() }, ShellActions({}, {}, {}, {}, {}))
                }
            }
            waitForIdle()
            onNodeWithText(runBlocking { getString(Res.string.status_warning_one) }).performClick()
            waitForIdle()
            val text =
                runBlocking { getString(Res.string.issue_collision, "Ritterzelt rund 4 m", "Ritterzelt rund 4 m") }
            onNodeWithText(text).performClick()
            waitForIdle()
            assertEquals(2, vm.uiState.value.selectedAssetIds.size)
            assertEquals(0, onAllNodes(hasText(text)).fetchSemanticsNodes().size, "the list is out of the way")
        }

    @Test
    fun onPhones_everyWarningCanBeReached() =
        runDesktopComposeUiTest(width = 411, height = 915) {
            val vm =
                PlannerViewModel(InMemoryStorage()).apply {
                    // Five tents on one spot: ten pairs.
                    repeat(5) { placePresetAt("round_4", Vec2(8f + it * 0.1f, 8f)) }
                    setSelection(emptySet())
                }
            assertEquals(10, vm.uiState.value.warnings.size)
            setContent {
                MaterialTheme {
                    val state by vm.uiState.collectAsState()
                    CompactLayout(state, vm, remember { PresetDrag() }, ShellActions({}, {}, {}, {}, {}))
                }
            }
            waitForIdle()
            onNodeWithText(runBlocking { getString(Res.string.status_warnings, 10) }).performClick()
            waitForIdle()
            val text = runBlocking { getString(Res.string.issue_collision, "Ritterzelt rund 4 m", "Ritterzelt rund 4 m") }
            onAllNodes(hasText(text)).assertCountEquals(10)
            onAllNodes(hasText(text))[9].performScrollTo().assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(2, vm.uiState.value.selectedAssetIds.size)
        }

    @Test
    fun selectingAnotherZoneOrTent_dropsTheFirst() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.addBlockZone(Vec2(1f, 1f), Vec2(3f, 3f))
        assertEquals(4, ZoneOps.corners(assertNotNull(vm.uiState.value.selectedZone)).size)
        vm.placePresetAt("round_4", Vec2(10f, 8f))
        assertNull(vm.uiState.value.selectedZone)
        vm.setSelection(emptySet())
        assertNull(vm.uiState.value.selectedZone)
    }

    @Test
    fun drawingOnTheEmptySite_keepsTheStartCardAway() {
        val vm = PlannerViewModel(InMemoryStorage())
        assertTrue(vm.uiState.value.showStartCard)
        vm.addBlockZone(Vec2(1f, 1f), Vec2(3f, 3f))
        assertFalse(vm.uiState.value.showStartCard)
    }
}
