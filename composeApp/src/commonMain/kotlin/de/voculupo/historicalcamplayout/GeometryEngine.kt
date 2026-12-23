package de.voculupo.historicalcamplayout

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

data class RopeSegment(
    val start: Vec2,
    val end: Vec2,
)

/**
 * Where an asset is in the world: local/world transforms, outlines, boxes, ropes and the entry.
 * Rules about how assets may stand to each other live in [PlanChecker].
 */
object GeometryEngine {
    /** How deep and wide the ground in front of an entry must stay free to get in and out. */
    const val ENTRY_CLEARANCE_METERS = 1.5f
    const val ENTRY_WIDTH_METERS = 1.5f

    fun degToRad(deg: Float): Double = deg.toDouble() * PI / 180.0

    fun radToDeg(rad: Double): Float = (rad * 180.0 / PI).toFloat()

    fun isSunSailPreset(preset: TentPreset): Boolean = preset.isSunSail || preset.id.startsWith("sun_sail_")

    fun metersToOffset(
        v: Vec2,
        pixelsPerMeter: Float,
    ): Offset = Offset(v.x * pixelsPerMeter, v.y * pixelsPerMeter)

    fun offsetToMeters(
        offset: Offset,
        pixelsPerMeter: Float,
    ): Vec2 = Vec2(offset.x / pixelsPerMeter, offset.y / pixelsPerMeter)

