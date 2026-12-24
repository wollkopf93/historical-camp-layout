package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import de.voculupo.historicalcamplayout.Vec2
import kotlin.math.ceil
import kotlin.random.Random

// Seen from above, like the tents, with just a hint of height: whatever is high is drawn a little further up the
// screen, so that a narrow strip of its wall can be seen. What makes it a castle: thick walls with teeth on both
// sides, round towers, the moat with its bridge, and long shadows.

private val ROOF_TILES = Color(0xFFA4492F)
private val SLATE = Color(0xFF55606C)
private val ROOFS = listOf(ROOF_TILES, Color(0xFF8A4A33), Color(0xFF96583A))
private val PLASTER = Color(0xFFE6D8B6)

/** Castles are built of what the ground gives: yellow, ochre and red sandstone, or grey-brown slate. */
private val STONES = listOf(Color(0xFFB1905F), Color(0xFFA9805A), Color(0xFFBBA071), Color(0xFF93816A))
private val WATER = Color(0xFF4B7C86)
private val GRASS = Color(0xFF9FA060)

private const val SUN_DEG = 233f

/** How far up the screen a metre of height reaches, in metres on the ground. */
private const val LEAN = 0.17f

/** Walls end this far from the middle of a tower. */
private const val TOWER_REACH = 3f
private const val CORNER_ROUNDING = 9f

/** The wall between the outer and the inner ward. */
private const val INNER_WALL = -4f

/** How much of the ground plan is left for the castle itself when there is a second wall around it. */
private const val CORE_SHARE = 0.8f

/** The castle's own metres, with the gate at negative y, on the screen. */
private class Bailey(
    private val center: Offset,
    val ppm: Float,
    private val turned: Float,
    variant: Int,
    weathering: Float = 0f,
    private val mirrored: Boolean = variant % 2 == 0,
) {
    /** Without mortar and plaster, old walls turn grey. */
    val stone = lerp(STONES[variant / 8 % STONES.size], STONE, weathering)
    val lightStone = lerp(stone, Color.White, 0.3f)
    val darkStone = lerp(stone, Color.Black, 0.5f)

    fun up(height: Float) = Offset(0f, -height * LEAN * ppm)

    fun at(
        x: Float,
        y: Float,
    ): Offset = center + (unit(turned) * (if (mirrored) -x else x) + unit(turned + 90f) * y) * ppm

    fun at(p: Offset) = at(p.x, p.y)

    fun shadow(height: Float) = unit(SUN_DEG - 180f) * (height * 0.42f * ppm)

    /** Corners of a rectangle whose long side runs along [degrees]. */
    fun block(
        x: Float,
        y: Float,
        length: Float,
        width: Float,
        degrees: Float = 0f,
    ): List<Offset> {
        val along = unit(degrees) * (length / 2f)
        val across = unit(degrees + 90f) * (width / 2f)
        val middle = Offset(x, y)
        return listOf(middle - along - across, middle + along - across, middle + along + across, middle - along + across).map(::at)
    }
}

/** Something [height] metres high that stands on [foot], with walls of [side]; [draw] draws its top. */
private class Solid(
    val foot: List<Offset>,
    val height: Float,
    val side: Color,
    val isRound: Boolean = false,
    val draw: DrawScope.() -> Unit,
)

/** The low ones first, so that the high ones cast their shadow over them. */
private fun DrawScope.drawSolids(
    bailey: Bailey,
    solids: List<Solid>,
) = solids.groupBy { it.height }.entries.sortedBy { it.key }.forEach { (height, level) ->
    val shadows = Path()
    if (height > 0f) level.forEach { solid -> shadows.addShape(hull(solid.foot + solid.foot.map { it + bailey.shadow(height) })) }
    drawPath(shadows, CAST_SHADOW)
    val lift = bailey.up(height)
    level.sortedBy { solid -> solid.foot.maxOf { it.y } }.forEach { solid ->
        val body = shapeOf(hull(solid.foot + solid.foot.map { it + lift }))
        val left = lerp(solid.side, Color.Black, if (solid.isRound) 0.12f else 0.36f)
        val right = lerp(solid.side, Color.Black, if (solid.isRound) 0.5f else 0.36f)
        drawPath(body, Brush.horizontalGradient(listOf(left, right), solid.foot.minOf { it.x }, solid.foot.maxOf { it.x }))
        translate(lift.x, lift.y) { solid.draw(this) }
    }
}

private fun Path.addShape(corners: List<Offset>) {
    corners.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    close()
}

private fun shapeOf(corners: List<Offset>) = Path().apply { addShape(corners) }

private fun cross(
    o: Offset,
    a: Offset,
    b: Offset,
) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

