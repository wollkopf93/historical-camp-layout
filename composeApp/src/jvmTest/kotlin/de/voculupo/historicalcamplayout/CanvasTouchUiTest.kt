package de.voculupo.historicalcamplayout

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.app.planInsets
import de.voculupo.historicalcamplayout.features.planner.canvas.PLANNER_CANVAS_TAG
import de.voculupo.historicalcamplayout.features.planner.canvas.centeredParcelOriginPx
import de.voculupo.historicalcamplayout.features.planner.canvas.parcelSizePx
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Finger gestures on the map (phones and tablets): moving, panning and pinching must only change what
 * the user aimed at. Each test is a regression for a bug seen on a real device.
 */
@OptIn(ExperimentalTestApi::class)
class CanvasTouchUiTest {
    private val smallCamp =
        AutoSetupRequest(Parcel(30f, 20f), List(4) { "round_3x3" }, emptyList(), VisitorSide.BOTTOM)

    private fun runApp(
        setup: PlannerViewModel.() -> Unit = {},
        test: DesktopComposeUiTest.(PlannerViewModel) -> Unit,
    ) = runDesktopComposeUiTest(width = 1600, height = 1000) {
        val vm = PlannerViewModel(InMemoryStorage()).apply(setup)
        setContent { App(viewModel = vm) }
        waitForIdle()
        test(vm)
    }

    /** Canvas-local pixel position of a point in parcel meters (map not panned). */
    private fun DesktopComposeUiTest.canvasPx(
        vm: PlannerViewModel,
        meters: Vec2,
    ): Offset {
        val bounds = onNodeWithTag(PLANNER_CANVAS_TAG).fetchSemanticsNode().boundsInRoot
        val project = vm.uiState.value.project
        // The desktop layout centres the plan between the tent list and the properties.
        val shift = planInsets(1600.dp, tentsOpen = true).let { (l, r) -> Offset(with(density) { (l - r).toPx() / 2f }, 0f) }
        val origin = centeredParcelOriginPx(Size(bounds.width, bounds.height), parcelSizePx(project)) + shift
        return origin + Offset(meters.x * project.pixelsPerMeter, meters.y * project.pixelsPerMeter)
    }

    /** One finger down, moved in small steps through [path], then lifted. */
    private fun DesktopComposeUiTest.fingerDrag(path: List<Offset>) {
        onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput {
            down(path.first())
            path.zipWithNext().forEach { (a, b) -> (1..10).forEach { moveTo(a + (b - a) * (it / 10f)) } }
            up()
        }
        mainClock.advanceTimeBy(500)
        waitForIdle()
    }

    private fun PlannerViewModel.positions() =
        uiState.value.project.assets
            .associate { it.id to it.position }

    /** A parcel point at least [clear] m from every tent, so a drag there starts on empty grass. */
    private fun PlannerViewModel.emptySpot(clear: Float = 4f): Vec2 {
        val parcel = uiState.value.project.parcel
        val spots =
            (1 until parcel.widthMeters.toInt()).flatMap { x ->
                (1 until parcel.heightMeters.toInt()).map { y -> Vec2(x.toFloat(), y.toFloat()) }
            }
        return assertNotNull(
            spots.firstOrNull { s -> positions().values.all { GeometryEngine.distance(it, s) > clear } },
            "no empty spot",
        )
    }

    @Test
    fun afterAutoSetup_smallFingerNudge_doesNotJumpOrAddWarnings() =
        runApp(setup = {
            autoSetup(smallCamp)
            setZoomLive(25f)
        }) { vm ->
            val tent =
                vm.uiState.value.project.assets
                    .first()
            val before = vm.positions()
            val warningsBefore = vm.uiState.value.warnings
            val start = canvasPx(vm, tent.position)
            // Out 1 m and back 0.9 m: a real 10 cm nudge, past the touch slop.
            fingerDrag(listOf(start, start + Offset(25f, 0f), start + Offset(2.5f, 0f)))

            assertEquals(before, vm.positions(), "a 10 cm nudge keeps every tent on its exact spot")
            assertEquals(warningsBefore, vm.uiState.value.warnings)
        }

    @Test
    fun panningTheMap_withTentsSelected_movesNoTentAndAddsNoUndoStep() =
        runApp(setup = {
            autoSetup(smallCamp)
            setZoomLive(25f)
        }) { vm ->
            vm.setSelection(vm.positions().keys)
            waitForIdle()
            val before = vm.positions()
            val canUndoBefore = vm.uiState.value.canUndo
            val projectBefore = vm.uiState.value.project
            val start = canvasPx(vm, vm.emptySpot())
            fingerDrag(listOf(start, start + Offset(150f, 80f)))

            assertEquals(before, vm.positions(), "a pan only moves the view")
            assertEquals(canUndoBefore, vm.uiState.value.canUndo)
            assertEquals(projectBefore, vm.uiState.value.project)
        }

