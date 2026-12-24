package de.voculupo.historicalcamplayout.features.planner.canvas

import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.HeightRange
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.defaultPresets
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
    fun aHugeSite_staysQuick() {
        val assets = (0 until 60).map { tent("$it", Vec2(20f + it % 10 * 40f, 20f + it / 10 * 60f), it * 30f) }
        val steps = campPaths(PlannerProject(parcel = Parcel(500f, 500f), assets = assets), presets)
        assertTrue(steps.size in 100..60_000, "${steps.size} spots")
    }
}