/** The convex outline around [points]. */
private fun hull(points: List<Offset>): List<Offset> {
    val sorted = points.sortedWith(compareBy({ it.x }, { it.y }))

    fun half(from: List<Offset>) =
        from.fold(mutableListOf<Offset>()) { line, p ->
            while (line.size > 1 && cross(line[line.size - 2], line.last(), p) <= 0f) line.removeAt(line.lastIndex)
            line.apply { add(p) }
        }
    return half(sorted).dropLast(1) + half(sorted.reversed()).dropLast(1)
}

private fun circle(
    center: Offset,
    r: Float,
) = (0 until 24).map { center + unit(it * 15f) * r }

private fun middleOf(corners: List<Offset>) = corners.fold(Offset.Zero) { sum, p -> sum + p } / corners.size.toFloat()

/** How a slope that looks [towards] somewhere on the screen catches the sun. */
private fun sunlit(
    color: Color,
    towards: Offset,
): Color {
    val sun = (towards.x * unit(SUN_DEG).x + towards.y * unit(SUN_DEG).y) / towards.getDistance().coerceAtLeast(0.01f)
    return if (sun > 0f) lerp(color, Color.White, 0.12f * sun) else lerp(color, Color.Black, -0.34f * sun)
}

/** Across the line from [a] to [b], half of [width] long. */
private fun across(
    a: Offset,
    b: Offset,
    width: Float,
) = (b - a).let { Offset(-it.y, it.x) / it.getDistance().coerceAtLeast(0.01f) } * (width / 2f)

/** Teeth along the edge from [a] to [b]. */
private fun DrawScope.drawTeeth(
    bailey: Bailey,
    a: Offset,
    b: Offset,
) {
    val count = ((b - a).getDistance() / (2f * bailey.ppm)).toInt().coerceAtLeast(1)
    val half = (b - a) / (count * 3.2f)
    val deep = across(a, b, 0.95f * bailey.ppm)
    val teeth = Path()
    val gaps = Path()
    repeat(count) { i ->
        val middle = a + (b - a) * ((i + 0.5f) / count)
        val foot = listOf(middle - half - deep, middle + half - deep, middle + half + deep, middle - half + deep)
        teeth.addShape(foot)
        gaps.addShape(foot.map { it + bailey.shadow(1f) })
    }
    drawPath(gaps, Color(0x50181410))
    drawPath(teeth, bailey.lightStone)
}

/** A wall with a walkway between two rows of teeth. */
private fun wall(
    bailey: Bailey,
    from: Offset,
    to: Offset,
    width: Float,
    height: Float,
    fromTower: Boolean,
    toTower: Boolean,
): Solid {
    val along = (to - from) / (to - from).getDistance()
    // Without a tower the walls overlap, so that the corner is closed.
    val a = bailey.at(from + along * if (fromTower) TOWER_REACH else -width * 0.3f)
    val b = bailey.at(to - along * if (toTower) TOWER_REACH else -width * 0.3f)
    val side = across(a, b, width * bailey.ppm)
    val foot = listOf(a - side, b - side, b + side, a + side)
    return Solid(foot, height, bailey.stone) {
        drawPath(shapeOf(foot), bailey.darkStone)
        drawLine(bailey.stone, a, b, width * 0.86f * bailey.ppm)
        drawLine(lerp(bailey.stone, Color.Black, 0.12f), a, b, width * 0.42f * bailey.ppm)
        drawTeeth(bailey, a - side * 0.78f, b - side * 0.78f)
        drawTeeth(bailey, a + side * 0.78f, b + side * 0.78f)
    }
}

/** A round tower: teeth all around the open platform. */
private fun roundTower(
    bailey: Bailey,
    at: Offset,
    radius: Float,
    height: Float,
): Solid {
    val center = bailey.at(at)
    val r = radius * bailey.ppm
    return Solid(circle(center, r), height, bailey.stone, isRound = true) {
        drawCircle(bailey.darkStone, r, center)
        drawCircle(bailey.stone, r * 0.95f, center)
        val teeth = (radius * 2.2f).toInt()
        repeat(teeth) {
            val tooth = unit(it * 360f / teeth) * (r * 0.86f)
            val along = Offset(-tooth.y, tooth.x) / tooth.getDistance() * (r * 0.17f)
            drawLine(bailey.lightStone, center + tooth - along, center + tooth + along, r * 0.2f)
        }
        drawCircle(lerp(bailey.stone, Color.Black, 0.35f), r * 0.72f, center)
        drawCircle(lerp(bailey.stone, Color.Black, 0.14f), r * 0.7f, center + bailey.shadow(0.8f))
        drawPath(shapeOf(bailey.block(at.x, at.y, radius * 0.4f, radius * 0.4f)), TIMBER_DARK)
    }
}

