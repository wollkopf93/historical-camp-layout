package de.voculupo.historicalcamplayout

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A pole of a seam: the loops of both sails hang over it, [across] the gap. */
data class SeamPole(
    val at: Vec2,
    val across: Vec2,
)

/**
 * Sun sails joined along a shared edge: the loops of both hang over poles in a small gap, and only the ends of the
 * seam are still guyed. Finds those edges (the ropes between the ends are hidden, the sails don't count as
 * overlapping) and snaps a dragged sail to a neighbour's edge.
 */
object SailJoins {
    /** Room for the poles between two joined sails. */
    const val GAP_METERS = 0.1f

    /** For the drawing only: loops differ from sail to sail, commonly about one every metre. */
    private const val POLE_SPACING = 1f
    private const val JOIN_MAX_EDGE_DISTANCE = 0.28f
    private const val JOIN_MIN_OVERLAP_FRACTION = 0.28f

    /** Edges of different lengths: how much of the shorter one has to lie on the longer one. */
    private const val JOIN_MIN_SHARED_FRACTION = 0.5f
    private const val JOIN_ROPE_REACH = 0.35f

    /** Within about 45 degrees of the seam. */
    private const val SEAM_END_COS = 0.7f

    private data class WorldEdge(
        val index: Int,
        val start: Vec2,
        val end: Vec2,
    )

    /**
     * Ropes that disappear because two sun sails share an edge (laced together instead of staked).
     * Derived from current geometry on every call, so moving a sail away restores its ropes automatically.
     */
    fun hiddenRopeIndices(
        project: PlannerProject,
        presets: List<TentPreset>,
    ): Map<String, Set<Int>> = hiddenRopeIndices(PlanChecker.buildGeometries(project, presets))

    internal fun hiddenRopeIndices(geometries: List<AssetGeometry>): Map<String, Set<Int>> {
        val sails = geometries.filter { GeometryEngine.isSunSailPreset(it.preset) }
        val hidden = mutableMapOf<String, MutableSet<Int>>()
        for (i in sails.indices) {
            for (j in i + 1 until sails.size) {
                val a = sails[i]
                val b = sails[j]
                joinedEdgePairs(a, b).forEach { (edgeA, edgeB) ->
                    hidden.getOrPut(a.asset.id) { mutableSetOf() } += ropeIndicesNearEdge(a.asset, a.preset, edgeA, b.outline.edge(edgeB))
                    hidden.getOrPut(b.asset.id) { mutableSetOf() } += ropeIndicesNearEdge(b.asset, b.preset, edgeB, a.outline.edge(edgeA))
                }
            }
        }
        return hidden.filterValues { it.isNotEmpty() }
    }

    fun areJoinedByEdge(
        a: PlacedAsset,
        presetA: TentPreset,
        b: PlacedAsset,
        presetB: TentPreset,
    ): Boolean = joinedEdgePairs(a, presetA, b, presetB).isNotEmpty()

    internal fun joinedEdgePairs(
        a: AssetGeometry,
        b: AssetGeometry,
    ): List<Pair<Int, Int>> {
        // Cheap reject first: joined edges lie within the join tolerance of each other.
        if (Polygons.boxDistance(a.bodyAabb, b.bodyAabb) > JOIN_MAX_EDGE_DISTANCE) return emptyList()
        return joinedEdgePairs(a.asset, a.preset, b.asset, b.preset)
    }

    /** Position that lines [movingAsset] up edge-to-edge with [targetAsset], or null if no edge pair is close enough. */
    fun snapToNeighbor(
        movingAsset: PlacedAsset,
        movingPreset: TentPreset,
        targetAsset: PlacedAsset,
        targetPreset: TentPreset,
        snapDistanceMeters: Float = 0.45f,
    ): Vec2? {
        if (!GeometryEngine.isSunSailPreset(movingPreset) || !GeometryEngine.isSunSailPreset(targetPreset)) return null
        val movingEdges = worldEdges(movingAsset, movingPreset) ?: return null
        val targetEdges = worldEdges(targetAsset, targetPreset) ?: return null
        return movingEdges
            .flatMap { moving -> targetEdges.mapNotNull { target -> edgeSnapCandidate(movingAsset, moving, target, snapDistanceMeters) } }
            .minByOrNull { it.first }
            ?.second
    }

