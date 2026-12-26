package de.voculupo.historicalcamplayout.features.planner.canvas

import de.voculupo.historicalcamplayout.AssetRope
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.HeightRange
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.RopeSegment
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.defaultPresets
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CampPathsTest {
    private val presets = defaultPresets().associateBy { it.id }

    private fun tent(
        id: String,
        at: Vec2,
        turned: Float,
    ) = PlacedAsset(id, "round_4", position = at, rotationDeg = turned, heightRange = HeightRange(2f, 3f))

    @Test
    fun anEmptySite_hasNoPaths() = assertEquals(emptyList(), campPaths(PlannerProject(), presets))

    @Test
    fun aPathLeadsFromTheEntryToTheMiddle_aroundOtherTents() {
        // The entry looks right, straight at the other tent, which stands between it and the middle.
        val first = tent("a", Vec2(4f, 10f), 90f)
        val between = tent("b", Vec2(12f, 10f), 180f)
        val project = PlannerProject(parcel = Parcel(40f, 20f), assets = listOf(first, between))
        val steps = campPaths(project, presets)
        val (door, _) = GeometryEngine.entryWorld(first, presets.getValue("round_4"))!!
        assertTrue(steps.any { GeometryEngine.distance(it.at, door) < 1.5f })
        assertTrue(steps.any { GeometryEngine.distance(it.at, Vec2(20f, 10f)) < 0.5f })
        val inside = steps.count { GeometryEngine.distance(it.at, between.position) < 1.6f }
        assertEquals(0, inside, "nobody walks through the tent")
    }

    @Test
    fun pathsStayOnABentSite() {
        // A U, open at the top: the tent is in one arm, the fire in the other.
        val lines =
            listOf(
                Vec2(0f, 0f),
                Vec2(10f, 0f),
                Vec2(10f, 14f),
                Vec2(30f, 14f),
                Vec2(30f, 0f),
                Vec2(40f, 0f),
                Vec2(40f, 20f),
                Vec2(0f, 20f),
            )
        val fire = BlockZone("fire", listOf(Vec2(34f, 2f), Vec2(36f, 2f), Vec2(36f, 4f), Vec2(34f, 4f)), "Feuer", FreeAreaKind.FIRE)
        val camp =
            PlannerProject(parcel = Parcel(40f, 20f, lines), assets = listOf(tent("a", Vec2(5f, 4f), 180f)), blockZones = listOf(fire))

        fun inTheGap(project: PlannerProject) = campPaths(project, presets).count { it.at.x in 11f..29f && it.at.y in 0f..13f }
        assertTrue(inTheGap(camp.copy(parcel = Parcel(40f, 20f))) > 0, "straight across a rectangle")
        assertEquals(0, inTheGap(camp), "around on the site's own ground")
    }

    @Test
    fun pathsLeadToEveryFireAndTheLargestSail() {
        val fires =
            listOf(Vec2(6f, 15f), Vec2(30f, 15f)).mapIndexed { i, at ->
                val corners =
                    listOf(
                        Vec2(at.x - 1f, at.y - 1f),
                        Vec2(at.x + 1f, at.y - 1f),
                        Vec2(at.x + 1f, at.y + 1f),
                        Vec2(
                            at.x - 1f,
                            at.y + 1f,
                        ),
                    )
                BlockZone("fire-$i", corners, "Feuer", FreeAreaKind.FIRE)
            }
        val large = tent("large", Vec2(34f, 4f), 0f).copy(presetId = "sun_sail_6x6_flat")
        val small = tent("small", Vec2(3f, 3f), 0f).copy(presetId = "sun_sail_4x4_flat")
        val home = tent("home", Vec2(18f, 5f), 180f)
        val steps = campPaths(PlannerProject(parcel = Parcel(40f, 20f), assets = listOf(small, large, home), blockZones = fires), presets)

        fun reaches(at: Vec2) = steps.any { GeometryEngine.distance(it.at, at) < 0.5f }
        assertTrue(reaches(Vec2(6f, 15f)) && reaches(Vec2(30f, 15f)), "both fires")
        assertTrue(reaches(large.position), "the largest sail")
        assertFalse(reaches(small.position), "not the small one")
    }

    @Test
    fun visitorsHaveAPathInFromTheRoad_besideATentInTheirWay() {
        val parcel = Parcel(40f, 20f)
        VisitorSide.entries.forEach { side ->
            val (edge, road) =
                when (side) {
                    VisitorSide.TOP -> Vec2(20f, 0f) to Vec2(20f, -4f)
                    VisitorSide.RIGHT -> Vec2(40f, 10f) to Vec2(44f, 10f)
                    VisitorSide.BOTTOM -> Vec2(20f, 20f) to Vec2(20f, 24f)
                    VisitorSide.LEFT -> Vec2(0f, 10f) to Vec2(-4f, 10f)
                }
            val setup = AutoSetupRequest(parcel, emptyList(), emptyList(), side)
            val free = PlannerProject(parcel = parcel, assets = listOf(tent("a", Vec2(10f, 5f), 90f)), autoSetup = setup)

            fun reaches(
                project: PlannerProject,
                at: Vec2,
            ) = campPaths(project, presets).any { GeometryEngine.distance(it.at, at) < 1f }
            assertTrue(reaches(free, edge) && reaches(free, road), "$side")
            val sail = free.copy(assets = listOf(tent("s", edge, 0f).copy(presetId = "sun_sail_4x4_flat")))
            assertTrue(reaches(sail, edge) && reaches(sail, road), "under a sail: $side")
            // Its own entry looks into the camp.
            val blocked = free.copy(assets = listOf(tent("b", edge, side.ordinal * 90f + 180f)))
            assertFalse(reaches(blocked, edge), "a tent stands there: $side")
        }
        val byHand = campPaths(PlannerProject(parcel = parcel, assets = listOf(tent("a", Vec2(10f, 5f), 90f))), presets)
        assertTrue(byHand.any { it.at.y > parcel.heightMeters + 3f }, "without an auto setup they come from below")
    }

    @Test
    fun pathsLeadAroundClosedAreas_butUseLanes() {
        fun zone(
            kind: FreeAreaKind,
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
        ) = BlockZone("$kind", listOf(Vec2(left, top), Vec2(right, top), Vec2(right, bottom), Vec2(left, bottom)), "", kind)

        fun steps(vararg zones: BlockZone) =
            campPaths(
                PlannerProject(parcel = Parcel(40f, 20f), assets = listOf(tent("a", Vec2(4f, 10f), 90f)), blockZones = zones.toList()),
                presets,
            )
        // One between the tent and the middle, one where the visitors would come in.
        val tree = zone(FreeAreaKind.CUSTOM, 10f, 8f, 14f, 12f)
        val arena = zone(FreeAreaKind.ARENA, 17f, 16f, 23f, 20f)
        val around = steps(tree, arena)
        assertTrue(steps().any { it.at.x in 11f..13f && it.at.y in 9f..11f }, "straight through without them")
        assertTrue(around.none { it.at.x in 11f..13f && it.at.y in 9f..11f }, "not through the tree")
        assertTrue(around.none { it.at.x in 18f..22f && it.at.y in 17f..20f }, "not through the arena")

        fun onLane(at: Footfall) = at.at.x in 8f..18f && at.at.y in 11.8f..15f
        val lane = zone(FreeAreaKind.LANE, 6f, 12f, 20f, 15f)
        assertTrue(steps(lane).count(::onLane) > steps().count(::onLane) + 10, "along the lane")
    }

    private fun roped(
        id: String,
        presetId: String,
        at: Vec2,
        turned: Float = 0f,
    ) = PlacedAsset(
        id,
        presetId,
        position = at,
        rotationDeg = turned,
        ropes = PlannerDomainOps.defaultRopes(presets.getValue(presetId)),
    )

    private fun ropesOf(project: PlannerProject): List<RopeSegment> {
        val hidden = SailJoins.hiddenRopeIndices(project, presets.values.toList())
        return project.assets.flatMap { a -> GeometryEngine.visibleRopeSegments(a, hidden[a.id].orEmpty()).map { it.value } }
    }

    private fun assertClearOfRopes(
        project: PlannerProject,
        steps: List<Footfall>,
    ) {
        val ropes = ropesOf(project)
        val touching =
            steps.filter { step ->
                ropes.any { Polygons.pointToSegmentDistance(step.at, it.start, it.end) < step.radius * WORN_EDGE - 0.001f }
            }
        assertTrue(ropes.isNotEmpty() && touching.isEmpty(), "paths on ropes: $touching")
    }

    @Test
    fun pathsLeadUnderTheSail_betweenItsGuyRopes() {
        val sail = roped("sail", "sun_sail_6x6_flat", Vec2(15f, 13f))
        // Every entry looks at the sail, some straight at a rope of it.
        val tents =
            listOf(Vec2(15f, 2.5f) to 180f, Vec2(4f, 4f) to 135f, Vec2(4f, 13f) to 90f, Vec2(26f, 13f) to 270f, Vec2(26f, 19f) to 300f)
                .mapIndexed { i, (at, turned) -> roped("$i", "round_4", at, turned) }
        val project = PlannerProject(parcel = Parcel(30f, 24f), assets = tents + sail)
        val steps = campPaths(project, presets)
        assertClearOfRopes(project, steps)
        assertTrue(steps.any { GeometryEngine.distance(it.at, sail.position) < 0.5f }, "to the sail")
        tents.forEach { tent ->
            val (door, _) = GeometryEngine.entryWorld(tent, presets.getValue(tent.presetId))!!
            assertTrue(steps.any { GeometryEngine.distance(it.at, door) < 1.6f }, "from tent ${tent.id}")
        }
    }

    @Test
    fun everyTentHasAWayOut_besideItsOwnRopes() {
        presets.values.filterNot(GeometryEngine::isSunSailPreset).forEach { preset ->
            val home = roped("home", preset.id, Vec2(9f, 13f), 70f)
            val project = PlannerProject(parcel = Parcel(40f, 26f), assets = listOf(home))
            val steps = campPaths(project, presets)
            if (home.ropes.isNotEmpty()) assertClearOfRopes(project, steps)
            val (door, _) = GeometryEngine.entryWorld(home, preset)!!
            assertTrue(steps.any { GeometryEngine.distance(it.at, door) < 1.3f }, preset.id)
        }
    }

    @Test
    fun joinedSails_canBeCrossedWhereTheirRopesAreGone() {
        val sails = listOf(Vec2(12f, 10f), Vec2(18.1f, 10f)).mapIndexed { i, at -> roped("$i", "sun_sail_6x6_flat", at) }
        val project = PlannerProject(parcel = Parcel(34f, 20f), assets = sails + roped("home", "round_4", Vec2(29f, 10f), 270f))
        val steps = campPaths(project, presets)
        assertClearOfRopes(project, steps)
        assertTrue(steps.any { GeometryEngine.distance(it.at, Vec2(15.05f, 10f)) < 3f }, "across the seam")
    }

    @Test
    fun whereRopesCloseTheWay_thereIsNoPath() {
        // Ropes right across the site, between the tent and the visitors on one side and the fire on the other.
        val fence =
            PlacedAsset(
                "fence",
                "round_4",
                position = Vec2(10f, 10f),
                ropes = listOf(AssetRope(0f, 0f, 11f, 0f), AssetRope(0f, 0f, 11f, 180f)),
            )
        val home = tent("home", Vec2(5f, 15f), 90f)
        val fire = listOf(Vec2(4f, 3f), Vec2(6f, 3f), Vec2(6f, 5f), Vec2(4f, 5f))
        val project =
            PlannerProject(
                parcel = Parcel(20f, 20f),
                assets = listOf(fence, home),
                blockZones = listOf(BlockZone("fire", fire, "Feuer", FreeAreaKind.FIRE)),
            )
        val steps = campPaths(project, presets)
        assertTrue(steps.none { GeometryEngine.distance(it.at, home.position) < 4f }, "not from the tent")
        assertClearOfRopes(project, steps)
        val open = project.copy(assets = listOf(fence.copy(showRopes = false), home))
        assertTrue(campPaths(open, presets).any { GeometryEngine.distance(it.at, home.position) < 4f }, "without the ropes there is one")
    }

    @Test
    fun aHugeSite_staysQuick() {
        val assets = (0 until 60).map { tent("$it", Vec2(20f + it % 10 * 40f, 20f + it / 10 * 60f), it * 30f) }
        val steps = campPaths(PlannerProject(parcel = Parcel(500f, 500f), assets = assets), presets)
        assertTrue(steps.size in 100..60_000, "${steps.size} spots")
    }
}