/** A square tower: teeth around the open platform, or around a low hipped [roof]. */
private fun squareTower(
    bailey: Bailey,
    foot: List<Offset>,
    height: Float,
    roof: Color?,
) = Solid(foot, height, bailey.stone) {
    val middle = middleOf(foot)

    fun inset(share: Float) = foot.map { middle + (it - middle) * share }
    drawPath(shapeOf(foot), bailey.darkStone)
    drawPath(shapeOf(inset(0.96f)), bailey.stone)
    val edge = inset(0.86f)
    edge.indices.forEach { drawTeeth(bailey, edge[it], edge[(it + 1) % edge.size]) }
    drawPath(shapeOf(inset(0.72f)), lerp(bailey.stone, Color.Black, 0.45f))
    if (roof == null) {
        drawPath(shapeOf(inset(0.68f).map { it + bailey.shadow(0.6f) }), lerp(bailey.stone, Color.Black, 0.16f))
        val hatch = middle + (foot[0] - middle) * 0.3f
        drawPath(shapeOf(inset(0.16f).map { it - middle + hatch }), TIMBER_DARK)
    } else {
        val eaves = inset(0.7f)
        val tip = middle + bailey.up(4f)
        eaves.indices.forEach { i ->
            val a = eaves[i]
            val b = eaves[(i + 1) % eaves.size]
            drawPath(shapeOf(listOf(a, b, tip)), sunlit(roof, (a + b) / 2f - middle))
        }
        eaves.forEach { drawLine(lerp(roof, Color.White, 0.2f), it, tip, 0.25f * bailey.ppm) }
    }
}

/** The posts of a half-timbered wall, on the sides that look down the screen; drawn from the height of the eaves. */
private fun DrawScope.drawTimbers(
    bailey: Bailey,
    foot: List<Offset>,
    height: Float,
) {
    val middle = middleOf(foot)
    val down = -bailey.up(height)
    foot.indices.map { foot[it] to foot[(it + 1) % foot.size] }.filter { (a, b) -> ((a + b) / 2f).y > middle.y }.forEach { (a, b) ->
        val posts = ((b - a).getDistance() / (1.7f * bailey.ppm)).toInt().coerceAtLeast(1)
        for (post in 0..posts) {
            val top = a + (b - a) * (post.toFloat() / posts)
            drawLine(TIMBER_DARK, top, top + down, 0.32f * bailey.ppm)
        }
        drawLine(TIMBER_DARK, a + down, b + down, 0.3f * bailey.ppm)
    }
}

/** A house whose ridge runs along its long side. */
private fun house(
    bailey: Bailey,
    foot: List<Offset>,
    height: Float,
    roof: Color,
    isTimbered: Boolean,
) = Solid(foot, height, if (isTimbered) PLASTER else bailey.stone) {
    val (a, b, c, d) = foot
    if (isTimbered) drawTimbers(bailey, foot, height)
    drawPath(shapeOf(foot), lerp(roof, Color.Black, 0.55f), style = Stroke(0.5f * bailey.ppm))
    val ridge = (a + d) / 2f + bailey.up(4f) to (b + c) / 2f + bailey.up(4f)
    listOf(a to b, d to c).forEach { (from, to) ->
        val color = sunlit(roof, (from + to) / 2f - middleOf(foot))
        drawPath(shapeOf(listOf(from, to, ridge.second, ridge.first)), color)
        if (bailey.ppm > 6f) {
            listOf(0.25f, 0.5f, 0.75f).forEach {
                val start = from + (ridge.first - from) * it
                drawLine(lerp(color, Color.Black, 0.2f), start, to + (ridge.second - to) * it, 0.14f * bailey.ppm)
            }
        }
    }
    drawLine(lerp(roof, Color.White, 0.3f), ridge.first, ridge.second, 0.35f * bailey.ppm, StrokeCap.Round)
    val chimney = ridge.first + (ridge.second - ridge.first) * 0.75f + (a - d) * 0.18f
    drawCircle(bailey.darkStone, 0.7f * bailey.ppm, chimney)
    drawCircle(Color(0xFF2A241E), 0.4f * bailey.ppm, chimney)
}

/**
 * The ground plan of a castle in its own metres. [ring] runs from the right of the gate all around to the left of it;
 * the other lists say at which corners towers stand and along which walls houses do.
 */
private class GroundPlan(
    val ring: List<Offset>,
    val towers: List<Int>,
    val hall: Int,
    val houses: List<Int>,
    val keep: Offset,
)