    /** Index pairs (edge of a, edge of b) where the two sun sails touch along a shared edge. */
    private fun joinedEdgePairs(
        a: PlacedAsset,
        presetA: TentPreset,
        b: PlacedAsset,
        presetB: TentPreset,
    ): List<Pair<Int, Int>> {
        val aEdges = worldEdges(a, presetA) ?: return emptyList()
        val bEdges = worldEdges(b, presetB) ?: return emptyList()
        return aEdges.flatMap { edgeA ->
            bEdges
                .filter { edgeB ->
                    areEdgesJoined(edgeA, edgeB, JOIN_MAX_EDGE_DISTANCE, JOIN_MIN_OVERLAP_FRACTION) ||
                        liesAlong(edgeA, edgeB)
                }.map { edgeB -> edgeA.index to edgeB.index }
        }
    }

    /** The outline's edges in world space; null for outlines too small to have edges. */
    private fun worldEdges(
        asset: PlacedAsset,
        preset: TentPreset,
    ): List<WorldEdge>? {
        val local = GeometryEngine.localOutlinePoints(preset)
        if (local.size < 3) return null
        return local.indices.map { i ->
            WorldEdge(i, GeometryEngine.worldPoint(asset, local[i]), GeometryEngine.worldPoint(asset, local[(i + 1) % local.size]))
        }
    }

    /** (how far the sail moves, where it ends up) for snapping [movingEdge] onto [targetEdge], or null. */
    private fun edgeSnapCandidate(
        movingAsset: PlacedAsset,
        movingEdge: WorldEdge,
        targetEdge: WorldEdge,
        snapDistanceMeters: Float,
    ): Pair<Float, Vec2>? {
        if (!areEdgesParallel(movingEdge, targetEdge)) return null
        // Only edges that are already close may snap; otherwise any sail would jump onto any other sail's edge.
        if (edgeDistance(movingEdge, targetEdge) > snapDistanceMeters) return null
        val translateA = Vec2(targetEdge.end.x - movingEdge.start.x, targetEdge.end.y - movingEdge.start.y)
        val translateB = Vec2(targetEdge.start.x - movingEdge.end.x, targetEdge.start.y - movingEdge.end.y)
        val t = Vec2((translateA.x + translateB.x) / 2f, (translateA.y + translateB.y) / 2f)
        val movedEdge =
            movingEdge.copy(
                start = Vec2(movingEdge.start.x + t.x, movingEdge.start.y + t.y),
                end = Vec2(movingEdge.end.x + t.x, movingEdge.end.y + t.y),
            )
        if (!areEdgesJoined(movedEdge, targetEdge, snapDistanceMeters, 0.55f)) return null
        val away = awayFrom(targetEdge, Vec2(movingAsset.position.x + t.x, movingAsset.position.y + t.y))
        // Prefer the snap that moves the sail least.
        return sqrt(t.x * t.x + t.y * t.y) to
            Vec2(movingAsset.position.x + t.x + away.x * GAP_METERS, movingAsset.position.y + t.y + away.y * GAP_METERS)
    }

    /** Unit vector across [edge], to the side [point] is on. */
    private fun awayFrom(
        edge: WorldEdge,
        point: Vec2,
    ): Vec2 {
        val axis = Polygons.normalize(Vec2(edge.end.x - edge.start.x, edge.end.y - edge.start.y))
        val side = (point.y - edge.start.y) * axis.x - (point.x - edge.start.x) * axis.y
        return if (side < 0f) Vec2(axis.y, -axis.x) else Vec2(-axis.y, axis.x)
    }

    private fun areEdgesParallel(
        a: WorldEdge,
        b: WorldEdge,
    ): Boolean {
        val aDir = Polygons.normalize(Vec2(a.end.x - a.start.x, a.end.y - a.start.y))
        val bDir = Polygons.normalize(Vec2(b.end.x - b.start.x, b.end.y - b.start.y))
        return abs(aDir.x * bDir.x + aDir.y * bDir.y) > 0.94f
    }

