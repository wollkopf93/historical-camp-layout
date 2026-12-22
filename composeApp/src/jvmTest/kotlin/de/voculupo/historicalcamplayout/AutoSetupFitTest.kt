package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.canvas.hitAssetAtMeters
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayout
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayoutResult
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.properties.bestShapes
import kotlinx.coroutines.runBlocking
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.auto_setup_short
import lagerplaner.composeapp.generated.resources.next
import lagerplaner.composeapp.generated.resources.suggestions
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Auto setup on real sites: ropes inside, the fire's place, locked tents, suggestions; plus picking tents on the map. */
class AutoSetupFitTest {
    private val presets = defaultPresets()
    private val presetsById = presets.associateBy { it.id }
    private val camp =
        listOf("saxon_4x6", "round_5", "saxon_3x5", "saxon_3x5", "a_tent_3x4_frame", "round_4", "saxon_2x4", "a_tent_2x3_basic")
    private val sail = "sun_sail_6x6_flat"
    private val fire = FreeArea(FreeAreaKind.FIRE, "Feuer", 2f)

    private fun generate(
        req: AutoSetupRequest,
        kept: List<PlacedAsset> = emptyList(),
    ): AutoLayoutResult {
        var n = 0
        return AutoLayout.generate(req, presetsById, obstacleAssets = kept) { "$it${n++}" }
    }

    private fun issues(
        req: AutoSetupRequest,
        assets: List<PlacedAsset>,
    ) = PlanChecker.evaluate(PlannerProject(parcel = req.parcel, assets = assets), presets).issues.map { it.kind }

    private fun centre(zone: BlockZone) =
        Vec2(
            zone.points
                .map { it.x }
                .average()
                .toFloat(),
            zone.points
                .map { it.y }
                .average()
                .toFloat(),
        )

    @Test
    fun ropesStayInsideWhereThereIsRoom() {
        RingShape.entries.forEach { shape ->
            VisitorSide.entries.forEach { side ->
                val req = AutoSetupRequest(Parcel(45f, 45f), camp, listOf(sail), side, shape = shape)
                val r = generate(req)
                assertTrue(r.skipped.isEmpty() && r.ropesOutside == 0, "$shape $side: ${r.skipped}, ${r.ropesOutside} ropes outside")
                assertTrue(IssueKind.ROPE_OUTSIDE_PARCEL !in issues(req, r.assets), "$shape $side")
            }
        }
    }

    @Test
    fun aRopeOverTheEdgeIsReported_aBodyOverTheEdgeOnlyOnce() {
        val preset = presetsById.getValue("round_4")

        fun at(x: Float) =
            PlannerProject(
                parcel = Parcel(20f, 20f),
                assets = listOf(PlacedAsset("a", preset.id, position = Vec2(x, 10f), ropes = PlannerDomainOps.defaultRopes(preset))),
            )

        fun kinds(x: Float) = PlanChecker.evaluate(at(x), presets).issues.map { it.kind }
        assertEquals(emptyList(), kinds(10f))
        assertEquals(listOf(IssueKind.ROPE_OUTSIDE_PARCEL), kinds(2.5f))
        assertEquals(listOf(IssueKind.OUTSIDE_PARCEL), kinds(1f))
    }

    @Test
    fun noPresetPegsARopeInsideItsOwnTent() {
        presets.forEach { preset ->
            val asset = PlacedAsset("a", preset.id, position = Vec2(0f, 0f), ropes = PlannerDomainOps.defaultRopes(preset))
            val outline = GeometryEngine.assetWorldOutline(asset, preset)
            assertTrue(GeometryEngine.ropeSegments(asset).none { Polygons.pointInPolygon(it.end, outline) }, preset.id)
        }
    }

    @Test
    fun fireIsTheMiddleOfARingWithoutSail() {
        listOf(RingShape.HORSESHOE, RingShape.FULL_CIRCLE, RingShape.U_SHAPE).forEach { shape ->
            val r =
                generate(
                    AutoSetupRequest(
                        Parcel(45f, 45f),
                        camp.take(6),
                        emptyList(),
                        VisitorSide.BOTTOM,
                        shape = shape,
                        freeAreas = listOf(fire),
                    ),
                )
            assertTrue(r.skipped.isEmpty(), "$shape")
            assertTrue(GeometryEngine.distance(centre(r.zones.single()), r.blocks.first().anchor) < 0.1f, "$shape")
        }
    }

    @Test
    fun fireIsBetweenSailAndVisitors_andNoRopeCrossesIt() {
        val r =
            generate(
                AutoSetupRequest(
                    Parcel(45f, 45f),
                    camp,
                    listOf(sail),
                    VisitorSide.BOTTOM,
                    shape = RingShape.HORSESHOE,
                    freeAreas = listOf(fire),
                ),
            )
        val pit = r.zones.single()
        val centreSail = r.assets.first { it.presetId == sail }
        assertTrue(centre(pit).y > centreSail.position.y + 5f, "the fire is on the visitors' side of the sail")
        assertEquals(centreSail.position.x, centre(pit).x, 0.1f)
        r.assets.forEach { a ->
            assertTrue(
                GeometryEngine.ropeSegments(a).none { Polygons.lineIntersectsPolygon(it, pit.points) },
                "${a.presetId} rope over the fire",
            )
            assertTrue(
                Polygons.outlineDistance(GeometryEngine.assetWorldOutline(a, presetsById.getValue(a.presetId)), pit.points) >= 1.99f,
                a.presetId,
            )
        }
    }

