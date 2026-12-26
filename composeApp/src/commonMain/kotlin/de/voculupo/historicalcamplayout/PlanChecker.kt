package de.voculupo.historicalcamplayout

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.max
import kotlin.math.min

/** What [PlanChecker.evaluate] found; the UI words it in the app language. */
enum class IssueKind {
    OUTSIDE_PARCEL,
    SAIL_OVERLAP,
    COLLISION,
    ROPE_COLLISION,
    ENTRY_BLOCKED,
    NARROW_WALKWAY,
    IN_NO_GO_ZONE,

    /** Farther from the nearest sun sail than [SpacingRules.tentToSailMax]. */
    TOO_FAR_FROM_SAIL,

    /** Closer to a path (lane) than the spacing rules allow. */
    NEAR_PATH,

    /** Closer to a fire pit than [SpacingRules.fireToTent]. */
    NEAR_FIRE,

    /** The body stands inside, but a guy rope is pegged beyond the parcel edge. */
    ROPE_OUTSIDE_PARCEL,
}

/**
 * One problem between the assets in [assetIds]. For walkway, sail and path issues [walkwayMeters] is the
 * wanted gap (for [IssueKind.TOO_FAR_FROM_SAIL] the allowed maximum) and [gapMeters] the measured one.
 */
data class CollisionIssue(
    val kind: IssueKind,
    val assetIds: List<String>,
    val walkwayMeters: Float = 0f,
    val gapMeters: Float = 0f,
    /** Breaks the camp (red on the plan and in the list) instead of a hint (orange). */
    val isError: Boolean = false,
)

data class CollisionReport(
    val hardCollisions: Set<String> = emptySet(),
    val warningCollisions: Set<String> = emptySet(),
    val issues: List<CollisionIssue> = emptyList(),
    /** Rope indices per asset id that are hidden because two sun sails are joined along that edge. */
    val hiddenRopeIndices: Map<String, Set<Int>> = emptyMap(),
)

/** An asset's world-space shapes, computed once per check. */
internal data class AssetGeometry(
    val asset: PlacedAsset,
    val preset: TentPreset,
    val outline: List<Vec2>,
    val bodyAabb: Rect,
    val bodyPath: Path,
    val entryZone: List<Vec2>?,
)

/** The camp rules: which assets collide (hard) and which only break a spacing rule (warning). */
object PlanChecker {
    internal fun buildGeometries(
        project: PlannerProject,
        presets: List<TentPreset>,
    ): List<AssetGeometry> {
        val byId = presets.associateBy { it.id }
        return project.assets.mapNotNull { asset ->
            val preset = byId[asset.presetId] ?: return@mapNotNull null
            val outline = GeometryEngine.assetWorldOutline(asset, preset)
            AssetGeometry(
                asset = asset,
                preset = preset,
                outline = outline,
                bodyAabb = Polygons.boundsOf(outline),
                bodyPath = GeometryEngine.assetWorldPath(asset, preset),
                entryZone = GeometryEngine.entryZone(asset, preset),
            )
        }
    }

