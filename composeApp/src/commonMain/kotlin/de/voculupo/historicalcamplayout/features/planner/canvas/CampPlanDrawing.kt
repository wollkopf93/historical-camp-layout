package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.assetDisplayLabel
import de.voculupo.historicalcamplayout.buildPngExportScene
import kotlin.math.ceil
import kotlin.math.floor

private const val MAJOR_GRID_METERS = 5f
private const val EXPORT_DENSITY = 2f
private val GRID_INK = Color(0x1CFFFFFF)
private val GRID_MAJOR_INK = Color(0x40FFFFFF)
private val PARCEL_STRING = Color(0xEEF4EBD0)
private val MEASURE_INK = Color(0xFF0F4C81)
private val LABEL_INK = Color(0xFF1F231D)
private val LABEL_PLATE = Color(0xE6EFEBDD)
private val LABEL_ON_SELECTION = Color(0xFF1B1405)
private val SELECTION_PLATE = Color(0xFFE3A93B)
private val BADGE_FILL = Color(0xF0171A15)
private val BADGE_RING = Color(0xFFEFEBDD)

/** The plan as the canvas shows it; the PNG export draws the same thing without selection or warnings. */
internal fun DrawScope.drawCampPlan(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
    presetNames: Map<String, String>,
    hiddenRopeIndices: Map<String, Set<Int>>,
    origin: Offset,
    grassBrush: Brush,
    textMeasurer: TextMeasurer,
    selectedAssetIds: Set<String> = emptySet(),
    selectedRopeIndex: Int? = null,
    hardCollisionAssetIds: Set<String> = emptySet(),
    warningAssetIds: Set<String> = emptySet(),
    showNames: Boolean = true,
) {
    val ppm = project.pixelsPerMeter
    val numbers = project.assets.withIndex().associate { (i, a) -> a.id to i + 1 }
    drawGround(grassBrush, ppm, origin)
    drawGrid(project, origin)
    drawParcelBounds(project, origin)
    project.blockZones.forEach { drawBlockZone(it, ppm, origin, textMeasurer) }
    val selectedGroupIds =
        project.assets
            .filter { it.id in selectedAssetIds }
            .mapNotNull { it.groupId }
            .toSet()
    // Low tents first, so a sail's canopy covers what stands under it.
    project.assets.sortedBy { it.heightRange.maxMeters }.forEach { asset ->
        val preset = presetsById[asset.presetId] ?: return@forEach
        val highlighted = asset.id in selectedAssetIds || (asset.groupId != null && asset.groupId in selectedGroupIds)
        drawAsset(
            asset,
            preset,
            ppm,
            highlighted,
            asset.id in warningAssetIds,
            asset.id in hardCollisionAssetIds,
            origin,
            selectedRopeIndex.takeIf { asset.id in selectedAssetIds },
            hiddenRopeIndices[asset.id].orEmpty(),
        )
        if (asset.id in selectedAssetIds) drawAnchorSlots(asset, preset, ppm, origin)
        drawEntryArrow(asset, preset, ppm, origin)
        if (showNames || highlighted) {
            drawAssetLabel(asset, preset, presetNames.getValue(preset.id), ppm, origin, highlighted, textMeasurer)
        } else {
            drawNumberBadge(numbers.getValue(asset.id), GeometryEngine.metersToOffset(asset.position, ppm) + origin, textMeasurer)
        }
    }
    drawParcelDimensionGuides(project, origin, textMeasurer)
}

/** Renders the whole plan off-screen in the canvas look, sized to fit every tent and rope. */
internal fun renderCampPng(
    project: PlannerProject,
    presets: List<TentPreset>,
    presetNames: Map<String, String>,
    fontFamilyResolver: FontFamily.Resolver,
): ImageBitmap {
    // Fixed, not the screen's: on a phone the labels would cover the plan.
    val density = Density(EXPORT_DENSITY)
    val frame = buildPngExportScene(project, presets)
    val image = ImageBitmap(frame.widthPx, frame.heightPx)
    val scaled = project.copy(pixelsPerMeter = frame.pixelsPerMeter)
    val size = Size(frame.widthPx.toFloat(), frame.heightPx.toFloat())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), size) {
        drawCampPlan(
            project = scaled,
            presetsById = presets.associateBy { it.id },
            presetNames = presetNames,
            hiddenRopeIndices = SailJoins.hiddenRopeIndices(scaled, presets),
            origin = frame.parcel.topLeft,
            grassBrush = ShaderBrush(ImageShader(grassTexture(), TileMode.Repeated, TileMode.Repeated)),
            textMeasurer = TextMeasurer(fontFamilyResolver, density, LayoutDirection.Ltr),
        )
    }
    return image
}