/** Where the wall between the two wards meets the [ring], on the right or on the left. */
private fun ringAt(
    ring: List<Offset>,
    y: Float,
    isRight: Boolean,
): Offset {
    val hits = ring.zipWithNext().filter { (a, b) -> (a.y <= y) != (b.y <= y) }.map { (a, b) -> a + (b - a) * ((y - a.y) / (b.y - a.y)) }
    return if (isRight) hits.maxBy { it.x } else hits.minBy { it.x }
}

private fun ringOf(vararg corners: Pair<Int, Int>) = corners.map { (x, y) -> Offset(x.toFloat(), y.toFloat()) }

private val GROUND_PLANS =
    listOf(
        // Follows the edge of a hilltop.
        GroundPlan(
            ringOf(4 to -35, 20 to -34, 33 to -20, 35 to -2, 28 to 14, 30 to 28, 12 to 37)
                .plus(ringOf(-10 to 35, -24 to 27, -36 to 10, -33 to -12, -20 to -29, -4 to -35)),
            towers = listOf(2, 5, 9),
            hall = 6,
            houses = listOf(8, 4, 10, 1),
            keep = Offset(-7f, 11f),
        ),
        // On a spur that narrows towards the back.
        GroundPlan(
            ringOf(4 to -35, 24 to -30, 36 to -14, 30 to 6, 16 to 22, 4 to 38)
                .plus(ringOf(-8 to 36, -20 to 18, -34 to 4, -36 to -16, -22 to -31, -4 to -35)),
            towers = listOf(2, 9),
            hall = 3,
            houses = listOf(7, 9, 1),
            keep = Offset(-5f, 17f),
        ),
        // In the plain, with a tower at each corner.
        GroundPlan(
            ringOf(4 to -35, 30 to -34, 33 to -10, 36 to 8, 32 to 31, 6 to 34, -28 to 32, -35 to 14, -33 to -8, -31 to -32, -4 to -35),
            towers = listOf(1, 4, 6, 9),
            hall = 5,
            houses = listOf(3, 0, 8),
            keep = Offset(-13f, 8f),
        ),
    )

/** The outline of [corners] with the corners worn round. */
private fun Bailey.wornOutline(corners: List<Offset>): Path {
    val path = Path()
    corners.indices.forEach { i ->
        val corner = corners[i]
        val before = corners[(i + corners.size - 1) % corners.size]
        val after = corners[(i + 1) % corners.size]
        val from = at(corner + (before - corner) * (CORNER_ROUNDING / (before - corner).getDistance()).coerceAtMost(0.5f))
        val to = at(corner + (after - corner) * (CORNER_ROUNDING / (after - corner).getDistance()).coerceAtMost(0.5f))
        val tip = at(corner)
        if (i == 0) path.moveTo(from.x, from.y) else path.lineTo(from.x, from.y)
        path.quadraticTo(tip.x, tip.y, to.x, to.y)
    }
    path.close()
    return path
}

/** What keeps strangers off the walls: water, or a dry ditch below bare rock. */
private fun DrawScope.drawDitch(
    bailey: Bailey,
    ring: List<Offset>,
    hasWater: Boolean,
    random: Random,
) {
    val bank = bailey.wornOutline(ring)

    fun band(
        color: Color,
        reach: Float,
    ) = drawPath(bank, color, style = Stroke(reach * 2f * bailey.ppm, join = StrokeJoin.Round))
    if (hasWater) {
        band(EARTH, 10.5f)
        band(lerp(WATER, Color.Black, 0.25f), 9.4f)
        band(WATER, 8.2f)
        band(EARTH, 3.8f)
    } else {
        band(Color(0xFF8C9455), 10.5f)
        band(Color(0xFF6E7340), 9.2f)
        band(Color(0xFF565834), 7.4f)
        band(Color(0xFF7A7150), 5.4f)
        band(Color(0xFF978A66), 4f)
    }
    drawPath(shapeOf(ring.map { bailey.at(it) }), GRASS)
    if (hasWater) return
    ring.zipWithNext().forEach { (a, b) ->
        val out = across(a, b, 2f) * if (cross(a, b, Offset.Zero) > 0f) -1f else 1f
        repeat(((b - a).getDistance() / 2.2f).toInt()) {
            val at = bailey.at(a + (b - a) * random.nextFloat() + out * (3.2f + random.nextFloat() * 3.4f))
            val size = (0.7f + random.nextFloat() * 1.5f) * bailey.ppm
            box(CAST_SHADOW, at + bailey.shadow(1f), size, size * 0.75f, size * 0.25f)
            box(if (it % 3 == 0) bailey.stone else STONE, at, size, size * 0.75f, size * 0.25f)
        }
    }
}