    private fun areEdgesJoined(
        a: WorldEdge,
        b: WorldEdge,
        maxEdgeDistance: Float,
        minOverlapFraction: Float,
    ): Boolean {
        if (edgeDistance(a, b) > maxEdgeDistance) return false
        val midpoint = Vec2((a.start.x + a.end.x) / 2f, (a.start.y + a.end.y) / 2f)
        if (Polygons.pointToSegmentDistance(midpoint, b.start, b.end) > maxEdgeDistance * 1.6f) return false
        return edgeOverlapFraction(a, b) >= minOverlapFraction
    }

    /** A short edge laced onto a part of a longer one. */
    private fun liesAlong(
        a: WorldEdge,
        b: WorldEdge,
    ): Boolean {
        val (short, long) = if (GeometryEngine.distance(a.start, a.end) <= GeometryEngine.distance(b.start, b.end)) a to b else b to a
        val axis = Polygons.normalize(Vec2(long.end.x - long.start.x, long.end.y - long.start.y))

        fun offLine(p: Vec2) = abs((p.x - long.start.x) * axis.y - (p.y - long.start.y) * axis.x)
        // Outlines run the same way round, so touching edges point against each other; cloth on top of cloth does not count.
        val against = (short.end.x - short.start.x) * axis.x + (short.end.y - short.start.y) * axis.y < 0f
        return against && offLine(short.start) <= JOIN_MAX_EDGE_DISTANCE && offLine(short.end) <= JOIN_MAX_EDGE_DISTANCE &&
            edgeOverlapFraction(short, long) >= JOIN_MIN_SHARED_FRACTION
    }

    /** The poles in the seams between joined [sails] (other assets are ignored). */
    internal fun poles(
        assets: List<PlacedAsset>,
        presetsById: Map<String, TentPreset>,
    ): List<SeamPole> {
        val sails =
            assets.mapNotNull { a -> presetsById[a.presetId]?.takeIf(GeometryEngine::isSunSailPreset)?.let { a to it } }
        if (sails.size < 2) return emptyList()
        return sails.indices.flatMap { i ->
            (i + 1 until sails.size).flatMap { j ->
                val (a, presetA) = sails[i]
                val (b, presetB) = sails[j]
                val outlineA = GeometryEngine.assetWorldOutline(a, presetA)
                val outlineB = GeometryEngine.assetWorldOutline(b, presetB)
                if (Polygons.boxDistance(Polygons.boundsOf(outlineA), Polygons.boundsOf(outlineB)) > JOIN_MAX_EDGE_DISTANCE) {
                    emptyList()
                } else {
                    joinedEdgePairs(a, presetA, b, presetB).flatMap { (ea, eb) -> polesBetween(outlineA.edge(ea), outlineB.edge(eb)) }
                }
            }
        }
    }

    private fun polesBetween(
        a: Pair<Vec2, Vec2>,
        b: Pair<Vec2, Vec2>,
    ): List<SeamPole> {
        val axis = Polygons.normalize(Vec2(a.second.x - a.first.x, a.second.y - a.first.y))

        fun along(p: Vec2) = (p.x - a.first.x) * axis.x + (p.y - a.first.y) * axis.y

        fun off(p: Vec2) = (p.y - a.first.y) * axis.x - (p.x - a.first.x) * axis.y
        val from = max(0f, min(along(b.first), along(b.second)))
        val to = min(along(a.second), max(along(b.first), along(b.second)))
        if (to <= from) return emptyList()
        val middle = (off(b.first) + off(b.second)) / 4f
        val across = Vec2(-axis.y, axis.x)
        val steps = ceil((to - from) / POLE_SPACING - 0.01f).toInt().coerceAtLeast(1)
        return (0..steps).map { i ->
            val t = from + (to - from) * i / steps
            SeamPole(Vec2(a.first.x + axis.x * t + across.x * middle, a.first.y + axis.y * t + across.y * middle), across)
        }
    }