    @Test
    fun ringsBendToALongNarrowParcel() {
        val req =
            AutoSetupRequest(Parcel(50f, 21f), camp.take(6), listOf("sun_sail_3x3_flat"), VisitorSide.BOTTOM, shape = RingShape.HORSESHOE)
        val r = generate(req)
        assertTrue(r.skipped.isEmpty() && r.walkwayMeters == req.spacing.tentToTent, "walkway ${r.walkwayMeters}, skipped ${r.skipped}")
        assertEquals(0, r.displaced, "all tents stand on the ring")
    }

    @Test
    fun lockedTentsStayAndCountTowardTheCamp() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.placePresetAt("round_4", Vec2(6f, 6f))
        vm.setSelectedLabel("Bens Zelt")
        vm.toggleLockSelected()
        val before =
            vm.uiState.value.project.assets
                .single()
        val req = AutoSetupRequest(Parcel(35f, 30f), listOf("round_4", "saxon_3x5"), emptyList(), VisitorSide.BOTTOM)
        // Twice: a second run must not add another round tent.
        repeat(2) { vm.autoSetup(req) }
        val assets = vm.uiState.value.project.assets
        assertEquals(before, assets.single { it.presetId == "round_4" })
        assertEquals(2, assets.size)
        assertTrue(issues(req, assets).isEmpty(), issues(req, assets).toString())
    }

    @Test
    fun aLockedSailIsTheCentreOfItsRing() {
        val preset = presetsById.getValue(sail)
        val locked = PlacedAsset("s", sail, position = Vec2(26f, 24f), ropes = PlannerDomainOps.defaultRopes(preset), isLocked = true)
        val req = AutoSetupRequest(Parcel(50f, 50f), camp.take(4), listOf(sail), VisitorSide.BOTTOM, shape = RingShape.HORSESHOE)
        val r = generate(req, listOf(locked))
        assertEquals(listOf(locked), r.kept)
        assertTrue(r.assets.none { it.presetId == sail }, "the locked sail is the sail that was asked for")
        assertEquals(4, r.assets.size)
        assertEquals(0, r.displaced)
        assertTrue(issues(req, r.kept + r.assets).isEmpty(), issues(req, r.kept + r.assets).toString())
    }

    @Test
    fun namesSurviveANewSetup() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.placePresetAt("round_4", Vec2(6f, 6f))
        vm.setSelectedLabel("Küche")
        vm.autoSetup(AutoSetupRequest(Parcel(35f, 30f), listOf("saxon_3x5", "round_4"), emptyList(), VisitorSide.BOTTOM))
        val assets = vm.uiState.value.project.assets
        assertEquals("Küche", assets.single { it.presetId == "round_4" }.label)
        assertTrue(assets.single { it.presetId == "saxon_3x5" }.label != "Küche")
    }

    @Test
    fun aTapPicksTheTentUnderIt_elseTheNearest() {
        val a = PlacedAsset("A", "round_4", position = Vec2(5f, 5f))
        val b = PlacedAsset("B", "round_4", position = Vec2(10.5f, 5f))
        val state = PlannerUiState(project = PlannerProject(assets = listOf(a, b), pixelsPerMeter = 32f))

        fun hit(
            x: Float,
            y: Float = 5f,
        ) = hitAssetAtMeters(Vec2(x, y), state, 36f * 2.625f)?.id
        assertEquals("A", hit(6.8f))
        assertEquals("A", hit(7.4f))
        assertEquals("B", hit(8.1f))
        assertNull(hit(5f, 15f))
    }

    @Test
    fun suggestionsPutTheBestFittingShapesFirst() {
        fun draft(
            skipped: Int = 0,
            walkway: Float = 1.5f,
            displaced: Int = 0,
            ropes: Int = 0,
        ) = AutoLayoutResult(
            listOf(PlacedAsset("a", "round_4", position = Vec2(0f, 0f))),
            emptyList(),
            List(skipped) { "x" },
            walkway,
            emptyList(),
            displaced = displaced,
            ropesOutside = ropes,
        )
        val best =
            bestShapes(
                mapOf(
                    RingShape.HORSESHOE to draft(skipped = 1),
                    RingShape.FULL_CIRCLE to draft(displaced = 3),
                    RingShape.HALF_CIRCLE to draft(walkway = 0.5f),
                    RingShape.U_SHAPE to draft(ropes = 2),
                    RingShape.EDGE to draft(),
                ),
            )
        assertEquals(listOf(RingShape.EDGE, RingShape.FULL_CIRCLE, RingShape.HALF_CIRCLE), best.map { it.first })
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun suggestionsShowInTheLastStep() =
        runDesktopComposeUiTest(width = 1600, height = 1000) {
            fun text(res: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(res) }
            val vm = PlannerViewModel(InMemoryStorage()).apply { dismissStartCard() }
            vm.autoSetup(AutoSetupRequest(Parcel(30f, 22f), camp, listOf(sail), VisitorSide.BOTTOM, freeAreas = listOf(fire)))
            setContent { App(viewModel = vm) }
            waitForIdle()
            onNodeWithText(text(Res.string.auto_setup_short)).performClick()
            repeat(3) {
                waitForIdle()
                onNodeWithText(text(Res.string.next)).performClick()
            }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(text(Res.string.suggestions)).fetchSemanticsNodes().isNotEmpty() }
            waitForIdle()
            System.getenv("SHOT_DIR")?.let { dir ->
                javax.imageio.ImageIO.write(captureToAwt(), "png", java.io.File(dir, "suggestions.png"))
            }
        }

    @OptIn(ExperimentalTestApi::class)
    private fun androidx.compose.ui.test.DesktopComposeUiTest.captureToAwt() = captureToImage().toAwtImage()
}