private fun DrawScope.drawBridge(bailey: Bailey) {
    val deck = bailey.block(0f, -42.5f, 5f, 11f)
    drawPath(shapeOf(deck.map { it + bailey.shadow(2f) }), CAST_SHADOW)
    drawPath(shapeOf(deck), TIMBER)
    repeat(9) { drawLine(TIMBER_DARK, bailey.at(-2.5f, -47.5f + it * 1.25f), bailey.at(2.5f, -47.5f + it * 1.25f), 0.18f * bailey.ppm) }
    listOf(-2.5f, 2.5f).forEach { drawLine(TIMBER_DARK, bailey.at(it, -48f), bailey.at(it, -37f), 0.5f * bailey.ppm) }
}

/** The way from the gate into the inner court. */
private fun DrawScope.drawWay(bailey: Bailey) {
    val way = Path()
    listOf(Offset(0f, -36f), Offset(1f, -20f), Offset(5f, INNER_WALL), Offset(5f, 6f)).map { bailey.at(it) }.forEachIndexed { i, p ->
        if (i == 0) way.moveTo(p.x, p.y) else way.lineTo(p.x, p.y)
    }
    drawTrodden(way, 4.5f * bailey.ppm)
}

private fun DrawScope.drawWell(
    bailey: Bailey,
    at: Offset,
) {
    val center = bailey.at(at)
    drawCircle(CAST_SHADOW, 1.6f * bailey.ppm, center + bailey.shadow(1.5f))
    drawCircle(bailey.lightStone, 1.6f * bailey.ppm, center)
    drawCircle(Color(0xFF22302F), 1f * bailey.ppm, center)
    drawLine(TIMBER_DARK, center - Offset(1.9f, 0f) * bailey.ppm, center + Offset(1.9f, 0f) * bailey.ppm, 0.35f * bailey.ppm)
}

/** Room for a house on the inside of the ring wall from [from] to [to], with half of [margin] left at each end. */
private fun footAlong(
    from: Offset,
    to: Offset,
    margin: Float,
    width: Float,
): List<Offset> {
    val length = ((to - from).getDistance() - margin).coerceIn(8f, 27f)
    val inward = across(from, to, 2f) * if (cross(from, to, Offset.Zero) > 0f) 1f else -1f
    val middle = (from + to) / 2f + inward * (width / 2f + 2f)
    val along = (to - from) / (to - from).getDistance() * (length / 2f)
    val side = inward * (width / 2f)
    return listOf(middle - along - side, middle + along - side, middle + along + side, middle - along + side)
}

/** Leans against the inside of the ring wall from [from] to [to]. */
private fun houseAlong(
    bailey: Bailey,
    from: Offset,
    to: Offset,
    width: Float,
    height: Float,
    roof: Color,
    isTimbered: Boolean,
): Solid {
    val foot = footAlong(from, to, margin = if (isTimbered) 7f else 4f, width).map(bailey::at)
    return house(bailey, foot, height, roof, isTimbered)
}

/**
 * A castle as they stand between the Rhine and the Spessart. From the outside in: a ditch, a low wall with a few open
 * towers, the narrow ward behind it (Zwinger), and the closed ring wall that follows the ground. Within it, half-timbered
 * houses stand in the outer ward, the great hall and the keep in the inner one.
 */
