package de.voculupo.historicalcamplayout

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Sun sails laced together along a shared edge: finding those edges (their ropes are hidden, the sails
 * don't count as overlapping) and snapping a dragged sail onto a neighbour's edge.
 */
object SailJoins {
    private const val JOIN_MAX_EDGE_DISTANCE = 0.28f
    private const val JOIN_MIN_OVERLAP_FRACTION = 0.28f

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
                    hidden.getOrPut(a.asset.id) { mutableSetOf() } += ropeIndicesNearEdge(a.asset, a.preset, edgeA)
                    hidden.getOrPut(b.asset.id) { mutableSetOf() } += ropeIndicesNearEdge(b.asset, b.preset, edgeB)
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
                .filter { edgeB -> areEdgesJoined(edgeA, edgeB, JOIN_MAX_EDGE_DISTANCE, JOIN_MIN_OVERLAP_FRACTION) }
                .map { edgeB -> edgeA.index to edgeB.index }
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
        // Prefer the snap that moves the sail least.
        return sqrt(t.x * t.x + t.y * t.y) to Vec2(movingAsset.position.x + t.x, movingAsset.position.y + t.y)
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

    /** Ropes anchored on (within 18 cm of) the outline edge [edgeIndex]. */
    private fun ropeIndicesNearEdge(
        asset: PlacedAsset,
        preset: TentPreset,
        edgeIndex: Int,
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
            projection in -0.1f..1.1f
        }
    }
}
