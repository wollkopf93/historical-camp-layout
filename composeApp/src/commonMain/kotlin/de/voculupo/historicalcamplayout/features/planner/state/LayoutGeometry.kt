package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Small geometry helpers the auto setup shares: boxes, frames and probe assets. */
internal object LayoutGeometry {
    /** Boxes closer than this may still touch for the app's polygon tests, which count shared edges. */
    const val TOUCH = 0.01f
    private const val FIRE_SIDES = 12

    fun bounds(points: List<Vec2>): Rect = Polygons.boundsOf(points)

    /** Signed separation of two boxes along the axis where they are furthest apart (negative = overlap). */
    fun gap(
        a: Rect,
        b: Rect,
    ) = maxOf(b.left - a.right, a.left - b.right, b.top - a.bottom, a.top - b.bottom)

    /** Rectangle [width] x [depth] around the origin. */
    fun rect(
        width: Float,
        depth: Float,
    ) = listOf(Vec2(-width / 2, -depth / 2), Vec2(width / 2, -depth / 2), Vec2(width / 2, depth / 2), Vec2(-width / 2, depth / 2))

    /** Fire pit outline of radius [r] around the origin. */
    fun circle(r: Float) =
        List(FIRE_SIDES) { k ->
            val a = 2f * PI.toFloat() * k / FIRE_SIDES
            Vec2(r * cos(a), r * sin(a))
        }

    /** Shift that moves [lo, hi] into [0, limit]; too-wide spans align to 0. */
    fun shiftInto(
        lo: Float,
        hi: Float,
        limit: Float,
    ) = when {
        hi - lo > limit || lo < 0f -> -lo
        hi > limit -> limit - hi
        else -> 0f
    }

    fun transform(
        local: Vec2,
        anchor: Vec2,
        angle: Float,
    ): Vec2 = GeometryEngine.rotatePoint(local, angle).let { Vec2(anchor.x + it.x, anchor.y + it.y) }

    fun transform(
        local: PlacedAsset,
        anchor: Vec2,
        angle: Float,
    ) = local.copy(position = transform(local.position, anchor, angle), rotationDeg = wrapDegrees(local.rotationDeg + angle))

    /** A fresh asset of [preset] (no id yet) with the preset's defaults. */
    fun place(
        preset: TentPreset,
        position: Vec2,
        rotationDeg: Float = 0f,
    ) = PlacedAsset(
        id = "",
        presetId = preset.id,
        label = preset.name,
        position = position,
        rotationDeg = rotationDeg,
        safetyMarginMeters = preset.defaultSafetyMarginMeters,
        heightRange = preset.defaultHeightRange,
        ropes = PlannerDomainOps.defaultRopes(preset),
    )

    /** Outline points plus rope ends. */
    fun footprint(
        asset: PlacedAsset,
        preset: TentPreset,
        withRopes: Boolean = true,
    ): List<Vec2> =
        GeometryEngine.assetWorldOutline(asset, preset) + if (withRopes) GeometryEngine.ropeSegments(asset).map { it.end } else emptyList()

    /** Outline, rope ends and padded safety box: everything that must stay clear of other things. */
    fun box(
        asset: PlacedAsset,
        preset: TentPreset,
        withRopes: Boolean,
    ): Rect {
        val padded = GeometryEngine.assetAabb(asset, preset)
        return bounds(footprint(asset, preset, withRopes)).let {
            Rect(minOf(it.left, padded.left), minOf(it.top, padded.top), maxOf(it.right, padded.right), maxOf(it.bottom, padded.bottom))
        }
    }

    /**
     * What the walkway is measured from: the padded safety box, like the app's walkway warning, so
     * "1.0 m" here reads as 1.0 m there. Cloth to cloth measures from the wall itself.
     */
    fun spacingBox(
        asset: PlacedAsset,
        preset: TentPreset,
        clear: Float,
    ): Rect = if (clear > 0f) GeometryEngine.assetAabb(asset, preset) else bounds(GeometryEngine.assetWorldOutline(asset, preset))

    /** Cloth to cloth: tent ropes are staked behind the neighbour instead of keeping tents apart. Sails keep theirs. */
    fun swingsRopes(
        preset: TentPreset,
        clear: Float,
    ) = clear <= 0f && !GeometryEngine.isSunSailPreset(preset)

    /** Rotation that turns the canonical frame (visitors at -y) so the visitors are on [side]. */
    fun sideAngle(side: VisitorSide) =
        when (side) {
            VisitorSide.TOP -> 0f
            VisitorSide.RIGHT -> 90f
            VisitorSide.BOTTOM -> 180f
            VisitorSide.LEFT -> 270f
        }

    /** Maps a canonical (visitors on top) point so the visitor edge becomes [side]. */
    fun toRealFrame(
        p: Vec2,
        side: VisitorSide,
        parcel: Parcel,
    ) = when (side) {
        VisitorSide.TOP -> p
        VisitorSide.RIGHT -> Vec2(parcel.widthMeters - p.y, p.x)
        VisitorSide.BOTTOM -> Vec2(parcel.widthMeters - p.x, parcel.heightMeters - p.y)
        VisitorSide.LEFT -> Vec2(p.y, parcel.heightMeters - p.x)
    }

    fun wrapDegrees(deg: Float) = ((deg % 360f) + 360f) % 360f

    /**
     * Tents are pitched parallel to the parcel edges; only spots near a diagonal (the corners of a
     * ring) get 45 degrees. Turns the exact "entry faces the centre" angle into that.
     */
    fun squareUp(deg: Float): Float {
        val d = wrapDegrees(deg)
        val step = if (d % 90f in 30f..60f) 45f else 90f
        return wrapDegrees((d / step).roundToInt() * step)
    }
}