    fun distance(
        a: Vec2,
        b: Vec2,
    ): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }

    fun snapToGrid(
        point: Vec2,
        grid: Float,
    ): Vec2 {
        if (grid <= 0f) return point
        return Vec2(round(point.x / grid) * grid, round(point.y / grid) * grid)
    }

    fun rotatePoint(
        local: Vec2,
        rotationDeg: Float,
    ): Vec2 {
        val rad = degToRad(rotationDeg)
        val cos = cos(rad).toFloat()
        val sin = sin(rad).toFloat()
        return Vec2(local.x * cos - local.y * sin, local.x * sin + local.y * cos)
    }

    /** [rotatePoint] for many points, with the sine and cosine worked out only once. */
    fun rotatePoints(
        local: List<Vec2>,
        rotationDeg: Float,
    ): List<Vec2> {
        val rad = degToRad(rotationDeg)
        val cos = cos(rad).toFloat()
        val sin = sin(rad).toFloat()
        return local.map { Vec2(it.x * cos - it.y * sin, it.x * sin + it.y * cos) }
    }

    fun worldPoint(
        asset: PlacedAsset,
        local: Vec2,
    ): Vec2 {
        val r = rotatePoint(local, asset.rotationDeg)
        return Vec2(asset.position.x + r.x, asset.position.y + r.y)
    }

    /** Inverse of [worldPoint]: world coordinates into the asset's local (unrotated) frame. */
    fun localPoint(
        asset: PlacedAsset,
        world: Vec2,
    ): Vec2 = rotatePoint(Vec2(world.x - asset.position.x, world.y - asset.position.y), -asset.rotationDeg)

    /** The preset's footprint around its centre: its own polygon, else generated from shape and size. */
    fun localOutlinePoints(preset: TentPreset): List<Vec2> {
        if (preset.polygonPoints.isNotEmpty()) return preset.polygonPoints
        val generated = GeometryHelper.generatePoints(preset.shape, preset.widthMeters, preset.heightMeters)
        if (generated.isNotEmpty()) return generated
        val hw = preset.widthMeters / 2f
        val hh = preset.heightMeters / 2f
        return listOf(Vec2(-hw, -hh), Vec2(hw, -hh), Vec2(hw, hh), Vec2(-hw, hh))
    }

    fun assetWorldOutline(
        asset: PlacedAsset,
        preset: TentPreset,
    ): List<Vec2> =
        rotatePoints(localOutlinePoints(preset), asset.rotationDeg).map { Vec2(asset.position.x + it.x, asset.position.y + it.y) }

    fun assetWorldPath(
        asset: PlacedAsset,
        preset: TentPreset,
    ): Path {
        val points = assetWorldOutline(asset, preset)
        return Path().apply {
            if (points.isEmpty()) return@apply
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
    }

    /** Built from the rotated world outline: outlines can be off-center (Saxon tents) and assets rotated. */
    fun assetBodyAabb(
        asset: PlacedAsset,
        preset: TentPreset,
    ): Rect = Polygons.boundsOf(assetWorldOutline(asset, preset))

    /** [assetBodyAabb] grown by the safety margin. */
    fun assetAabb(
        asset: PlacedAsset,
        preset: TentPreset,
    ): Rect = assetBodyAabb(asset, preset).inflate(asset.safetyMarginMeters)

    /** Precise hit test for rotated assets: the point in asset space, then point-in-polygon. */
    fun isPointInAsset(
        worldPoint: Vec2,
        asset: PlacedAsset,
        preset: TentPreset,
    ): Boolean = Polygons.pointInPolygon(localPoint(asset, worldPoint), localOutlinePoints(preset))

    /** Where ropes may be tied on: the preset's own anchors, else evenly spread around the outline. */
    fun anchorSlotsForPreset(preset: TentPreset): List<Vec2> {
        if (preset.ropeAnchors.isNotEmpty()) return preset.ropeAnchors.map { Vec2(it.localX, it.localY) }
        val hw = preset.widthMeters / 2f
        val hh = preset.heightMeters / 2f
        return when (preset.shape) {
            TentShapeType.CIRCLE -> {
                (0 until 8).map { i ->
                    val a = i * (2f * PI.toFloat() / 8f)
                    Vec2(cos(a) * hw, sin(a) * hw)
                }
            }

            TentShapeType.RECTANGLE, TentShapeType.A_FRAME -> {
                listOf(
                    Vec2(-hw, -hh),
                    Vec2(0f, -hh),
                    Vec2(hw, -hh),
                    Vec2(hw, 0f),
                    Vec2(hw, hh),
                    Vec2(0f, hh),
                    Vec2(-hw, hh),
                    Vec2(-hw, 0f),
                )
            }

            TentShapeType.CAPSULE, TentShapeType.SAXON -> {
                listOf(
                    Vec2(-hw, -hh * 0.5f),
                    Vec2(-hw, hh * 0.5f),
                    Vec2(-hw * 0.35f, -hh),
                    Vec2(-hw * 0.35f, hh),
                    Vec2(hw * 0.35f, -hh),
                    Vec2(hw * 0.35f, hh),
                    Vec2(hw, -hh * 0.5f),
                    Vec2(hw, hh * 0.5f),
                )
            }

            TentShapeType.POLYGON -> {
                // Corners, then edge midpoints.
                val pts = preset.polygonPoints.ifEmpty { listOf(Vec2(-hw, -hh), Vec2(hw, -hh), Vec2(hw, hh), Vec2(-hw, hh)) }
                val mids =
                    pts.indices.map { i ->
                        val next = pts[(i + 1) % pts.size]
                        Vec2((pts[i].x + next.x) / 2f, (pts[i].y + next.y) / 2f)
                    }
                (pts + mids).take(10)
            }
        }
    }

    fun snapLocalAnchorToPreset(
        local: Vec2,
        preset: TentPreset,
    ): Vec2 = anchorSlotsForPreset(preset).minByOrNull { slot -> distance(slot, local) } ?: local

    fun ropeSegments(asset: PlacedAsset): List<RopeSegment> {
        // No fallback to preset ropes: an empty list means the user removed them all.
        if (!asset.showRopes) return emptyList()
        return asset.ropes.map { rope ->
            val localStart = Vec2(rope.localX, rope.localY)
            val start = worldPoint(asset, localStart)
            val direction = ropeDirection(asset, localStart, rope.outwardAngleDeg)
            RopeSegment(start, Vec2(start.x + direction.x * rope.lengthMeters, start.y + direction.y * rope.lengthMeters))
        }
    }

    /** Rope segments of [asset] without the ones listed in [hidden], keeping each rope's original index. */
    fun visibleRopeSegments(
        asset: PlacedAsset,
        hidden: Set<Int>,
    ): List<IndexedValue<RopeSegment>> = ropeSegments(asset).withIndex().filterNot { it.index in hidden }

    private fun ropeDirection(
        asset: PlacedAsset,
        localStart: Vec2,
        outwardAngleDeg: Float,
    ): Vec2 {
        val absolute = degToRad(asset.rotationDeg + outwardAngleDeg)
        val configured = Vec2(cos(absolute).toFloat(), sin(absolute).toFloat())
        if (configured.x == 0f && configured.y == 0f) return Polygons.normalize(rotatePoint(localStart, asset.rotationDeg))
        return configured
    }

    /**
     * A tent's entry: the middle of its local -y side. That is the porch of the Saxon presets and a
     * wedge tent's gable; round tents just get a default door there. Sun sails have none.
     */
    fun entryLocal(preset: TentPreset): Vec2? {
        if (isSunSailPreset(preset)) return null
        val points = localOutlinePoints(preset)
        if (points.isEmpty()) return null
        return Vec2(0f, points.minOf { it.y })
    }

    /** Entry point in world space and the unit direction pointing out of the tent. */
    fun entryWorld(
        asset: PlacedAsset,
        preset: TentPreset,
    ): Pair<Vec2, Vec2>? = entryLocal(preset)?.let { worldPoint(asset, it) to rotatePoint(Vec2(0f, -1f), asset.rotationDeg) }

    /** Ground in front of the entry that must stay free (world polygon), or null for sun sails. */
    fun entryZone(
        asset: PlacedAsset,
        preset: TentPreset,
    ): List<Vec2>? =
        entryLocal(preset)?.let { e ->
            val w = ENTRY_WIDTH_METERS / 2f
            listOf(Vec2(-w, e.y), Vec2(w, e.y), Vec2(w, e.y - ENTRY_CLEARANCE_METERS), Vec2(-w, e.y - ENTRY_CLEARANCE_METERS))
                .map { worldPoint(asset, it) }
        }

    /** True when [b]'s body stands in the free zone in front of [a]'s entry. */
    fun blocksEntry(
        a: PlacedAsset,
        presetA: TentPreset,
        b: PlacedAsset,
        presetB: TentPreset,
    ): Boolean = blocksEntry(entryZone(a, presetA), presetB, assetWorldOutline(b, presetB))

    /** The same with shapes that are already computed: [entryZone] of one asset, type and outline of the other. */
    internal fun blocksEntry(
        entryZone: List<Vec2>?,
        other: TentPreset,
        otherOutline: List<Vec2>,
    ): Boolean = entryZone != null && !isSunSailPreset(other) && Polygons.polygonsIntersect(entryZone, otherOutline)
}