    @Test
    fun dragStartingJustBesideAnUnselectedTent_pansInsteadOfMovingIt() =
        runApp(setup = {
            placePresetAt("round_4", Vec2(10f, 8f))
            setSelection(emptySet())
        }) { vm ->
            val asset =
                vm.uiState.value.project.assets
                    .single()
            val preset =
                vm.uiState.value.presets
                    .first { it.id == asset.presetId }
            val body = GeometryEngine.assetBodyAabb(asset, preset)
            val start = canvasPx(vm, Vec2(body.right + 0.3f, asset.position.y))
            fingerDrag(listOf(start, start + Offset(200f, 0f)))

            assertEquals(
                Vec2(10f, 8f),
                vm.uiState.value.project.assets
                    .single()
                    .position,
            )
        }

    @Test
    fun fingerDragOnATent_movesItOnTheGrid() =
        runApp(setup = { placePresetAt("round_4", Vec2(10f, 8f)) }) { vm ->
            val ppm = vm.uiState.value.project.pixelsPerMeter
            val start = canvasPx(vm, Vec2(10f, 8f))
            fingerDrag(listOf(start, start + Offset(3f * ppm, 0f)))

            assertEquals(
                Vec2(13f, 8f),
                vm.uiState.value.project.assets
                    .single()
                    .position,
            )
        }

    @Test
    fun zoomedOut_dragOnTheMiddleOfTheSelectedTent_movesTheTentNotARope() =
        runApp(setup = {
            placePresetAt("saxon_2x4", Vec2(10f, 8f))
            setZoomLive(20f)
        }) { vm ->
            fun tent() =
                vm.uiState.value.project.assets
                    .single()
            vm.setSelection(setOf(tent().id))
            waitForIdle()
            val before = tent()
            val start = canvasPx(vm, before.position)
            fingerDrag(listOf(start, start + Offset(60f, 0f)))

            assertEquals(Vec2(13f, 8f), tent().position)
            assertEquals(before.ropes, tent().ropes)
        }

    @Test
    fun dragAcrossAnUnselectedTent_pansInsteadOfMovingIt() =
        runApp(setup = {
            placePresetAt("round_4", Vec2(10f, 8f))
            setSelection(emptySet())
        }) { vm ->
            val start = canvasPx(vm, Vec2(10f, 8f))
            fingerDrag(listOf(start, start + Offset(200f, 0f)))

            assertEquals(Vec2(10f, 8f), vm.positions().values.single())
            assertEquals(emptySet(), vm.uiState.value.selectedAssetIds)
        }

    /** The drag begins before it is clear that the tap is no double tap. */
    @Test
    fun tapAndDragRightAway_movesTheTent() =
        runApp(setup = {
            placePresetAt("round_4", Vec2(10f, 8f))
            setSelection(emptySet())
        }) { vm ->
            val start = canvasPx(vm, Vec2(10f, 8f))
            val ppm = vm.uiState.value.project.pixelsPerMeter
            onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput {
                down(start)
                up()
                advanceEventTime(120)
                down(start)
                (1..10).forEach { moveTo(start + Offset(3f * ppm * it / 10f, 0f)) }
                up()
            }
            mainClock.advanceTimeBy(500)
            waitForIdle()

            assertEquals(Vec2(13f, 8f), vm.positions().values.single())
            assertEquals(vm.positions().keys, vm.uiState.value.selectedAssetIds)
            assertEquals(null, vm.uiState.value.selectedRopeIndex)
        }

    @Test
    fun aGroup_isDraggedByAnyOfItsTents() =
        runApp(setup = {
            placePresetAt("round_4", Vec2(6f, 8f))
            placePresetAt("round_4", Vec2(14f, 8f))
            selectAll()
            groupSelection()
            val first =
                uiState.value.project.assets
                    .first()
            setSelection(setOf(first.id))
        }) { vm ->
            val start = canvasPx(vm, Vec2(14f, 8f))
            fingerDrag(listOf(start, start + Offset(0f, 2f * vm.uiState.value.project.pixelsPerMeter)))
            assertEquals(listOf(Vec2(6f, 10f), Vec2(14f, 10f)), vm.positions().values.toList())
        }

