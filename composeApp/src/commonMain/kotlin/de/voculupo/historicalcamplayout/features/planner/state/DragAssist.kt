package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.DragHints
import de.voculupo.historicalcamplayout.Gap
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import kotlin.math.abs

/** What helps to place a tent exactly while it is moved: lines to align with and the gaps to its neighbours. */
internal object DragAssist {
    /** Closer than this to another tent's edge or centre counts as aligned; less than half the grid. */
    const val ALIGN_METERS = 0.2f
    private const val GAP_REACH_METERS = 8f
    private const val MAX_GAPS = 2
    private const val NEIGHBOURS_CHECKED = 4

    private class Body(
        val centre: Vec2,
        val outline: List<Vec2>,
    ) {
        val box = Polygons.boundsOf(outline)
    }

    fun hints(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
        movedIds: Set<String>,
    ): DragHints {
        val (moved, others) =
            project.assets
                .mapNotNull { asset -> presetsById[asset.presetId]?.let { asset to it } }
                .partition { (asset, _) -> asset.id in movedIds }
                .let { (a, b) ->
                    a.map { Body(it.first.position, GeometryEngine.assetWorldOutline(it.first, it.second)) } to
                        b.map { Body(it.first.position, GeometryEngine.assetWorldOutline(it.first, it.second)) }
                }
        if (moved.isEmpty()) return DragHints()
        val box = Polygons.boundsOf(moved.flatMap { it.outline })
        val centre = moved.singleOrNull()?.centre ?: Vec2(box.center.x, box.center.y)
        val x =
            nearestLine(
                centre.x to others.map { it.centre.x } + project.parcel.widthMeters / 2f,
                box.left to others.map { it.box.left },
                box.right to others.map { it.box.right },
            )
        val y =
            nearestLine(
                centre.y to others.map { it.centre.y } + project.parcel.heightMeters / 2f,
                box.top to others.map { it.box.top },
                box.bottom to others.map { it.box.bottom },
            )
        val gaps =
            others
                .sortedBy { Polygons.boxDistance(box, it.box) }
                .take(NEIGHBOURS_CHECKED)
                .mapNotNull { other -> gapTo(moved, other) }
                .filter { it.meters <= GAP_REACH_METERS }
                .sortedBy { it.meters }
                .take(MAX_GAPS)
        return DragHints(x?.first, y?.first, x?.second ?: 0f, y?.second ?: 0f, gaps)
    }

    /** The line closest to one of the moved values, and how far to go to it; null when none is near. */
    private fun nearestLine(vararg candidates: Pair<Float, List<Float>>): Pair<Float, Float>? =
        candidates
            .flatMap { (value, lines) -> lines.map { it to it - value } }
            .filter { (_, shift) -> abs(shift) <= ALIGN_METERS }
            .minByOrNull { (_, shift) -> abs(shift) }

    /** Cloth to cloth; null when one stands on or under the other (a tent below a sail). */
    private fun gapTo(
        moved: List<Body>,
        other: Body,
    ): Gap? {
        val gaps = moved.map { Polygons.closestPoints(it.outline, other.outline) ?: return null }
        return gaps.map { (from, to) -> Gap(from, to) }.minByOrNull { it.meters }
    }
}