    /** A corner rope that leads away along the seam, past the end of the neighbour's edge [other]: it stays. */
    private fun guysSeamEnd(
        asset: PlacedAsset,
        rope: AssetRope,
        other: Pair<Vec2, Vec2>,
    ): Boolean {
        val out = GeometryEngine.degToRad(asset.rotationDeg + rope.outwardAngleDeg)
        val direction = Vec2(cos(out).toFloat(), sin(out).toFloat())
        val axis = Polygons.normalize(Vec2(other.second.x - other.first.x, other.second.y - other.first.y))
        if (abs(direction.x * axis.x + direction.y * axis.y) < SEAM_END_COS) return false
        val anchor = GeometryEngine.worldPoint(asset, Vec2(rope.localX, rope.localY))
        val peg = Vec2(anchor.x + direction.x * rope.lengthMeters, anchor.y + direction.y * rope.lengthMeters)
        val length = GeometryEngine.distance(other.first, other.second)

        fun along(p: Vec2) = (p.x - other.first.x) * axis.x + (p.y - other.first.y) * axis.y
        // A corner in the middle of the neighbour's edge is no end of the seam: its rope would run under the cloth.
        return along(anchor) !in JOIN_ROPE_REACH..(length - JOIN_ROPE_REACH) && along(peg) !in 0f..length
    }

    /** Joined edges run opposite ways (both outlines go round the same way): compare start to end. */
    private fun edgeDistance(
        a: WorldEdge,
        b: WorldEdge,
    ): Float = (GeometryEngine.distance(a.start, b.end) + GeometryEngine.distance(a.end, b.start)) / 2f

    private fun edgeOverlapFraction(
        a: WorldEdge,
        b: WorldEdge,
    ): Float {
        val axis = Polygons.normalize(Vec2(b.end.x - b.start.x, b.end.y - b.start.y))

        fun project(
            p: Vec2,
            q: Vec2,
        ): Pair<Float, Float> {
            val pp = p.x * axis.x + p.y * axis.y
            val pq = q.x * axis.x + q.y * axis.y
            return min(pp, pq) to max(pp, pq)
        }
        val aProj = project(a.start, a.end)
        val bProj = project(b.start, b.end)
        val overlap = (min(aProj.second, bProj.second) - max(aProj.first, bProj.first)).coerceAtLeast(0f)
        val minLength = min(aProj.second - aProj.first, bProj.second - bProj.first).coerceAtLeast(0.001f)
        return (overlap / minLength).coerceIn(0f, 1f)
    }

    private fun List<Vec2>.edge(i: Int) = this[i] to this[(i + 1) % size]

    /** Ropes anchored on (within 18 cm of) the outline edge [edgeIndex], where the neighbour's edge [other] covers it. */
    private fun ropeIndicesNearEdge(
        asset: PlacedAsset,
        preset: TentPreset,
        edgeIndex: Int,
        other: Pair<Vec2, Vec2>,
    ): Set<Int> {
        if (asset.ropes.isEmpty()) return emptySet()
        val local = GeometryEngine.localOutlinePoints(preset)
        if (local.size < 2) return emptySet()
        val start = GeometryEngine.worldPoint(asset, local[edgeIndex])
        val end = GeometryEngine.worldPoint(asset, local[(edgeIndex + 1) % local.size])
        val edge = Vec2(end.x - start.x, end.y - start.y)
        val edgeLength = sqrt(edge.x * edge.x + edge.y * edge.y).coerceAtLeast(0.001f)
        return asset.ropes.indices.filterTo(mutableSetOf()) { idx ->
            val rope = asset.ropes[idx]
            val anchor = GeometryEngine.worldPoint(asset, Vec2(rope.localX, rope.localY))
            val distanceToLine = abs((anchor.x - start.x) * edge.y - (anchor.y - start.y) * edge.x) / edgeLength
            if (distanceToLine > 0.18f) return@filterTo false
            val projection = ((anchor.x - start.x) * edge.x + (anchor.y - start.y) * edge.y) / (edgeLength * edgeLength)
            projection in -0.1f..1.1f && Polygons.pointToSegmentDistance(anchor, other.first, other.second) <= JOIN_ROPE_REACH &&
                !guysSeamEnd(asset, rope, other)
        }
    }
}
