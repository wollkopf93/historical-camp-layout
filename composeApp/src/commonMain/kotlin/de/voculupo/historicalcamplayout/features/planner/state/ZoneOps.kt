package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.Vec2

/** Picking, moving and resizing no-go zones and the free areas of the auto setup. */
internal object ZoneOps {
    /** Smallest side a zone can be dragged to, so its corners stay apart. */
    const val MIN_SIDE_METERS = 0.5f

    /** The topmost zone under [point]. */
    fun zoneAt(
        zones: List<BlockZone>,
        point: Vec2,
    ): BlockZone? = zones.lastOrNull { it.points.size >= 3 && Polygons.pointInPolygon(point, it.points) }

    /** Clockwise from the top left. */
    fun rectangle(
        a: Vec2,
        b: Vec2,
    ): List<Vec2> {
        val left = minOf(a.x, b.x)
        val right = maxOf(a.x, b.x)
        val top = minOf(a.y, b.y)
        val bottom = maxOf(a.y, b.y)
        return listOf(Vec2(left, top), Vec2(right, top), Vec2(right, bottom), Vec2(left, bottom))
    }

    /** The corners to resize [zone] by, in the order of [rectangle]; empty for free-form, round and slanted ones. */
    fun corners(zone: BlockZone): List<Vec2> {
        if (zone.freeForm || zone.points.size != 4 || zone.kind == FreeAreaKind.FIRE) return emptyList()
        val box = Polygons.boundsOf(zone.points)
        val corners = rectangle(Vec2(box.left, box.top), Vec2(box.right, box.bottom))
        val upright = corners.all { corner -> zone.points.any { GeometryEngine.distance(it, corner) < 0.01f } }
        return if (upright) corners else emptyList()
    }

    /** Lets every corner move on its own, or makes the zone a rectangle again. */
    fun withFreeForm(
        zone: BlockZone,
        freeForm: Boolean,
    ): BlockZone {
        if (freeForm) return zone.copy(freeForm = true)
        val box = Polygons.boundsOf(zone.points)
        return zone.copy(freeForm = false, points = rectangle(Vec2(box.left, box.top), Vec2(box.right, box.bottom)))
    }

    /** A zone may reach over the edge of the site (a tree, a path), but its middle stays on it. */
    fun moved(
        zone: BlockZone,
        delta: Vec2,
        parcel: Parcel,
    ): BlockZone {
        val centre = Polygons.boundsOf(zone.points).center
        val dx = (centre.x + delta.x).coerceIn(0f, parcel.widthMeters) - centre.x
        val dy = (centre.y + delta.y).coerceIn(0f, parcel.heightMeters) - centre.y
        return zone.copy(points = zone.points.map { Vec2(it.x + dx, it.y + dy) })
    }

    /** Drags corner [index] of [corners] to [target]; the opposite corner stays where it is. */
    fun resized(
        zone: BlockZone,
        index: Int,
        target: Vec2,
    ): BlockZone {
        val fixed = corners(zone).getOrNull((index + 2) % 4) ?: return zone
        val atLeft = index == 0 || index == 3
        val atTop = index == 0 || index == 1
        val x = if (atLeft) minOf(target.x, fixed.x - MIN_SIDE_METERS) else maxOf(target.x, fixed.x + MIN_SIDE_METERS)
        val y = if (atTop) minOf(target.y, fixed.y - MIN_SIDE_METERS) else maxOf(target.y, fixed.y + MIN_SIDE_METERS)
        return zone.copy(points = rectangle(fixed, Vec2(x, y)))
    }
}
