package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.Vec2
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

internal val EARTH = Color(0xFFB08F60)
private val EARTH_LIGHT = Color(0xFFC9AB7A)
internal val EARTH_DARK = Color(0xFF7D6140)
internal val STRAW = Color(0xFFE6CB7C)
internal val CAST_SHADOW = Color(0x40101808)
internal val STONE = Color(0xFFA9A497)
internal val STONE_LIGHT = Color(0xFFC9C4B6)
internal val STONE_DARK = Color(0xFF6E6A60)
internal val TIMBER = Color(0xFF8A6238)
internal val TIMBER_DARK = Color(0xFF4A3018)
private val LINEN = Color(0xFFF1E7CE)

/** Dyes of the time: madder, woad, weld, walnut, moss. */
internal val CLOTH = listOf(Color(0xFFA63A2B), Color(0xFF3F5F8A), Color(0xFFCB9A34), Color(0xFF6E4A2E), Color(0xFF55713A))
private val HAIR = listOf(Color(0xFF3A2618), Color(0xFF6B4423), Color(0xFFB98B4A), LINEN)
private val PETALS = listOf(Color(0xFFF7F3E6), Color(0xFFF2CF4A), Color(0xFFB48ACB), Color(0xFFD9583F))
internal val OAK = listOf(Color(0xFF3F6128), Color(0xFF4C6B2A), Color(0xFF5F7030), Color(0xFF8A7430))
private val FIR = listOf(Color(0xFF2C4F33), Color(0xFF34573A))

internal fun unit(degrees: Float): Offset = (degrees * PI.toFloat() / 180f).let { Offset(cos(it), sin(it)) }

/** Away from the sun, inside something that is drawn [turned]. */
private fun castShadow(
    turned: Float,
    length: Float,
): Offset = unit(53f - turned) * length

internal fun DrawScope.isOnScreen(
    center: Offset,
    reach: Float,
) = center.x > -reach && center.y > -reach && center.x < size.width + reach && center.y < size.height + reach

/** Roads, stalls, woods and people around the site. */
internal fun DrawScope.drawScenery(
    scenery: Scenery,
    ppm: Float,
    origin: Offset,
) {
    val roads = Path().apply { scenery.roads.forEach { addLine(it, ppm, origin) } }
    drawTrodden(roads, ROAD_WIDTH * ppm)
    if (ppm > 9f) drawRuts(scenery.roads, ppm, origin)
    val (castles, others) = scenery.items.partition { it.kind == SceneryKind.Castle || it.kind == SceneryKind.Ruin }
    drawItems(castles, ppm, origin)
    scenery.outworks?.let { drawOutworks(it, ppm, origin) }
    drawItems(others, ppm, origin)
}

private fun DrawScope.drawItems(
    items: List<SceneryItem>,
    ppm: Float,
    origin: Offset,
) {
    items.forEach { item ->
        val center = item.at.toOffsetPx(ppm, origin)
        if (isOnScreen(center, item.radius * ppm * 1.6f)) drawItem(item, center, ppm)
    }
}

private fun Path.addLine(
    points: List<Vec2>,
    ppm: Float,
    origin: Offset,
) = points.forEachIndexed { i, p ->
    val at = p.toOffsetPx(ppm, origin)
    if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
}