internal fun DrawScope.drawCastle(
    center: Offset,
    r: Float,
    turned: Float,
    variant: Int,
) {
    val bailey = Bailey(center, r / 48f, turned, variant)
    val plan = planOf(SceneryKind.Castle, variant)
    // Castles in the plain have water around them; those on a hill rarely do, but a second, lower wall instead.
    val isMoated = plan === GROUND_PLANS.last()
    val share = if (isMoated) 1f else CORE_SHARE
    val ring = plan.ring.map { it * share }
    val random = Random(variant)
    drawDitch(bailey, plan.ring, hasWater = isMoated, random)
    val left = ringAt(ring, INNER_WALL, isRight = false)
    val right = ringAt(ring, INNER_WALL, isRight = true)
    drawPath(shapeOf((listOf(left, right) + ring.filter { it.y > INNER_WALL }).map { bailey.at(it) }), Color(0xFFA79C78))
    drawWay(bailey)
    drawBridge(bailey)
    drawWell(bailey, Offset(-7f, -10f) * share)
    val solids = mutableListOf(keepOf(bailey, plan.keep * share, variant, random))
    solids += squareTower(bailey, bailey.block(0f, -35f * share, 8.5f, 8.5f), 15f, ROOFS[variant % ROOFS.size])
    if (isMoated) {
        solids += ringWall(bailey, ring, plan.towers, width = 4f, height = 8f)
        solids += plan.towers.map { roundTower(bailey, ring[it], 4.8f, 11f) }
    } else {
        solids += ringWall(bailey, ring, emptyList(), width = 3.6f, height = 9f)
        solids += ringWall(bailey, plan.ring, plan.towers, width = 2.6f, height = 5f)
        solids += plan.towers.map { roundTower(bailey, plan.ring[it], 4.2f, 7f) }
        solids += squareTower(bailey, bailey.block(0f, -35.5f, 7f, 6.5f), 8f, null)
    }
    solids += wall(bailey, left, Offset(0.5f, INNER_WALL), 3f, 8f, fromTower = false, toTower = false)
    solids += wall(bailey, Offset(9.5f, INNER_WALL), right, 3f, 8f, fromTower = false, toTower = false)
    solids += houseAlong(bailey, ring[plan.hall], ring[plan.hall + 1], 10f, 12f, SLATE, isTimbered = false)
    solids +=
        plan.houses.mapIndexed { i, at ->
            houseAlong(bailey, ring[at], ring[at + 1], 7f, 7f, ROOFS[(variant + i) % ROOFS.size], isTimbered = true)
        }
    listOf(Offset(12f, -15f), Offset(-9f, -18f)).forEach {
        drawTree(bailey.at(it * share), (2.4f + random.nextFloat() * 1.4f) * bailey.ppm, OAK[random.nextInt(OAK.size)], variant)
    }
    drawSolids(bailey, solids)
}

private fun ringWall(
    bailey: Bailey,
    ring: List<Offset>,
    towers: List<Int>,
    width: Float,
    height: Float,
) = ring.zipWithNext().mapIndexed { i, (a, b) -> wall(bailey, a, b, width, height, fromTower = i in towers, toTower = i + 1 in towers) }

/** Mostly square, now and then round. */
private fun keepOf(
    bailey: Bailey,
    at: Offset,
    variant: Int,
    random: Random,
): Solid =
    if (variant / 5 % 4 == 0) {
        roundTower(bailey, at, 5.8f, 30f)
    } else {
        val degrees = random.nextInt(-12, 13).toFloat()
        squareTower(bailey, bailey.block(at.x, at.y, 11f, 11f, degrees), 30f, SLATE.takeIf { variant / 4 % 3 == 0 })
    }

/**
 * What is left of such a castle, like the Moschellandsburg: the same ditch and ring wall, but broken off at every
 * height, the split keep, a hall without a roof, heaps of fallen stone, and bushes that grow over all of it.
 */
internal fun DrawScope.drawRuin(
    center: Offset,
    r: Float,
    turned: Float,
    variant: Int,
) {
    val bailey = Bailey(center, r / 48f, turned, variant, weathering = 0.55f)
    val plan = planOf(SceneryKind.Ruin, variant)
    val ring = plan.ring
    val random = Random(variant)
    drawDitch(bailey, ring, hasWater = false, random)
    drawOvergrownWard(bailey, random)
    // The bridge is long gone; people walk over a bank of earth.
    val way = Path()
    listOf(Offset(0f, -48f), Offset(0f, -34f), Offset(2f, -18f), Offset(6f, -6f)).map { bailey.at(it) }.forEachIndexed { i, p ->
        if (i == 0) way.moveTo(p.x, p.y) else way.lineTo(p.x, p.y)
    }
    drawTrodden(way, 4f * bailey.ppm)
    val solids = mutableListOf<Solid>()
    ring.zipWithNext().forEachIndexed { i, (a, b) ->
        val byTheGate = i == 0 || i == ring.size - 2
        solids += brokenWall(bailey, a, b, 3.6f, if (byTheGate) 10f else 7.5f, if (byTheGate) 0.05f else 0.24f, random)
    }
    plan.towers.forEach { at ->
        val gap = random.nextFloat() * 360f
        val arc = (0..5).map { ring[at] + unit(gap + it * 52f) * 3.8f }
        arc.zipWithNext().forEach { (a, b) -> solids += brokenWall(bailey, a, b, 1.9f, 11f, 0f, random) }
    }
    solids += roofless(bailey, footAlong(ring[plan.hall], ring[plan.hall + 1], margin = 4f, width = 11f), 10f, 1.7f, random)
    plan.houses.take(2).forEach { at ->
        solids += roofless(bailey, footAlong(ring[at], ring[at + 1], margin = 8f, width = 7.5f), 2.5f, 1.2f, random)
    }
    solids += splitKeep(bailey, plan.keep, random)
    drawSolids(bailey, solids)
    drawHeap(bailey, plan.keep + Offset(8.5f, -6f), 5f, random)
    repeat(4) { drawHeap(bailey, ring[random.nextInt(1, ring.size - 1)] * 0.86f, 2.6f, random) }
    repeat(16) {
        val at = ring[random.nextInt(1, ring.size - 1)] * (0.7f + random.nextFloat() * 0.38f) + unit(random.nextFloat() * 360f) * 4f
        val isTree = it % 4 == 0
        val size = if (isTree) 2.4f + random.nextFloat() * 1.8f else 0.8f + random.nextFloat() * 1.1f
        drawTree(bailey.at(at), size * bailey.ppm, OAK[random.nextInt(3)], variant + it)
    }
    drawCampfire(bailey.at(8f, -17f), 1.3f * bailey.ppm)
}