    /**
     * @param autoZonesHard false (app): zones the auto setup drew are only a warning, so tents can still be rearranged.
     * Gaps come from [PlannerProject.spacing]: outline to outline, minus safety margins.
     */
    fun evaluate(
        project: PlannerProject,
        presets: List<TentPreset>,
        autoZonesHard: Boolean = false,
    ): CollisionReport {
        val hard = mutableSetOf<String>()
        val warn = mutableSetOf<String>()
        val issues = mutableListOf<CollisionIssue>()
        val geometries = buildGeometries(project, presets)
        val hiddenRopes = SailJoins.hiddenRopeIndices(geometries)

        fun report(
            kind: IssueKind,
            target: MutableSet<String>,
            vararg geos: AssetGeometry,
            wanted: Float = 0f,
            gap: Float = 0f,
        ) {
            target += geos.map { it.asset.id }
            issues += CollisionIssue(kind, geos.map { it.asset.id }, wanted, gap, isError = target === hard)
        }

        geometries.forEach { geo ->
            // The physical footprint counts, not the safety margin, to avoid false positives at the border.
            val b = geo.bodyAabb
            if (b.left < 0f || b.top < 0f || b.right > project.parcel.widthMeters || b.bottom > project.parcel.heightMeters ||
                !project.parcel.covers(geo.outline)
            ) {
                report(IssueKind.OUTSIDE_PARCEL, warn, geo)
            } else if (ropeLeaves(geo.asset, project.parcel, hiddenRopes[geo.asset.id].orEmpty())) {
                report(IssueKind.ROPE_OUTSIDE_PARCEL, warn, geo)
            }
        }
        val area = joinedAreas(geometries)
        for (i in geometries.indices) {
            for (j in i + 1 until geometries.size) {
                // One area of joined sails: nobody walks between the first and the third.
                if (area[geometries[i].asset.id]?.let { it == area[geometries[j].asset.id] } == true) {
                    val joined = SailJoins.joinedEdgePairs(geometries[i], geometries[j]).isNotEmpty()
                    if (!joined && bodiesOverlap(geometries[i], geometries[j])) {
                        report(IssueKind.SAIL_OVERLAP, warn, geometries[i], geometries[j])
                    }
                    continue
                }
                checkPair(geometries[i], geometries[j], project.spacing, hiddenRopes)?.let { (kind, wanted, gap) ->
                    val target = if (kind == IssueKind.COLLISION || kind == IssueKind.ROPE_COLLISION) hard else warn
                    report(kind, target, geometries[i], geometries[j], wanted = wanted, gap = gap)
                }
            }
        }
        project.spacing.tentToSailMax?.let { max ->
            val sails = geometries.filter { GeometryEngine.isSunSailPreset(it.preset) }
            if (sails.isEmpty()) return@let
            geometries.filterNot { GeometryEngine.isSunSailPreset(it.preset) }.forEach { tent ->
                // Measured like the walkway: outline to outline, minus both safety margins.
                val nearest = sails.minOf { marginGap(tent, it.outline, it.asset.safetyMarginMeters) }
                if (nearest > max) report(IssueKind.TOO_FAR_FROM_SAIL, warn, tent, wanted = max, gap = nearest)
            }
        }
        project.blockZones.filter { it.kind == FreeAreaKind.LANE && it.points.size >= 3 }.forEach { lane ->
            geometries.forEach { geo ->
                if (Polygons.polygonsIntersect(geo.outline, lane.points)) return@forEach // that is a no-go zone issue
                val need = project.spacing.toPath(geo.preset)
                val gap = marginGap(geo, lane.points, 0f)
                if (gap < need) report(IssueKind.NEAR_PATH, warn, geo, wanted = need, gap = gap)
            }
        }
        val fireGap = project.spacing.fireToTent
        project.blockZones.filter { it.kind == FreeAreaKind.FIRE && it.points.size >= 3 }.forEach { fire ->
            geometries.forEach { geo ->
                if (Polygons.polygonsIntersect(geo.outline, fire.points)) return@forEach // that is a no-go zone issue
                val gap = Polygons.outlineDistance(geo.outline, fire.points)
                if (gap < fireGap - EDGE_TOLERANCE) report(IssueKind.NEAR_FIRE, warn, geo, wanted = fireGap, gap = gap)
            }
        }
        project.blockZones.filter { it.points.size >= 3 }.forEach { zone ->
            geometries.filter { Polygons.polygonsIntersect(it.outline, zone.points) }.forEach { geo ->
                report(IssueKind.IN_NO_GO_ZONE, if (autoZonesHard || zone.isNoGo) hard else warn, geo)
            }
        }
        return CollisionReport(hard, warn, issues.distinct(), hiddenRopes)
    }

    /** Sails joined edge to edge, directly or through others, by asset id: the same number means the same area. */
    private fun joinedAreas(geometries: List<AssetGeometry>): Map<String, Int> {
        val sails = geometries.filter { GeometryEngine.isSunSailPreset(it.preset) }
        val area = sails.withIndex().associate { (i, sail) -> sail.asset.id to i }.toMutableMap()
        for (i in sails.indices) {
            for (j in i + 1 until sails.size) {
                if (SailJoins.joinedEdgePairs(sails[i], sails[j]).isEmpty()) continue
                val from = area.getValue(sails[j].asset.id)
                val to = area.getValue(sails[i].asset.id)
                area.forEach { (id, number) -> if (number == from) area[id] = to }
            }
        }
        return area
    }

    /** True when a visible rope of [asset] is pegged outside [parcel]. */
    internal fun ropeLeaves(
        asset: PlacedAsset,
        parcel: Parcel,
        hidden: Set<Int> = emptySet(),
    ): Boolean =
        GeometryEngine.visibleRopeSegments(asset, hidden).any { (_, rope) ->
            rope.end.x < -EDGE_TOLERANCE || rope.end.y < -EDGE_TOLERANCE ||
                rope.end.x > parcel.widthMeters + EDGE_TOLERANCE || rope.end.y > parcel.heightMeters + EDGE_TOLERANCE ||
                !parcel.contains(rope.end, EDGE_TOLERANCE)
        }