/** Text on a rounded plate; [pad] is the plate's margin around the text. */
private fun DrawScope.drawTag(
    layout: TextLayoutResult,
    topLeft: Offset,
    plate: Color,
    pad: Offset = Offset(6f, 3f),
) {
    drawRoundRect(
        color = plate,
        topLeft = topLeft - pad,
        size = Size(layout.size.width + pad.x * 2f, layout.size.height + pad.y * 2f),
        cornerRadius = CornerRadius(6f, 6f),
    )
    drawText(layout, topLeft = topLeft)
}

private fun TextMeasurer.measureBold(
    text: String,
    color: Color,
) = measure(AnnotatedString(text), style = TextStyle(color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold))

private fun DrawScope.drawAssetLabel(
    asset: PlacedAsset,
    preset: TentPreset,
    presetName: String,
    pixelsPerMeter: Float,
    origin: Offset,
    selected: Boolean,
    textMeasurer: TextMeasurer,
) {
    val raw = assetDisplayLabel(asset, presetName).trim()
    if (raw.isEmpty()) return
    val label = if (raw.length > 30) raw.take(29) + "…" else raw
    val meta = "${"%.1f".format(preset.widthMeters)} × ${"%.1f".format(preset.heightMeters)} m"
    val center = GeometryEngine.metersToOffset(asset.position, pixelsPerMeter) + origin
    val ink = if (selected) LABEL_ON_SELECTION else LABEL_INK
    val titleLayout =
        textMeasurer.measure(AnnotatedString(label), style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
    val metaLayout = textMeasurer.measure(AnnotatedString(meta), style = TextStyle(color = ink.copy(alpha = 0.75f), fontSize = 11.sp))
    val textWidth = maxOf(titleLayout.size.width, metaLayout.size.width)
    val totalTextHeight = titleLayout.size.height + metaLayout.size.height
    val topLeft = Offset(center.x - textWidth / 2f, center.y - totalTextHeight / 2f)
    val padX = 10.dp.toPx()
    val padY = 5.dp.toPx()
    val plateHeight = totalTextHeight + padY * 2f
    drawRoundRect(
        color = if (selected) SELECTION_PLATE else LABEL_PLATE,
        topLeft = Offset(topLeft.x - padX, topLeft.y - padY),
        size = Size(textWidth + padX * 2f, plateHeight),
        cornerRadius = CornerRadius(plateHeight / 2f, plateHeight / 2f),
    )
    drawText(titleLayout, topLeft = Offset(center.x - titleLayout.size.width / 2f, topLeft.y))
    drawText(metaLayout, topLeft = Offset(center.x - metaLayout.size.width / 2f, topLeft.y + titleLayout.size.height))
}

/** Numbered round badge for a tent while the plan shows numbers instead of names. */
private fun DrawScope.drawNumberBadge(
    number: Int,
    center: Offset,
    textMeasurer: TextMeasurer,
) {
    val radius = 12.dp.toPx()
    drawCircle(BADGE_FILL, radius = radius, center = center)
    drawCircle(BADGE_RING, radius = radius, center = center, style = Stroke(1.5.dp.toPx()))
    val layout =
        textMeasurer.measure(
            AnnotatedString("$number"),
            style = TextStyle(color = BADGE_RING, fontSize = 12.sp, fontWeight = FontWeight.Bold),
        )
    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
}

/** Small arrow just outside the entry, pointing out of the tent. */
private fun DrawScope.drawEntryArrow(
    asset: PlacedAsset,
    preset: TentPreset,
    pixelsPerMeter: Float,
    origin: Offset,
) {
    val (entry, out) = GeometryEngine.entryWorld(asset, preset) ?: return
    val side = Vec2(-out.y, out.x)

    fun px(
        along: Float,
        across: Float,
    ) = Vec2(entry.x + out.x * along + side.x * across, entry.y + out.y * along + side.y * across)
    drawPath(polygonPath(listOf(px(0.75f, 0f), px(0.2f, 0.35f), px(0.2f, -0.35f)), origin, pixelsPerMeter), color = Color(0xDD3A0E05))
}

private fun DrawScope.drawAnchorSlots(
    asset: PlacedAsset,
    preset: TentPreset,
    pixelsPerMeter: Float,
    origin: Offset,
) {
    val center = GeometryEngine.metersToOffset(asset.position, pixelsPerMeter) + origin
    rotate(asset.rotationDeg, center) {
        GeometryEngine.anchorSlotsForPreset(preset).forEach { slot ->
            drawCircle(
                color = Color(0xFF8C2F1E).copy(alpha = 0.55f),
                center = Offset(center.x + slot.x * pixelsPerMeter, center.y + slot.y * pixelsPerMeter),
                radius = 3f,
            )
        }
    }
}

private fun DrawScope.drawGrid(
    project: PlannerProject,
    origin: Offset,
) {
    val ppm = project.pixelsPerMeter
    val widthPx = project.parcel.widthMeters * ppm
    val heightPx = project.parcel.heightMeters * ppm

    // Lines only inside the parcel and on screen; index-based so long rows don't drift from float sums.
    fun lines(
        stepMeters: Float,
        color: Color,
        strokePx: Float,
    ) {
        val step = stepMeters * ppm
        if (step <= 0f) return
        val firstX = maxOf(1, ceil(-origin.x / step).toInt())
        val lastX = minOf(ceil(widthPx / step).toInt() - 1, floor((size.width - origin.x) / step).toInt())
        for (i in firstX..lastX) {
            val x = origin.x + i * step
            drawLine(color, Offset(x, origin.y), Offset(x, origin.y + heightPx), strokePx)
        }
        val firstY = maxOf(1, ceil(-origin.y / step).toInt())
        val lastY = minOf(ceil(heightPx / step).toInt() - 1, floor((size.height - origin.y) / step).toInt())
        for (i in firstY..lastY) {
            val y = origin.y + i * step
            drawLine(color, Offset(origin.x, y), Offset(origin.x + widthPx, y), strokePx)
        }
    }
    // Fine lines fade out between 8 and 20 px apart, so zoomed out only the 5 m lines remain to count by.
    val minorAlpha = ((project.gridMeters * ppm - 8f) / 12f).coerceIn(0f, 1f)
    if (minorAlpha > 0f) lines(project.gridMeters, GRID_INK.copy(alpha = GRID_INK.alpha * minorAlpha), 1f)
    lines(MAJOR_GRID_METERS, GRID_MAJOR_INK, 1.5f)
}

private fun DrawScope.drawParcelBounds(
    project: PlannerProject,
    origin: Offset,
) {
    val w = project.parcel.widthMeters * project.pixelsPerMeter
    val h = project.parcel.heightMeters * project.pixelsPerMeter
    // Fresh meadow inside, marked out with a taut light string and corner stakes.
    drawRect(color = Color(0x1AFFF8DC), topLeft = origin, size = Size(w, h))
    drawRect(color = Color(0x55000000), topLeft = origin + Offset(1f, 1.5f), size = Size(w, h), style = Stroke(width = 2f))
    drawRect(color = PARCEL_STRING, topLeft = origin, size = Size(w, h), style = Stroke(width = 2f))
    listOf(origin, origin + Offset(w, 0f), origin + Offset(0f, h), origin + Offset(w, h)).forEach {
        drawCircle(STAKE, radius = 4f, center = it)
    }
}

/** Grass that moves and zooms with the plan, darker towards the screen edges. */
private fun DrawScope.drawGround(
    brush: Brush,
    pixelsPerMeter: Float,
    origin: Offset,
) {
    val k = (pixelsPerMeter * GRASS_TILE_METERS / GRASS_TILE_PX).coerceIn(0.6f, 2f)
    val tile = GRASS_TILE_PX * k
    val shift = Offset(((origin.x % tile) + tile) % tile, ((origin.y % tile) + tile) % tile)
    translate(shift.x - tile, shift.y - tile) {
        scale(k, pivot = Offset.Zero) {
            drawRect(brush, size = Size((size.width + tile * 2) / k, (size.height + tile * 2) / k))
        }
    }
    drawRect(
        Brush.radialGradient(
            0.5f to Color.Transparent,
            1f to Color(0x55142008),
            center = center,
            radius = maxOf(size.width, size.height) * 0.75f,
        ),
    )
}

private fun DrawScope.drawBlockZone(
    zone: BlockZone,
    pixelsPerMeter: Float,
    origin: Offset,
    textMeasurer: TextMeasurer,
) {
    if (zone.points.size < 3) return
    val centre =
        Offset(
            origin.x + zone.points
                .map { it.x }
                .average()
                .toFloat() * pixelsPerMeter,
            origin.y + zone.points
                .map { it.y }
                .average()
                .toFloat() * pixelsPerMeter,
        )
    if (zone.kind == FreeAreaKind.FIRE) {
        val r = zone.points.maxOf { (it.toOffsetPx(pixelsPerMeter, origin) - centre).getDistance() }
        drawCampfire(centre, r)
        if (zone.label.isNotBlank()) {
            val layout = textMeasurer.measure(AnnotatedString(zone.label), style = TextStyle(color = Color(0xFFF4EBD0), fontSize = 12.sp))
            drawText(layout, topLeft = Offset(centre.x - layout.size.width / 2f, centre.y + r + 2f))
        }
        return
    }
    drawPath(polygonPath(zone.points, origin, pixelsPerMeter), color = Color(0x66AA0000))
    if (zone.label.isBlank()) return
    val style = TextStyle(color = Color(0xFF3A0E05), fontSize = 12.sp, fontWeight = FontWeight.Medium)
    val layout = textMeasurer.measure(AnnotatedString(zone.label), style = style)
    drawText(layout, topLeft = Offset(centre.x - layout.size.width / 2f, centre.y - layout.size.height / 2f))
}

/** Width above and depth left of the parcel, with end ticks and the length in metres. */
private fun DrawScope.drawParcelDimensionGuides(
    project: PlannerProject,
    origin: Offset,
    textMeasurer: TextMeasurer,
) {
    val widthPx = project.parcel.widthMeters * project.pixelsPerMeter
    val heightPx = project.parcel.heightMeters * project.pixelsPerMeter
    val guide = Color(0xAA4A5A4A)
    val text = Color(0xFF2F261A)
    val plate = Color(0xDDF2EADB)

    val widthLabel = textMeasurer.measureBold("${"%.1f".format(project.parcel.widthMeters)} m", text)
    // The width label sits above the guide line; keep it inside the image when the parcel touches the top edge.
    val topY = (origin.y - 20f).coerceAtLeast(widthLabel.size.height + 8f)
    drawLine(guide, Offset(origin.x, topY), Offset(origin.x + widthPx, topY), 2f)
    drawLine(guide, Offset(origin.x, topY - 6f), Offset(origin.x, topY + 6f), 2f)
    drawLine(guide, Offset(origin.x + widthPx, topY - 6f), Offset(origin.x + widthPx, topY + 6f), 2f)
    drawTag(widthLabel, Offset(origin.x + widthPx / 2f - widthLabel.size.width / 2f, topY - widthLabel.size.height - 1f), plate)

    val leftX = (origin.x - 20f).coerceAtLeast(8f)
    drawLine(guide, Offset(leftX, origin.y), Offset(leftX, origin.y + heightPx), 2f)
    drawLine(guide, Offset(leftX - 6f, origin.y), Offset(leftX + 6f, origin.y), 2f)
    drawLine(guide, Offset(leftX - 6f, origin.y + heightPx), Offset(leftX + 6f, origin.y + heightPx), 2f)
    val heightLabel = textMeasurer.measureBold("${"%.1f".format(project.parcel.heightMeters)} m", text)
    drawTag(heightLabel, Offset(leftX + 12f, origin.y + heightPx / 2f - heightLabel.size.height / 2f), plate)
}

internal fun DrawScope.drawMeasurement(
    pixelsPerMeter: Float,
    start: Vec2?,
    end: Vec2?,
    origin: Offset,
    textMeasurer: TextMeasurer,
) {
    if (start == null || end == null) return
    val s = start.toOffsetPx(pixelsPerMeter, origin)
    val e = end.toOffsetPx(pixelsPerMeter, origin)
    drawLine(MEASURE_INK, s, e, strokeWidth = 3f)
    drawCircle(MEASURE_INK, center = s, radius = 5f)
    drawCircle(MEASURE_INK, center = e, radius = 5f)
    val mid = Offset((s.x + e.x) / 2f, (s.y + e.y) / 2f)
    val label = textMeasurer.measureBold("${"%.2f".format(GeometryEngine.distance(start, end))} m", MEASURE_INK)
    drawTag(label, Offset(mid.x - label.size.width / 2f, mid.y - label.size.height - 5f), Color(0xE7EAF4FF))
}