/** Grass has come back, higher in some places than in others. */
private fun DrawScope.drawOvergrownWard(
    bailey: Bailey,
    random: Random,
) = repeat(26) {
    val at = bailey.at(unit(random.nextFloat() * 360f) * (random.nextFloat() * 27f))
    val color = if (it % 3 == 0) Color(0xFFB3A676) else Color(0xFF7C8C46)
    val size = (2f + random.nextFloat() * 4f) * bailey.ppm
    drawCircle(color, size, at, alpha = 0.08f)
    drawCircle(color, size * 0.6f, at, alpha = 0.08f)
}

/** Four walls of a house that has lost its roof, with grass on the floor and a gap for the door. */
private fun DrawScope.roofless(
    bailey: Bailey,
    foot: List<Offset>,
    height: Float,
    width: Float,
    random: Random,
): List<Solid> {
    drawPath(shapeOf(foot.map { bailey.at(it) }), Color(0xFF8E8A5C))
    val (a, b, c, d) = foot
    val door = 0.35f + random.nextFloat() * 0.3f
    val walls =
        listOf(a to b, b to c, c to c + (d - c) * (door - 0.08f), c + (d - c) * (door + 0.08f) to d, d to a)
            .plus((a + b) / 2f to (a + b) / 2f + (d - a) * 0.55f)
    return walls.flatMap { (from, to) -> brokenWall(bailey, from, to, width, height, 0.06f, random) }
}

/** The keep has split: two sides still stand high, the others have come down. */
private fun DrawScope.splitKeep(
    bailey: Bailey,
    at: Offset,
    random: Random,
): List<Solid> {
    val half = 5.4f
    val corners = listOf(Offset(-half, -half), Offset(half, -half), Offset(half, half), Offset(-half, half)).map { it + at }
    drawPath(shapeOf(corners.map { bailey.at(it) }), Color(0xFF4F4A3A))
    drawPath(shapeOf(corners.map { bailey.at(at + (it - at) * 0.5f) }), Color(0xFF6A6748))
    return listOf(6f, 9f, 26f, 21f).flatMapIndexed { i, height ->
        brokenWall(bailey, corners[i], corners[(i + 1) % 4], 3.2f, height, 0f, random)
    }
}

/** Stretches of wall up to [height] high with ragged edges; where one is missing (a share of [gone]) its stones lie around. */
private fun DrawScope.brokenWall(
    bailey: Bailey,
    from: Offset,
    to: Offset,
    width: Float,
    height: Float,
    gone: Float,
    random: Random,
): List<Solid> {
    val length = (to - from).getDistance()
    val stretches = mutableListOf<Solid>()
    var start = 0f
    while (start < length - 0.5f) {
        val end = (start + 3f + random.nextFloat() * 5f).let { if (length - it < 2.5f) length else it }
        val a = from + (to - from) * (start / length)
        val b = from + (to - from) * (end / length)
        if (random.nextFloat() < gone) {
            drawHeap(bailey, (a + b) / 2f, (end - start) * 0.55f, random)
        } else {
            // A few heights only: what is equally high shares its shadow.
            stretches += stretch(bailey, a, b, width, height * (2 + random.nextInt(3)) / 4f, random)
        }
        start = end
    }
    return stretches
}