    /** A peg right on the edge is fine, whatever float rounding makes of it. */
    private const val EDGE_TOLERANCE = 0.01f

    /** The worst problem between two assets, as (kind, wanted gap, measured gap), or null when they are fine. */
    private fun checkPair(
        a: AssetGeometry,
        b: AssetGeometry,
        rules: SpacingRules,
        hiddenRopes: Map<String, Set<Int>>,
    ): Triple<IssueKind, Float, Float>? {
        val bothSails = GeometryEngine.isSunSailPreset(a.preset) && GeometryEngine.isSunSailPreset(b.preset)
        if (bothSails) {
            // Overlapping canopies only warn.
            if (bodiesOverlap(a, b)) return Triple(IssueKind.SAIL_OVERLAP, 0f, 0f)
        } else {
            if (heightOverlaps(a.asset.heightRange, b.asset.heightRange) && bodiesOverlap(a, b)) return Triple(IssueKind.COLLISION, 0f, 0f)
            if (ropeIntrudes(a, b, hiddenRopes) || ropeIntrudes(b, a, hiddenRopes)) return Triple(IssueKind.ROPE_COLLISION, 0f, 0f)
            if (GeometryEngine.blocksEntry(a.entryZone, b.preset, b.outline) ||
                GeometryEngine.blocksEntry(b.entryZone, a.preset, a.outline)
            ) {
                return Triple(IssueKind.ENTRY_BLOCKED, 0f, 0f)
            }
        }
        // A 0 m gap (cloth to cloth) never warns; otherwise overlapping margins count as the narrowest walkway.
        val need = rules.between(a.preset, b.preset)
        if (need <= 0f) return null
        return walkwayGap(a, b, need)?.let { Triple(IssueKind.NARROW_WALKWAY, need, it) }
    }

    private fun bodiesOverlap(
        a: AssetGeometry,
        b: AssetGeometry,
    ) = Polygons.boxesOverlap(a.bodyAabb, b.bodyAabb) && Polygons.pathsIntersect(a.bodyPath, b.bodyPath)

    /**
     * A visible rope of [owner] runs into [other]'s body at a height where both are. Sun sail ropes peg
     * to the ground, so for them a near-ground band is used instead of the high canopy range; the other
     * way round (tent ropes vs a high sail) the sail's real range applies, so ground ropes pass under it.
     */
    private fun ropeIntrudes(
        owner: AssetGeometry,
        other: AssetGeometry,
        hiddenRopes: Map<String, Set<Int>>,
    ): Boolean {
        val ropes = GeometryEngine.visibleRopeSegments(owner.asset, hiddenRopes[owner.asset.id].orEmpty())
        if (ropes.none { Polygons.lineIntersectsPolygon(it.value, other.outline) }) return false
        val ropeBand =
            if (GeometryEngine.isSunSailPreset(owner.preset)) {
                HeightRange(
                    minMeters = 0f,
                    maxMeters =
                        owner.asset.heightRange.maxMeters
                            .coerceIn(2.2f, 3.6f),
                )
            } else {
                owner.asset.heightRange
            }
        return heightOverlaps(ropeBand, other.asset.heightRange)
    }

    /**
     * Walkway left between [a] and [b] when it is under [walkwayMeters], else null. Touching or overlapping
     * bodies are not a walkway problem (cloth to cloth, or already a collision).
     */
    private fun walkwayGap(
        a: AssetGeometry,
        b: AssetGeometry,
        walkwayMeters: Float,
    ): Float? {
        val margins = a.asset.safetyMarginMeters + b.asset.safetyMarginMeters
        // Cheap reject: the box gap never exceeds the outline gap.
        if (Polygons.boxDistance(a.bodyAabb, b.bodyAabb) - margins >= walkwayMeters) return null
        val bodyGap = Polygons.outlineDistance(a.outline, b.outline)
        val gap = bodyGap - margins
        return if (bodyGap > 0.001f && gap < walkwayMeters) gap else null
    }

    /** Outline gap from [geo] to [other], minus both safety margins (negative when the margins overlap). */
    private fun marginGap(
        geo: AssetGeometry,
        other: List<Vec2>,
        otherMargin: Float,
    ): Float = Polygons.outlineDistance(geo.outline, other) - geo.asset.safetyMarginMeters - otherMargin

    private fun heightOverlaps(
        a: HeightRange,
        b: HeightRange,
    ): Boolean = min(a.maxMeters, b.maxMeters) - max(a.minMeters, b.minMeters) > 0.02f
}
