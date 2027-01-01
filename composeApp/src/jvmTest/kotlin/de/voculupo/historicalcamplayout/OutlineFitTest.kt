package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.finishSiteShape
import de.voculupo.historicalcamplayout.features.planner.state.shapeSiteLive
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** On a site that is no rectangle tents stay within its lines, as they do on a rectangle. */
class OutlineFitTest {
    /** 30 x 30 m without the lower right corner. */
    private val slanted = listOf(Vec2(0f, 0f), Vec2(30f, 0f), Vec2(30f, 10f), Vec2(10f, 30f), Vec2(0f, 30f))

    /** 30 x 30 m with a notch from above, 10 m wide and 20 m deep. */
    private val notched =
        listOf(Vec2(0f, 0f), Vec2(10f, 0f), Vec2(10f, 20f), Vec2(20f, 20f), Vec2(20f, 0f), Vec2(30f, 0f), Vec2(30f, 30f), Vec2(0f, 30f))

    private fun tent(
        id: String,
        x: Float,
        y: Float,
    ) = PlacedAsset(id = id, presetId = "round_3x3", position = Vec2(x, y), showRopes = false)

    private fun planner(
        corners: List<Vec2> = emptyList(),
        vararg assets: PlacedAsset,
    ) = PlannerViewModel(
        InMemoryStorage().apply { saved = PlannerProject(parcel = Parcel(30f, 30f, corners), assets = assets.toList()) },
    )

    private val PlannerViewModel.places get() =
        uiState.value.project.assets
            .map { it.position }

    private fun PlannerViewModel.assertAllInside() =
        uiState.value.let { state ->
            assertTrue(state.warnings.none { it.isError }, "$places ${state.warnings}")
        }

    private fun square(
        x: Float,
        y: Float,
        half: Float,
    ) = listOf(Vec2(x - half, y - half), Vec2(x + half, y - half), Vec2(x + half, y + half), Vec2(x - half, y + half))

    @Test
    fun theWayInside_isTheShortest() {
        // A rough search over all places around must not find a shorter one.
        val random = Random(7)
        listOf(slanted, notched).forEach { site ->
            repeat(40) {
                val body = square(random.nextFloat() * 30f, random.nextFloat() * 30f, 0.5f + random.nextFloat() * 2f)
                val shift = assertNotNull(OutlineFit.shiftInside(site, listOf(body)))

                fun fits(
                    x: Float,
                    y: Float,
                ) = Polygons.covers(site, body.map { Vec2(it.x + x, it.y + y) })
                assertTrue(fits(shift.x, shift.y))
                val steps = -40..40
                val places = steps.flatMap { x -> steps.map { y -> Vec2(x * 0.25f, y * 0.25f) } }
                val shortest = places.filter { fits(it.x, it.y) }.minOf { hypot(it.x, it.y) }
                assertTrue(hypot(shift.x, shift.y) <= shortest + 0.03f, "$body: $shift, but $shortest is enough")
            }
        }
        assertNull(OutlineFit.shiftInside(notched, listOf(square(15f, 15f, 14f))), "no room at all")
    }

    @Test
    fun aTent_isPlacedMovedAndTurnedWithinTheLines() {
        val vm = planner(slanted)
        vm.placePresetAt("geteld_5x3", Vec2(26f, 26f))
        assertEquals(1, vm.places.size)
        vm.assertAllInside()
        repeat(12) {
            vm.rotateSelected(15f)
            vm.assertAllInside()
        }
        vm.dragSelection(Vec2(6f, 9f))
        vm.assertAllInside()
        vm.finishInteractionWithGridSnap()
        vm.assertAllInside()
        vm.nudgeSelection(Vec2(3f, 3f))
        vm.finishNudge()
        vm.assertAllInside()
        vm.duplicateSelection("(copy)")
        assertTrue(
            vm.uiState.value.warnings
                .none { it.kind == IssueKind.OUTSIDE_PARCEL },
        )
    }

    @Test
    fun aDrag_crossesANotch() {
        val vm = planner(notched, tent("a", 5f, 5f))
        vm.setSelection(setOf("a"))
        repeat(40) {
            vm.dragSelection(Vec2(0.5f, 0f))
            vm.assertAllInside()
        }
        vm.finishInteractionWithGridSnap()
        assertEquals(listOf(Vec2(25f, 5f)), vm.places)
    }

    @Test
    fun tentsMovedTogether_keepTheirPlacesAmongEachOther() {
        val vm = planner(slanted, tent("a", 5f, 5f), tent("b", 12f, 8f))
        vm.setSelection(setOf("a", "b"))
        repeat(10) { vm.dragSelection(Vec2(1.5f, 1.5f)) }
        vm.assertAllInside()
        vm.finishInteractionWithGridSnap()
        vm.assertAllInside()
        val (a, b) = vm.places
        assertEquals(7f, b.x - a.x, 0.001f)
        assertEquals(3f, b.y - a.y, 0.001f)
    }

    @Test
    fun newLines_bringTheTentsInside_asOneStep() {
        // Both outer tents belong to the same spot on the line; the second one has to look for another.
        val before = arrayOf(tent("in", 5f, 5f), tent("out", 26f, 26f), tent("half", 20f, 20f), tent("out2", 24f, 28f))
        val vm = planner(emptyList(), *before)
        vm.shapeSiteLive(slanted)
        vm.finishSiteShape()
        vm.assertAllInside()
        assertEquals(Vec2(5f, 5f), vm.places[0])
        vm.undo()
        assertEquals(before.map { it.position }, vm.places)
    }

    @Test
    fun openingACamp_movesNothing_butShowsTheError() {
        val vm = planner(slanted, tent("out", 26f, 26f))
        assertEquals(listOf(Vec2(26f, 26f)), vm.places)
        val issue =
            vm.uiState.value.warnings
                .single()
        assertEquals(IssueKind.OUTSIDE_PARCEL, issue.kind)
        assertTrue(issue.isError)
    }
}