private fun stretch(
    bailey: Bailey,
    from: Offset,
    to: Offset,
    width: Float,
    height: Float,
    random: Random,
): Solid {
    val steps = ceil((to - from).getDistance() / 0.9f).toInt()
    val along = (to - from) / steps.toFloat()

    /** One side of the wall, where stones have broken out here and there. */
    fun edge(side: Float) =
        (0..steps).map { step ->
            val worn = width * (0.36f + 0.16f * random.nextFloat()) * side
            from + along * (step + (random.nextFloat() - 0.5f) * 0.5f) + across(from, to, 2f) * worn
        }
    val foot = (edge(1f) + edge(-1f).reversed()).map(bailey::at)
    val stones =
        List((steps * width * 0.9f).toInt()) { Offset(random.nextFloat(), random.nextFloat() * 0.66f - 0.33f) to random.nextFloat() }
    val top = lerp(bailey.stone, bailey.lightStone, 0.15f + 0.4f * random.nextFloat())
    val isMossy = random.nextFloat() < 0.45f
    val spot = random.nextFloat()
    return Solid(foot, height, bailey.stone) {
        drawPath(shapeOf(foot), top)
        stones.forEach { (at, tone) ->
            val stone = bailey.at(from + (to - from) * at.x + across(from, to, 2f) * (at.y * width))
            val size = (0.45f + tone * 0.5f) * bailey.ppm
            box(lerp(bailey.darkStone, bailey.lightStone, 0.35f + tone * 0.65f), stone, size, size * 0.75f, size * 0.25f)
        }
        if (isMossy) {
            listOf(0f, 0.18f, -0.15f).forEachIndexed { i, off ->
                val moss = bailey.at(from + (to - from) * (spot + off).coerceIn(0f, 1f))
                drawCircle(Color(0xFF65783A), width * (0.38f - i * 0.08f) * bailey.ppm, moss, alpha = 0.7f)
            }
        }
        drawPath(shapeOf(foot), bailey.darkStone, style = Stroke(0.16f * bailey.ppm, join = StrokeJoin.Round))
    }
}

/** Fallen stones on bare earth, the big ones in the middle. */
private fun DrawScope.drawHeap(
    bailey: Bailey,
    middle: Offset,
    reach: Float,
    random: Random,
) {
    drawCircle(EARTH_DARK, reach * 0.9f * bailey.ppm, bailey.at(middle), alpha = 0.18f)
    drawCircle(EARTH_DARK, reach * 0.6f * bailey.ppm, bailey.at(middle), alpha = 0.18f)
    repeat((reach * 7f).toInt()) {
        val out = random.nextFloat()
        val at = bailey.at(middle + unit(random.nextFloat() * 360f) * (out * reach))
        val size = (0.5f + (1f - out) * 1.1f * random.nextFloat() + 0.2f) * bailey.ppm
        val stone = (0 until 5).map { i -> at + unit(i * 72f + it * 31f) * (size * (0.45f + 0.2f * random.nextFloat())) }
        drawPath(shapeOf(stone.map { p -> p + bailey.shadow(0.9f) }), CAST_SHADOW)
        drawPath(shapeOf(stone), lerp(bailey.darkStone, bailey.lightStone, 0.3f + 0.7f * random.nextFloat()))
    }
}

/** Walls that lead from a castle out into the country, with a gate tower over every road. */
internal fun DrawScope.drawOutworks(
    outworks: Outworks,
    ppm: Float,
    origin: Offset,
) {
    val variant = outworks.of.variant
    val bailey = Bailey(origin, ppm, turned = 0f, variant, mirrored = false)

    fun isVisible(at: Vec2) = isOnScreen(at.toOffsetPx(ppm, origin), 40f * ppm)

    fun place(at: Vec2) = Offset(at.x, at.y)
    val walls =
        outworks.walls.filter { isVisible(it.first) }.map { (a, b) ->
            wall(bailey, place(a), place(b), 3.2f, 7f, fromTower = false, toTower = false)
        }
    val towers = outworks.towers.filter(::isVisible).map { roundTower(bailey, place(it), 4.2f, 10f) }
    val gates =
        outworks.gates.filter { isVisible(it.at) }.map { gate ->
            squareTower(bailey, bailey.block(gate.at.x, gate.at.y, 8.5f, 8.5f, gate.degrees), 13f, ROOFS[variant % ROOFS.size])
        }
    drawSolids(bailey, walls + towers + gates)
}

private fun planOf(
    kind: SceneryKind,
    variant: Int,
) = if (kind == SceneryKind.Ruin) GROUND_PLANS[variant / 2 % 2] else GROUND_PLANS[variant / 2 % GROUND_PLANS.size]

/** The outermost towers on both sides of a [castle], in metres on the plan: here other walls can join on. */
internal fun flanksOf(castle: SceneryItem): List<Vec2> {
    val plan = planOf(castle.kind, castle.variant)
    val towers = plan.towers.map { plan.ring[it] }
    val bailey = Bailey(Offset(castle.at.x, castle.at.y), castle.radius / 48f, castle.rotationDeg, castle.variant)
    return listOf(towers.minBy { it.x }, towers.maxBy { it.x }).map { bailey.at(it) }.map { Vec2(it.x, it.y) }
}
