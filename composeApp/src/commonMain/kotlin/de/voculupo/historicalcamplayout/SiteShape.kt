package de.voculupo.historicalcamplayout

import kotlin.math.round

/** Smallest area a site or zone can be dragged to. */
private const val MIN_OUTLINE_SQUARE_METERS = 0.25f

/** [body] stands within the lines of a site that is no rectangle; for rectangles comparing the bounds is enough. */
internal fun Parcel.covers(body: List<Vec2>): Boolean = isRectangle || Polygons.covers(corners, body)

/** [point] lies within the lines of a site that is no rectangle, or at most [tolerance] outside. */
internal fun Parcel.contains(
    point: Vec2,
    tolerance: Float = 0f,
): Boolean = isRectangle || Polygons.pointInPolygon(point, corners) || Polygons.pointToEdges(point, corners) <= tolerance

/** The site stretched to another size. */
internal fun Parcel.resized(
    widthMeters: Float,
    heightMeters: Float,
): Parcel {
    val sx = widthMeters / this.widthMeters
    val sy = heightMeters / this.heightMeters
    return Parcel(widthMeters, heightMeters, corners.map { Vec2(centimetres(it.x * sx), centimetres(it.y * sy)) })
}

/** The middle people look at; for a bent site that may lie outside, the middle of its corners' box counts. */
internal val Parcel.centre: Vec2
    get() {
        val box = Vec2(widthMeters / 2f, heightMeters / 2f)
        if (isRectangle) return box
        val mean = Vec2(corners.map { it.x }.average().toFloat(), corners.map { it.y }.average().toFloat())
        return if (Polygons.pointInPolygon(mean, corners)) mean else box
    }

/** Corners a site or a zone can have: no side crosses another and there is some ground between them. */
internal fun isUsableOutline(points: List<Vec2>): Boolean =
    points.size >= 3 &&
        points.all { it.x.isFinite() && it.y.isFinite() } &&
        Polygons.area(points) >= MIN_OUTLINE_SQUARE_METERS &&
        Polygons.isSimple(points)

/**
 * Makes the site fit its dragged corners again: width and depth follow them, and everything on the plan moves along so
 * that the top left stays at zero. Corners that can't be used are dropped, those of a plain rectangle are not needed.
 */
internal fun PlannerProject.withSettledSite(): PlannerProject {
    val corners = parcel.corners
    if (corners.isEmpty()) return this
    val box = corners.takeIf(::isUsableOutline)?.let(Polygons::boundsOf)
    if (box == null || maxOf(box.width, box.height) > Parcel.MAX_METERS || minOf(box.width, box.height) <= MIN_SITE_METERS) {
        return copy(parcel = parcel.copy(corners = emptyList()))
    }

    fun Vec2.moved() = Vec2(x - box.left, y - box.top)
    val site =
        Parcel(
            centimetres(box.width),
            centimetres(box.height),
            corners.map { p -> p.moved().let { Vec2(centimetres(it.x), centimetres(it.y)) } },
        )
    val plain = Parcel(site.widthMeters, site.heightMeters)
    val isPlain = site.corners.size == 4 && plain.outline.all { it in site.corners }
    val settled = copy(parcel = if (isPlain) plain else site)
    if (box.left == 0f && box.top == 0f) return settled
    return settled.copy(
        assets = assets.map { it.copy(position = it.position.moved()) },
        blockZones = blockZones.map { zone -> zone.copy(points = zone.points.map { it.moved() }) },
    )
}

/** Sites must be larger than this in both directions. */
private const val MIN_SITE_METERS = 0.5f

/** Clean numbers instead of float noise. */
private fun centimetres(meters: Float) = round(meters * 100f) / 100f