/** Bare earth along [path] with soft edges; the grass shows through where fewer feet pass. */
internal fun DrawScope.drawTrodden(
    path: Path,
    width: Float,
    strength: Float = 1f,
) = listOf(1.35f to 0.22f, 1.1f to 0.35f, 0.8f to 0.5f).forEachIndexed { i, (share, alpha) ->
    val color = if (i == 2) EARTH_LIGHT else EARTH
    drawPath(path, color, alpha * strength, Stroke(width * share, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Two wheel tracks along every road. */
private fun DrawScope.drawRuts(
    roads: List<List<Vec2>>,
    ppm: Float,
    origin: Offset,
) = roads.forEach { road ->
    listOf(-0.7f, 0.7f).forEach { side ->
        val track =
            road.zipWithNext { a, b ->
                val length = GeometryEngine.distance(a, b).coerceAtLeast(0.001f)
                Vec2(a.x - (b.y - a.y) / length * side, a.y + (b.x - a.x) / length * side)
            }
        val path = Path().apply { addLine(track, ppm, origin) }
        drawPath(path, EARTH_DARK, 0.28f, Stroke(0.16f * ppm, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawItem(
    item: SceneryItem,
    center: Offset,
    ppm: Float,
) {
    val r = item.radius * ppm
    when (item.kind) {
        SceneryKind.Tree -> drawTree(center, r, OAK[item.variant % OAK.size], item.variant)
        SceneryKind.Bush -> drawTree(center, r, OAK[item.variant % 3], item.variant)
        SceneryKind.Conifer -> drawConifer(center, r, FIR[item.variant % FIR.size], item.rotationDeg)
        SceneryKind.Barrel -> drawBarrel(center, r)
        SceneryKind.Pond -> drawPond(center, r, item.variant)
        SceneryKind.Castle -> drawCastle(center, r, item.rotationDeg, item.variant)
        SceneryKind.Ruin -> drawRuin(center, r, item.rotationDeg, item.variant)
        SceneryKind.Person -> drawPerson(item, center, ppm)
        SceneryKind.Fire -> drawCampfire(center, r)
        else -> rotate(item.rotationDeg, center) { drawBuilt(item, center, ppm) }
    }
}

/** What people made: drawn looking up, turned by the caller. */
private fun DrawScope.drawBuilt(
    item: SceneryItem,
    center: Offset,
    ppm: Float,
) {
    val r = item.radius * ppm
    when (item.kind) {
        SceneryKind.Tourney -> drawTourney(center, r, item.variant)
        SceneryKind.Field -> drawField(center, r, item.variant)
        SceneryKind.Stall -> drawStall(center, ppm, item.rotationDeg, item.variant)
        SceneryKind.Tent -> drawNeighbourTent(center, r, item.rotationDeg, item.variant)
        SceneryKind.Hay -> drawHay(center, r, item.rotationDeg)
        SceneryKind.Cart -> drawCart(center, ppm, item.rotationDeg)
        else -> Unit
    }
}

internal fun DrawScope.box(
    color: Color,
    center: Offset,
    width: Float,
    height: Float,
    corner: Float = 0f,
) = drawRoundRect(color, center - Offset(width / 2f, height / 2f), Size(width, height), CornerRadius(corner, corner))

internal fun DrawScope.drawTree(
    center: Offset,
    r: Float,
    leaves: Color,
    variant: Int,
    turned: Float = 0f,
) {
    drawCircle(CAST_SHADOW, r * 0.98f, center + castShadow(turned, r * 0.5f))
    val turn = variant * 37f
    val dark = lerp(leaves, Color.Black, 0.28f)
    val light = lerp(leaves, Color(0xFFE3E08A), 0.3f)
    drawCircle(dark, r * 0.78f, center)
    if (r < 5f) return drawCircle(leaves, r * 0.6f, center)
    val lobes = 7
    repeat(lobes) { drawCircle(dark, r * 0.36f, center + unit(turn + it * 360f / lobes) * (r * 0.62f)) }
    repeat(lobes) { drawCircle(leaves, r * 0.31f, center + unit(turn + it * 360f / lobes) * (r * 0.56f) - Offset(r, r) * 0.06f) }
    drawCircle(leaves, r * 0.55f, center - Offset(r, r) * 0.05f)
    repeat(5) { drawCircle(light, r * 0.17f, center + unit(turn * 2f + it * 72f) * (r * 0.33f) - Offset(r, r) * 0.17f, alpha = 0.55f) }
}

private fun DrawScope.drawConifer(
    center: Offset,
    r: Float,
    needles: Color,
    turn: Float,
) {
    drawCircle(CAST_SHADOW, r * 0.85f, center + Offset(r * 0.45f, r * 0.6f))
    val layers = if (r < 6f) 1 else 3
    repeat(layers) { layer ->
        val reach = r * (1f - layer * 0.3f)
        val star = Path()
        val tips = 9
        repeat(tips * 2) {
            val p = center + unit(turn + layer * 14f + it * 180f / tips) * (if (it % 2 == 0) reach else reach * 0.68f)
            if (it == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y)
        }
        star.close()
        drawPath(star, lerp(needles, Color(0xFFA9C08A), layer * 0.16f))
    }
}

private fun DrawScope.drawBarrel(
    center: Offset,
    r: Float,
) {
    drawCircle(CAST_SHADOW, r, center + Offset(r, r) * 0.35f)
    drawCircle(TIMBER_DARK, r, center)
    drawCircle(TIMBER, r * 0.8f, center)
    if (r < 5f) return
    listOf(-0.4f, 0f, 0.4f).forEach {
        drawLine(TIMBER_DARK, center + Offset(it * r, -r * 0.65f), center + Offset(it * r, r * 0.65f), r * 0.06f)
    }
}

private fun DrawScope.drawPond(
    center: Offset,
    r: Float,
    variant: Int,
) {
    fun blob(share: Float) =
        Path().apply {
            val points =
                (0 until 40).map {
                    val angle = it * 9f
                    val wobble =
                        0.82f + 0.1f * sin(angle * PI.toFloat() / 90f + variant) + 0.07f * cos(angle * PI.toFloat() / 60f + variant)
                    center + unit(angle) * (r * share * wobble)
                }
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
    drawPath(blob(1.05f), EARTH, 0.6f)
    drawPath(blob(0.97f), Color(0xFF4F7F86))
    drawPath(blob(0.8f), Color(0xFF3F6E79))
    val random = Random(variant)
    repeat(9) {
        val at = center + unit(random.nextFloat() * 360f) * (r * (0.35f + random.nextFloat() * 0.35f))
        drawCircle(Color(0xFF6E9548), r * 0.045f, at)
        if (it % 3 == 0) drawCircle(PETALS[0], r * 0.018f, at)
    }
    repeat(3) {
        val at = center + Offset(r * (random.nextFloat() - 0.5f), r * (random.nextFloat() - 0.5f)) * 0.8f
        drawLine(Color(0x55FFFFFF), at, at + Offset(r * 0.18f, 0f), r * 0.012f, StrokeCap.Round)
    }
}

/** Seen from above: shoulders in dyed cloth, arms, and hair, a hood or a straw hat. */
private fun DrawScope.drawPerson(
    item: SceneryItem,
    center: Offset,
    ppm: Float,
) {
    val cloth = CLOTH[item.variant % CLOTH.size]
    val r = item.radius * ppm
    drawCircle(CAST_SHADOW, r * 0.9f, center + Offset(r, r) * 0.4f)
    if (r < 3f) return drawCircle(cloth, r, center)
    rotate(item.rotationDeg, center) {
        listOf(-0.75f, 0.75f).forEach {
            drawLine(
                lerp(cloth, Color.Black, 0.2f),
                center + Offset(it * r, 0f),
                center + Offset(it * r * 0.9f, -r * 0.7f),
                r * 0.32f,
                StrokeCap.Round,
            )
            drawCircle(Color(0xFFD9A47C), r * 0.15f, center + Offset(it * r * 0.9f, -r * 0.8f))
        }
        box(cloth, center, r * 2f, r * 1.05f, r * 0.5f)
        val hat = item.variant % 7
        if (hat < 2) drawCircle(STRAW, r * 0.68f, center)
        drawCircle(if (hat < 2) lerp(STRAW, TIMBER, 0.3f) else HAIR[item.variant / 7 % HAIR.size], r * 0.42f, center)
    }
}

internal fun DrawScope.drawFlag(
    foot: Offset,
    length: Float,
    cloth: Color,
) {
    val flag =
        Path().apply {
            moveTo(foot.x, foot.y - length * 0.3f)
            lineTo(foot.x - length, foot.y)
            lineTo(foot.x, foot.y + length * 0.3f)
            close()
        }
    drawPath(flag, cloth)
    drawCircle(TIMBER_DARK, length * 0.1f, foot)
}

/** Lists for jousting: a sand court with a barrier down the middle, a fence and pennants. */
private fun DrawScope.drawTourney(
    center: Offset,
    r: Float,
    variant: Int,
) {
    val w = r * 1.7f
    val h = r * 0.9f
    box(EARTH, center, w, h, r * 0.1f)
    box(Color(0xFFDCC491), center, w * 0.94f, h * 0.88f, r * 0.07f)
    val a = CLOTH[variant % CLOTH.size]
    val b = CLOTH[(variant + 1) % CLOTH.size]
    val panels = 12
    repeat(panels) {
        box(if (it % 2 == 0) a else LINEN, center + Offset((it + 0.5f) / panels - 0.5f, 0f) * (w * 0.7f), w * 0.7f / panels, r * 0.05f)
    }
    listOf(-1f, 1f).forEach { side ->
        val y = center.y + side * h / 2f
        drawLine(TIMBER, Offset(center.x - w / 2f, y), Offset(center.x + w / 2f, y), r * 0.03f, StrokeCap.Round)
        repeat(7) {
            val foot = Offset(center.x + w * (it / 6f - 0.5f), y)
            drawFlag(foot, r * 0.12f, if (it % 2 == 0) a else b)
        }
    }
}

/** Strips of grain and fallow, as in open-field farming. */
private fun DrawScope.drawField(
    center: Offset,
    r: Float,
    variant: Int,
) {
    val crops = listOf(Color(0xFFD9B95A), Color(0xFF8C6E45), Color(0xFF9FB04C), Color(0xFFC9A24A))
    val strips = 6
    val w = r * 1.4f
    val h = r * 1.3f
    repeat(strips) { strip ->
        val at = center + Offset(w * ((strip + 0.5f) / strips - 0.5f), 0f)
        box(crops[(strip + variant) % crops.size], at, w / strips * 0.94f, h, r * 0.02f)
        repeat(3) {
            val x = at.x + w / strips * (it - 1) * 0.28f
            drawLine(Color(0x33402C10), Offset(x, at.y - h * 0.48f), Offset(x, at.y + h * 0.48f), r * 0.01f)
        }
    }
}

/** A tent of another camp: round, or a wedge with a ridge; plain linen or, now and then, in two colours. */
private fun DrawScope.drawNeighbourTent(
    center: Offset,
    r: Float,
    turned: Float,
    variant: Int,
) {
    val second = if (variant % 4 == 0) CLOTH[variant / 4 % 3] else Color(0xFFD8CBAA)
    if (variant % 3 == 0) {
        val w = r * 1.35f
        val h = r * 1.8f
        box(CAST_SHADOW, center + castShadow(turned, r * 0.35f), w, h)
        box(LINEN, center - Offset(w / 4f, 0f), w / 2f, h)
        box(second, center + Offset(w / 4f, 0f), w / 2f, h)
        return drawLine(TIMBER_DARK, center - Offset(0f, h * 0.54f), center + Offset(0f, h * 0.54f), r * 0.06f, StrokeCap.Round)
    }
    drawCircle(CAST_SHADOW, r, center + castShadow(turned, r * 0.42f))
    drawCircle(LINEN, r, center)
    val panels = 12
    repeat(panels) {
        if (it % 2 == 0) drawArc(second, it * 360f / panels, 360f / panels, true, center - Offset(r, r), Size(r, r) * 2f)
    }
    drawArc(TIMBER_DARK, -104f, 28f, true, center - Offset(r, r) * 1.02f, Size(r, r) * 2.04f, alpha = 0.7f)
    drawCircle(second, r * 0.2f, center)
    drawCircle(TIMBER_DARK, r * 0.07f, center)
}

/** A market stall: striped awning, and the counter with goods towards the road. */
private fun DrawScope.drawStall(
    center: Offset,
    ppm: Float,
    turned: Float,
    variant: Int,
) {
    val w = 3f * ppm
    val h = 1.9f * ppm
    val roof = center + Offset(0f, 0.3f * ppm)
    box(CAST_SHADOW, roof + castShadow(turned, 0.7f * ppm), w, h)
    val counter = center + Offset(0f, -0.9f * ppm)
    box(TIMBER_DARK, counter, w * 0.94f, 0.75f * ppm)
    box(TIMBER, counter, w * 0.91f, 0.66f * ppm)
    val goods = listOf(Color(0xFFB5432E), Color(0xFFD9A441), Color(0xFF7E9A45), Color(0xFFC98C52), Color(0xFF8A97A3))
    if (ppm > 14f) {
        repeat(12) {
            val at = counter + Offset((it - 5.5f) * 0.22f, if (it % 2 == 0) -0.12f else -0.22f) * ppm
            drawCircle(goods[(variant + it / 3) % goods.size], 0.09f * ppm, at)
        }
    }
    val cloth = CLOTH[variant / 5 % CLOTH.size]
    val stripes = 8
    val left = roof - Offset(w / 2f, h / 2f)
    repeat(stripes) {
        val color = if (it % 2 == 0) cloth else LINEN
        val x = left.x + w * it / stripes
        drawRect(color, Offset(x, left.y), Size(w / stripes + 0.5f, h))
        // Scalloped edge over the counter.
        drawCircle(color, w / stripes / 2f, Offset(x + w / stripes / 2f, left.y))
    }
    drawRect(Color(0x30000000), Offset(left.x, roof.y), Size(w, h / 2f))
    drawLine(Color(0x70402A14), Offset(left.x, roof.y), Offset(left.x + w, roof.y), 0.05f * ppm)
}

private fun DrawScope.drawHay(
    center: Offset,
    r: Float,
    turned: Float,
) {
    box(CAST_SHADOW, center + castShadow(turned, r * 0.35f), r * 1.8f, r * 1.1f, r * 0.15f)
    box(Color(0xFFC79F45), center, r * 1.8f, r * 1.1f, r * 0.15f)
    box(STRAW, center - Offset(0f, r * 0.08f), r * 1.65f, r * 0.8f, r * 0.12f)
    listOf(-0.4f, 0.4f).forEach {
        drawLine(TIMBER_DARK, center + Offset(it * r, -r * 0.55f), center + Offset(it * r, r * 0.55f), r * 0.06f)
    }
}

private fun DrawScope.drawCart(
    center: Offset,
    ppm: Float,
    turned: Float,
) {
    box(CAST_SHADOW, center + castShadow(turned, 0.4f * ppm), 1.2f * ppm, 1.8f * ppm)
    listOf(-1f, 1f).forEach {
        drawLine(
            TIMBER_DARK,
            center + Offset(it * 0.35f, -0.8f) * ppm,
            center + Offset(it * 0.3f, -1.4f) * ppm,
            0.08f * ppm,
            StrokeCap.Round,
        )
        box(TIMBER_DARK, center + Offset(it * 0.72f, 0.1f) * ppm, 0.14f * ppm, 1f * ppm, 0.05f * ppm)
    }
    box(TIMBER_DARK, center, 1.2f * ppm, 1.7f * ppm)
    box(TIMBER, center, 1.08f * ppm, 1.58f * ppm)
    repeat(5) {
        drawCircle(
            if (it % 2 ==
                0
            ) {
                STRAW
            } else {
                LINEN
            },
            0.26f * ppm,
            center + Offset(if (it % 2 == 0) -0.2f else 0.22f, it * 0.28f - 0.55f) * ppm,
        )
    }
}

/** Large dry and lush patches, so that the meadow is not one even green from afar. */
internal fun DrawScope.drawMeadowPatches(
    ppm: Float,
    origin: Offset,
) = forCells(cellMeters = 9f, ppm, origin, seed = 5) { corner, random ->
    val color = if (random.nextFloat() < 0.6f) Color(0xFFD2B66A) else Color(0xFF3E5E26)
    val at = Vec2(corner.x + random.nextFloat() * 9f, corner.y + random.nextFloat() * 9f).toOffsetPx(ppm, origin)
    val r = (3f + random.nextFloat() * 4f) * ppm
    repeat(3) { drawCircle(color, r * (1f - it * 0.25f), at + Offset(it * r * 0.08f, 0f), alpha = 0.07f) }
}

/** Close up: flowers, tufts, pebbles and straw in the grass. They fade in with the zoom. */
internal fun DrawScope.drawMeadowDetails(
    ppm: Float,
    origin: Offset,
) {
    val alpha = ((ppm - 28f) / 25f).coerceIn(0f, 1f)
    if (alpha == 0f) return
    forCells(cellMeters = 1.5f, ppm, origin, seed = 11) { corner, random ->
        val center = Vec2(corner.x + random.nextFloat() * 1.5f, corner.y + random.nextFloat() * 1.5f).toOffsetPx(ppm, origin)

        fun near(reach: Float) = center + Offset(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f) * (reach * ppm)
        when (random.nextInt(9)) {
            0, 1 -> {
                val petals = PETALS[random.nextInt(PETALS.size)]
                repeat(3 + random.nextInt(4)) { drawFlower(near(0.8f), 0.035f * ppm, petals, alpha) }
            }

            2, 3, 4 -> {
                repeat(7) {
                    val blade = unit(-90f + (it - 3) * 22f) * ((0.1f + random.nextFloat() * 0.1f) * ppm)
                    drawLine(
                        if (it % 2 ==
                            0
                        ) {
                            Color(0xFF46642A)
                        } else {
                            Color(0xFFA3BC63)
                        },
                        center,
                        center + blade,
                        0.018f * ppm,
                        StrokeCap.Round,
                        alpha = alpha,
                    )
                }
            }

            5 -> {
                repeat(3) {
                    val at = near(0.5f)
                    val r = (0.03f + random.nextFloat() * 0.04f) * ppm
                    drawCircle(Color(0x50000000), r, at + Offset(r, r) * 0.3f, alpha = alpha)
                    drawCircle(STONE_LIGHT, r, at, alpha = alpha)
                }
            }

            6 -> {
                drawStraw(center, ppm, random, count = 6, alpha)
            }
        }
    }
}

private fun DrawScope.drawFlower(
    at: Offset,
    r: Float,
    petals: Color,
    alpha: Float,
) {
    repeat(5) { drawCircle(petals, r * 0.62f, at + unit(it * 72f) * (r * 0.75f), alpha = alpha) }
    drawCircle(Color(0xFFE0A52C), r * 0.5f, at, alpha = alpha)
}

private fun DrawScope.drawStraw(
    center: Offset,
    ppm: Float,
    random: Random,
    count: Int,
    alpha: Float,
) = repeat(count) {
    val at = center + Offset(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f) * (1.1f * ppm)
    val half = unit(random.nextFloat() * 360f) * ((0.06f + random.nextFloat() * 0.08f) * ppm)
    drawLine(STRAW, at - half, at + half, (0.016f * ppm).coerceAtLeast(0.7f), StrokeCap.Round, alpha = alpha * 0.85f)
}

/** Calls [draw] for every cell of the ground on screen, always with the same random numbers for the same cell. */
private fun DrawScope.forCells(
    cellMeters: Float,
    ppm: Float,
    origin: Offset,
    seed: Int,
    draw: DrawScope.(corner: Vec2, random: Random) -> Unit,
) {
    val cell = cellMeters * ppm
    // One more on every side: what is drawn reaches beyond its cell.
    val columns = (floor(-origin.x / cell).toInt() - 1)..(floor((size.width - origin.x) / cell).toInt() + 1)
    val rows = (floor(-origin.y / cell).toInt() - 1)..(floor((size.height - origin.y) / cell).toInt() + 1)
    for (row in rows) {
        for (column in columns) {
            draw(Vec2(column * cellMeters, row * cellMeters), Random(column * 73_856_093 xor row * 19_349_663 xor seed))
        }
    }
}

/** The footpaths of the camp, see [campPaths], with straw and pebbles trodden into them. */
internal fun DrawScope.drawCampPaths(
    steps: List<Footfall>,
    ppm: Float,
    origin: Offset,
) {
    if (steps.isEmpty()) return
    // One shape per layer: where paths meet, they become one instead of adding up.
    listOf(WORN_EDGE to 0.16f, 1.15f to 0.26f, 0.72f to 0.38f).forEachIndexed { layer, (share, alpha) ->
        val ground = Path()
        steps.forEach { step ->
            val at = step.at.toOffsetPx(ppm, origin)
            val r = step.radius * share * ppm
            if (isOnScreen(at, r)) ground.addOval(Rect(at, r))
        }
        drawPath(ground, if (layer == 2) EARTH_LIGHT else EARTH, alpha)
    }
    if (ppm < 14f) return
    steps.forEachIndexed { i, step ->
        val random = Random(i * 7919 + 3)
        val at = step.at.toOffsetPx(ppm, origin)
        if (!isOnScreen(at, 2f * ppm)) return@forEachIndexed

        fun near() = at + Offset(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f) * (step.radius * 2.2f * ppm)
        when (i % 5) {
            0 -> drawCircle(EARTH_DARK, (0.05f + random.nextFloat() * 0.12f) * ppm, near(), alpha = 0.22f)
            1 -> drawCircle(STONE_LIGHT, (0.02f + random.nextFloat() * 0.035f) * ppm, near(), alpha = 0.8f)
            2 -> drawStraw(near(), ppm, random, count = 3, alpha = 0.8f)
        }
    }
}

/** Pennants on the string around the site, pointing outwards. */
internal fun DrawScope.drawPennants(
    project: PlannerProject,
    origin: Offset,
) {
    val ppm = project.pixelsPerMeter
    if (ppm < 9f) return
    val site = project.parcel
    val (w, h) = site
    val length = 0.32f

    fun row(
        meters: Float,
        at: (along: Float, out: Float) -> Vec2,
    ) = repeat(meters.toInt()) { i ->
        val middle = i + 0.5f
        val pennant = listOf(at(middle - 0.17f, 0f), at(middle + 0.17f, 0f), at(middle, length))
        val color = if (i % 2 == 0) CLOTH[i / 2 % 3] else LINEN
        drawPath(polygonPath(pennant, origin, ppm), color)
    }
    if (!site.isRectangle) {
        site.corners.forEachIndexed { i, from ->
            val to = site.corners[(i + 1) % site.corners.size]
            val side = GeometryEngine.distance(from, to)
            if (side < 1f) return@forEachIndexed
            val (dx, dy) = (to.x - from.x) / side to (to.y - from.y) / side
            val beside = Vec2((from.x + to.x) / 2f - dy * 0.05f, (from.y + to.y) / 2f + dx * 0.05f)
            val outwards = if (Polygons.pointInPolygon(beside, site.corners)) 1f else -1f
            row(side) { along, out -> Vec2(from.x + dx * along + dy * out * outwards, from.y + dy * along - dx * out * outwards) }
        }
        return
    }
    row(w) { along, out -> Vec2(along, -out) }
    row(w) { along, out -> Vec2(along, h + out) }
    row(h) { along, out -> Vec2(-out, along) }
    row(h) { along, out -> Vec2(w + out, along) }
}
