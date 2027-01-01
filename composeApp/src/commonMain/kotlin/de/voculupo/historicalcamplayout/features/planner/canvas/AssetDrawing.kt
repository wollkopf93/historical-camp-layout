package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.ClothColor
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.TentShapeType
import de.voculupo.historicalcamplayout.Vec2
import kotlin.math.sqrt

internal val ROPE = Color(0xFFD9C8A0)
internal val STAKE = Color(0xFF3B2A1A)
private val SELECTED_ROPE = Color(0xFF1B4D9B)
private val SELECTION_RING = Color(0xFFC9962B)
private val SAFETY_BUFFER = Color(0x24FFFFFF)

/** Polygon presets without points of their own are drawn as a 4 m square. */
private val FALLBACK_POLYGON = listOf(Vec2(-2f, -2f), Vec2(2f, -2f), Vec2(2f, 2f), Vec2(-2f, 2f))

/**
 * One tent or sail: safety buffer, art (tinted by warnings), selection ring and ropes.
 * A sail leaves no shadow on the others in [sails], the [sailCovers] of the plan, and a tent goes under them as far as it is lower.
 */
internal fun DrawScope.drawAsset(
    asset: PlacedAsset,
    preset: TentPreset,
    pixelsPerMeter: Float,
    highlighted: Boolean,
    warning: Boolean,
    hardCollision: Boolean,
    origin: Offset,
    selectedRopeIndex: Int?,
    hiddenRopeIndices: Set<Int>,
    sails: Map<String, SailCover>,
) {
    val tint =
        when {
            hardCollision -> Color(0x99DD2C2C)
            warning -> Color(0x88E0A030)
            highlighted -> Color(0x33C9962B)
            else -> null
        }
    val outlineColor =
        when {
            hardCollision -> Color(0xFF8A0000)
            warning -> Color(0xFF8A6B00)
            highlighted -> Color(0xFF3A0E05)
            else -> CANVAS_EDGE
        }
    val center = GeometryEngine.metersToOffset(asset.position, pixelsPerMeter) + origin
    // A tint would not show on red or yellow cloth and would hide the color: those tents get a ring instead.
    val ringed = (hardCollision || warning) && (asset.color != ClothColor.LINEN || asset.stripes != null)
    val outline = GeometryEngine.localOutlinePoints(preset)
    val top = asset.heightRange.maxMeters

    fun DrawScope.art() {
        drawSafetyBuffer(asset, preset, center, pixelsPerMeter)
        drawTentArt(
            preset = preset,
            outline = outline,
            center = center,
            ppm = pixelsPerMeter,
            rotationDeg = asset.rotationDeg,
            heightMeters = top,
            tint = tint.takeUnless { ringed },
            edge = outlineColor,
            color = asset.color,
            stripes = asset.stripes,
            noShadowOn = sailsInShadow(asset, sails).map { sail -> sail.map { GeometryEngine.localPoint(asset, it) } },
        )
        if (ringed) {
            val path = polygonPath(outline, center, pixelsPerMeter)
            drawPath(path, Color.White, style = Stroke(5.dp.toPx()))
            drawPath(path, if (hardCollision) Color(0xFFDD2C2C) else Color(0xFFF08A00), style = Stroke(3.dp.toPx()))
        }
    }

    fun DrawScope.ropes() {
        if (asset.showRopes) drawRopes(asset, pixelsPerMeter, origin, selectedRopeIndex, hiddenRopeIndices)
    }
    val lowSails = sailsBelowTop(asset, preset, sails)
    if (lowSails.isEmpty()) {
        rotate(asset.rotationDeg, center) { art() }
    } else {
        rotate(asset.rotationDeg, center) {
            drawThroughSails(
                sheets =
                    lowSails.map { sail ->
                        polygonPath(sail.outline.map { GeometryEngine.localPoint(asset, it) }, center, pixelsPerMeter) to sail.heightMeters
                    },
                tip = { above -> roofAbove(preset, outline, top, above, center, pixelsPerMeter) },
                tipShadow = { tip, sailMeters -> drawShadow(tip, asset.rotationDeg, top - sailMeters, pixelsPerMeter) },
            ) { art() }
        }
    }
    // Whoever edits a tent sees all of it, also under a sail.
    if (highlighted) rotate(asset.rotationDeg, center) { drawSelectionRing(preset, center, pixelsPerMeter) }
    if (lowSails.isEmpty() || highlighted) {
        ropes()
    } else {
        val covered = Path().apply { lowSails.forEach { addPath(polygonPath(it.outline, origin, pixelsPerMeter)) } }
        clipPath(covered, ClipOp.Difference) { ropes() }
    }
}

/** The other sails that the shadow of [asset] can reach; none when it is no sail itself. */
private fun sailsInShadow(
    asset: PlacedAsset,
    sails: Map<String, SailCover>,
): List<List<Vec2>> {
    val bounds = Polygons.boundsOf(sails[asset.id]?.outline ?: return emptyList())
    val reach = asset.heightRange.maxMeters * SHADOW_PER_HEIGHT
    return sails
        .filter { (id, sail) -> id != asset.id && Polygons.boxDistance(bounds, Polygons.boundsOf(sail.outline)) <= reach }
        .values
        .map { it.outline }
}