    /** The first finger lands on the selected tent and moves before the second one is down. */
    @Test
    fun pinchThatBeginsAsADrag_putsTheTentBack() =
        runApp(setup = { placePresetAt("round_4", Vec2(10f, 8f)) }) { vm ->
            val before = vm.uiState.value
            val c = canvasPx(vm, Vec2(10f, 8f))
            onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput {
                down(0, c)
                (1..5).forEach { moveTo(0, c - Offset(it * 20f, 0f)) }
                down(1, c + Offset(60f, 0f))
                (1..10).forEach {
                    updatePointerTo(0, c - Offset(100f + it * 10f, 0f))
                    updatePointerTo(1, c + Offset(60f + it * 10f, 0f))
                    move()
                }
                up(1)
                // The finger left over goes on.
                (1..5).forEach { moveTo(0, c - Offset(200f, it * 20f)) }
                up(0)
            }
            mainClock.advanceTimeBy(500)
            waitForIdle()

            val after = vm.uiState.value
            assertTrue(after.project.pixelsPerMeter > before.project.pixelsPerMeter, "it zooms")
            assertEquals(before.project.assets, after.project.assets)
            assertEquals(before.selectedAssetIds, after.selectedAssetIds)
            assertEquals(before.canUndo, after.canUndo)
        }

    @Test
    fun twoFingersOnTheSelectedTent_twistingTurnsIt() =
        runApp(setup = { placePresetAt("round_4", Vec2(10f, 8f)) }) { vm ->
            val c = canvasPx(vm, Vec2(10f, 8f))
            onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput {
                fun arm(step: Int) = (step * 0.1f).let { Offset(kotlin.math.cos(it), kotlin.math.sin(it)) * 80f }
                down(0, c - arm(0))
                down(1, c + arm(0))
                (1..10).forEach {
                    updatePointerTo(0, c - arm(it))
                    updatePointerTo(1, c + arm(it))
                    move()
                }
                up(0)
                up(1)
            }
            waitForIdle()
            val tent =
                vm.uiState.value.project.assets
                    .single()
            assertTrue(tent.rotationDeg in 30f..60f, "turned to ${tent.rotationDeg}")
            assertEquals(Vec2(10f, 8f), tent.position)
        }

    @Test
    fun aRope_isTappedFromCloseByOnly_andDraggedOnceItIsSelected() =
        runApp(setup = {
            placePresetAt("round_4", Vec2(10f, 8f))
            setZoomLive(100f)
        }) { vm ->
            fun tent() =
                vm.uiState.value.project.assets
                    .single()

            fun peg() = GeometryEngine.ropeSegments(tent())[0].end

            fun tap(at: Offset) {
                fingerDrag(listOf(at, at))
            }
            val before = tent()
            val peg = canvasPx(vm, peg())
            val out = canvasPx(vm, peg()) - canvasPx(vm, tent().position)
            val away = out / out.getDistance()
            fingerDrag(listOf(peg, peg + away * 60f))
            assertEquals(before, tent(), "not selected yet: the map moves")
            fingerDrag(listOf(peg + away * 60f, peg))
            tap(peg + away * 50f)
            assertEquals(null, vm.uiState.value.selectedRopeIndex)

            vm.setSelection(setOf(before.id))
            waitForIdle()
            tap(peg)
            assertEquals(0, vm.uiState.value.selectedRopeIndex)
            fingerDrag(listOf(peg, peg + away * 60f))
            assertTrue(tent().ropes[0].lengthMeters > before.ropes[0].lengthMeters)
        }

    @Test
    fun endingTheMeasurementRemovesItsLine() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.setTool(PlannerToolMode.Measure)
        vm.onMeasureTap(Vec2(1f, 1f))
        vm.onMeasureTap(Vec2(5f, 5f))
        vm.setTool(PlannerToolMode.Select)
        assertEquals(null to null, vm.uiState.value.measurementStart to vm.uiState.value.measurementEnd)
    }

    @Test
    fun pinchOut_zoomsInWithinLimits_andMovesNothing() =
        runApp(setup = { placePresetAt("round_4", Vec2(4f, 4f)) }) { vm ->
            val before = vm.positions()
            val ppmBefore = vm.uiState.value.project.pixelsPerMeter
            val c = canvasPx(vm, Vec2(12f, 10f)) // well clear of the tent
            onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput {
                pinch(c - Offset(40f, 0f), c - Offset(250f, 0f), c + Offset(40f, 0f), c + Offset(250f, 0f), durationMillis = 400)
            }
            waitForIdle()

            val ppm = vm.uiState.value.project.pixelsPerMeter
            assertTrue(ppm > ppmBefore && ppm <= 180f, "zoom $ppmBefore -> $ppm")
            assertEquals(before, vm.positions())
        }
}