private fun DrawScope.drawRopes(
    asset: PlacedAsset,
    pixelsPerMeter: Float,
    origin: Offset,
    selectedRopeIndex: Int?,
    hiddenRopeIndices: Set<Int>,
) {
    // Thinner when zoomed out; the pegs would otherwise run into each other and hide the tents.
    val zoomScale = (pixelsPerMeter / 40f).coerceIn(0.3f, 2.4f)
    GeometryEngine.visibleRopeSegments(asset, hiddenRopeIndices).forEach { (idx, rope) ->
        val selected = selectedRopeIndex == idx
        val scale = if (selected) zoomScale.coerceAtLeast(1f) else zoomScale
        val start = rope.start.toOffsetPx(pixelsPerMeter, origin)
        val end = rope.end.toOffsetPx(pixelsPerMeter, origin)
        drawLine(
            color = if (selected) SELECTED_ROPE else ROPE,
            start = start,
            end = end,
            strokeWidth = (if (selected) 2.8f else 1.5f) * scale,
            cap = StrokeCap.Round,
        )
        drawCircle(color = if (selected) SELECTED_ROPE else ROPE, center = start, radius = (if (selected) 5.5f else 2.5f) * scale)
        drawCircle(color = if (selected) SELECTED_ROPE else STAKE, center = end, radius = (if (selected) 6.5f else 4.5f) * scale)
    }
}

/** Extra outline so the selection stays visible on warning/collision fills. Drawn in the asset's local frame. */
private fun DrawScope.drawSelectionRing(
    preset: TentPreset,
    center: Offset,
    ppm: Float,
) {
    val stroke = Stroke(width = 3.5f)
    val halfW = preset.widthMeters * ppm / 2f
    val halfH = preset.heightMeters * ppm / 2f
    when (preset.shape) {
        TentShapeType.CIRCLE -> {
            drawCircle(SELECTION_RING, radius = halfW, center = center, style = stroke)
        }

        TentShapeType.RECTANGLE -> {
            drawRect(
                SELECTION_RING,
                topLeft = Offset(center.x - halfW, center.y - halfH),
                size = Size(halfW * 2f, halfH * 2f),
                style = stroke,
            )
        }

        TentShapeType.A_FRAME -> {
            val path =
                Path().apply {
                    moveTo(center.x - halfW, center.y - halfH * 0.9f)
                    lineTo(center.x + halfW, center.y - halfH * 0.55f)
                    lineTo(center.x + halfW, center.y + halfH * 0.55f)
                    lineTo(center.x - halfW, center.y + halfH * 0.9f)
                    close()
                }
            drawPath(path, SELECTION_RING, style = stroke)
        }

        TentShapeType.CAPSULE, TentShapeType.SAXON, TentShapeType.POLYGON -> {
            val points = polygonOf(preset)
            if (points == null) {
                drawCapsule(SELECTION_RING, center, halfBody = halfW - halfH, radius = halfH, style = stroke)
            } else {
                drawPath(polygonPath(points, center, ppm), SELECTION_RING, style = stroke)
            }
        }
    }
}

/** Ground kept free around the tent ([PlacedAsset.safetyMarginMeters]). Drawn in the asset's local frame. */
private fun DrawScope.drawSafetyBuffer(
    asset: PlacedAsset,
    preset: TentPreset,
    center: Offset,
    ppm: Float,
) {
    val marginPx = asset.safetyMarginMeters * ppm
    val halfW = preset.widthMeters * ppm / 2f
    val halfH = preset.heightMeters * ppm / 2f
    when (preset.shape) {
        TentShapeType.CIRCLE -> {
            drawCircle(SAFETY_BUFFER, radius = halfW + marginPx, center = center)
        }

        TentShapeType.RECTANGLE, TentShapeType.A_FRAME -> {
            val w = halfW + marginPx
            val h = halfH + marginPx
            drawRect(SAFETY_BUFFER, topLeft = Offset(center.x - w, center.y - h), size = Size(w * 2f, h * 2f))
        }

        TentShapeType.CAPSULE, TentShapeType.SAXON, TentShapeType.POLYGON -> {
            val points = polygonOf(preset)
            if (points == null) {
                drawCapsule(SAFETY_BUFFER, center, halfBody = halfW - halfH + marginPx, radius = halfH + marginPx, style = Fill)
            } else {
                // Grown around the centre by the margin, measured at the average corner distance.
                val avgRadius =
                    points
                        .map { sqrt(it.x * it.x + it.y * it.y) }
                        .average()
                        .toFloat()
                        .coerceAtLeast(0.001f)
                val scale = (avgRadius + asset.safetyMarginMeters) / avgRadius
                drawPath(polygonPath(points, center, ppm * scale), SAFETY_BUFFER)
            }
        }
    }
}

/** The preset's own polygon (or the fallback square for POLYGON); null when it is drawn as a capsule. */
private fun polygonOf(preset: TentPreset): List<Vec2>? =
    when {
        preset.polygonPoints.isNotEmpty() && preset.shape != TentShapeType.CAPSULE -> preset.polygonPoints
        preset.shape == TentShapeType.POLYGON -> FALLBACK_POLYGON
        else -> null
    }

private fun DrawScope.drawCapsule(
    color: Color,
    center: Offset,
    halfBody: Float,
    radius: Float,
    style: DrawStyle,
) {
    drawRect(color, topLeft = Offset(center.x - halfBody, center.y - radius), size = Size(halfBody * 2f, radius * 2f), style = style)
    drawCircle(color, radius = radius, center = Offset(center.x - halfBody, center.y), style = style)
    drawCircle(color, radius = radius, center = Offset(center.x + halfBody, center.y), style = style)
}

internal fun polygonPath(
    points: List<Vec2>,
    origin: Offset,
    scale: Float,
): Path =
    Path().apply {
        moveTo(origin.x + points.first().x * scale, origin.y + points.first().y * scale)
        points.drop(1).forEach { lineTo(origin.x + it.x * scale, origin.y + it.y * scale) }
        close()
    }
