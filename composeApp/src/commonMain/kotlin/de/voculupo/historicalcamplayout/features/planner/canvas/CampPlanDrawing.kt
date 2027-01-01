package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.DragHints
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.SeamPole
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.assetDisplayLabel
import de.voculupo.historicalcamplayout.buildPngExportScene
import de.voculupo.historicalcamplayout.contains
import de.voculupo.historicalcamplayout.features.planner.state.OutlineOps
import de.voculupo.historicalcamplayout.features.planner.state.ZoneOps
import de.voculupo.historicalcamplayout.hasDefaultLabel
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private const val MAJOR_GRID_METERS = 5f
private const val EXPORT_DENSITY = 2f
private const val EXPORT_PADDING_METERS = 1f
private val GRID_INK = Color(0x1CFFFFFF)
private val GRID_MAJOR_INK = Color(0x40FFFFFF)
private val PARCEL_STRING = Color(0xEEF4EBD0)
internal val MEASURE_INK = Color(0xFF0F4C81)
private val SEAM_LOOP = Color(0xFFF1E3BE)
private val SEAM_POLE = Color(0xFF3B2A1A)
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
    planText: PlanText,
    selectedAssetIds: Set<String> = emptySet(),
    selectedRopeIndex: Int? = null,
    hardCollisionAssetIds: Set<String> = emptySet(),
    warningAssetIds: Set<String> = emptySet(),
    showNames: Boolean = true,
    /** What is around the site on the screen; not in exports, where it could be taken for real. */
    scenery: Scenery? = null,
    paths: List<Footfall> = campPaths(project, presetsById),
    backdrop: Backdrop? = null,
    /** On paper nobody can zoom in or tap, so there every tent has its name, even where it is crowded. */
    everyName: Boolean = false,
    /** What tents with people are called, see rememberTentNames. */
    tentNames: Map<String, String> = emptyMap(),
    /** How full the tents are, by id; they then say so instead of their size. */
    occupancy: Map<String, Occupancy> = emptyMap(),
) {
    val ppm = project.pixelsPerMeter
    val (width, height) = project.parcel
    val drawBackdrop: DrawScope.(Float, Offset) -> Unit = { groundPpm, groundOrigin ->
        // A brush of its own: they are not made for two threads, and the backdrop is painted in the background.
        drawGround(newGrassBrush(), groundPpm, groundOrigin)
        drawMeadowPatches(groundPpm, groundOrigin)
        drawMeadowDetails(groundPpm, groundOrigin)
        scenery?.let { drawScenery(it, groundPpm, groundOrigin) }
        // Without the road there is nothing outside the site that a path could lead to.
        drawCampPaths(
            if (scenery == null) {
                paths.filter { it.at.x in 0f..width && it.at.y in 0f..height && project.parcel.contains(it.at) }
            } else {
                paths
            },
            groundPpm,
            groundOrigin,
        )
    }
    if (backdrop == null) {
        drawBackdrop(ppm, origin)
    } else {
        val ground: DrawScope.(Float, Offset) -> Unit = { groundPpm, groundOrigin -> drawGround(grassBrush, groundPpm, groundOrigin) }
        with(backdrop) { draw(scenery to paths, ppm, origin, ground, drawBackdrop) }
    }
    drawVignette()
    drawGrid(project, origin)
    drawParcelBounds(project, origin)
    if (scenery != null) drawPennants(project, origin)
    project.blockZones.forEach { drawBlockZone(it, ppm, origin, planText) }
    val selectedGroupIds =
        project.assets
            .filter { it.id in selectedAssetIds }
            .mapNotNull { it.groupId }
            .toSet()
    val sails = sailOutlines(project.assets, presetsById)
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
            sails = sails,
        )
        if (asset.id in selectedAssetIds) drawAnchorSlots(asset, preset, ppm, origin)
        drawEntryArrow(asset, preset, ppm, origin)
    }
    drawSeamPoles(SailJoins.poles(project.assets, presetsById), ppm) { it.toOffsetPx(ppm, origin) }
    drawLabels(
        project,
        presetsById,
        presetNames,
        origin,
        showNames,
        everyName,
        selectedAssetIds,
        selectedGroupIds,
        planText,
        tentNames,
        occupancy,
    )
    drawParcelDimensionGuides(project, origin, planText)
}

/** Poles between joined sails, with the loops of both hanging over them. */
internal fun DrawScope.drawSeamPoles(
    poles: List<SeamPole>,
    pixelsPerMeter: Float,
    alpha: Float = 1f,
    toPx: (Vec2) -> Offset,
) {
    val reach = SailJoins.GAP_METERS * 1.5f
    poles.forEach { (at, across) ->
        val from = toPx(Vec2(at.x - across.x * reach, at.y - across.y * reach))
        val to = toPx(Vec2(at.x + across.x * reach, at.y + across.y * reach))
        drawLine(SEAM_LOOP, from, to, strokeWidth = (0.16f * pixelsPerMeter).coerceAtLeast(2f), alpha = alpha)
        drawCircle(SEAM_POLE, radius = (0.05f * pixelsPerMeter).coerceAtLeast(1.5f), center = toPx(at), alpha = alpha)
    }
}

/** Renders the whole plan off-screen in the canvas look, sized to fit every tent and rope. */
internal fun renderCampPng(
    project: PlannerProject,
    presets: List<TentPreset>,
    presetNames: Map<String, String>,
    fontFamilyResolver: FontFamily.Resolver,
    fontFamily: FontFamily,
    // Fixed, not the screen's: on a phone the labels would cover the plan.
    textDensity: Float = EXPORT_DENSITY,
    paddingMeters: Float = EXPORT_PADDING_METERS,
    everyName: Boolean = true,
    /** Empty where nobody's name should be seen. */
    tentNames: Map<String, String> = emptyMap(),
    /** False draws numbers only. */
    showNames: Boolean = true,
): ImageBitmap {
    val density = Density(textDensity)
    val frame = buildPngExportScene(project, presets, paddingMeters)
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
            grassBrush = newGrassBrush(),
            planText = PlanText(TextMeasurer(fontFamilyResolver, density, LayoutDirection.Ltr), fontFamily),
            everyName = everyName,
            tentNames = tentNames,
            showNames = showNames,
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

private fun PlanText.measureBold(
    text: String,
    color: Color,
) = measure(text, style = TextStyle(color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold))

/** A name plate: where it goes and what is written on it. */
private class NamePlate(
    val rect: Rect,
    val lines: List<TextLayoutResult>,
    val padY: Float,
    val selected: Boolean,
    val fill: Color = if (selected) SELECTION_PLATE else LABEL_PLATE,
    val ring: Color? = null,
)

/** How full a tent is in the night the plan shows, in the app language. */
internal data class Occupancy(
    /** "2 von 6" or "leer". */
    val text: String,
    val isUsed: Boolean,
    val isOverfull: Boolean,
)

/**
 * Names or numbers, above all tents so no neighbour covers them. The selection gets its spot first; the others
 * keep off the plates that are already there.
 */
private fun DrawScope.drawLabels(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
    presetNames: Map<String, String>,
    origin: Offset,
    showNames: Boolean,
    everyName: Boolean,
    selectedAssetIds: Set<String>,
    selectedGroupIds: Set<String>,
    planText: PlanText,
    tentNames: Map<String, String>,
    occupancy: Map<String, Occupancy>,
) {
    val ppm = project.pixelsPerMeter
    val plates = mutableListOf<NamePlate>()
    val badges = mutableListOf<Rect>()

    fun bodyOf(
        asset: PlacedAsset,
        preset: TentPreset,
    ): Rect {
        val box = GeometryEngine.assetBodyAabb(asset, preset)
        return Rect(origin.x + box.left * ppm, origin.y + box.top * ppm, origin.x + box.right * ppm, origin.y + box.bottom * ppm)
    }
    val bodies = project.assets.mapNotNull { asset -> presetsById[asset.presetId]?.let { asset.id to bodyOf(asset, it) } }.toMap()
    project.assets
        .mapIndexedNotNull { i, asset -> presetsById[asset.presetId]?.let { Triple(i + 1, asset, it) } }
        .sortedByDescending { (_, asset, _) -> asset.id in selectedAssetIds || asset.groupId in selectedGroupIds }
        .forEach { (number, asset, preset) ->
            val body = bodies.getValue(asset.id)
            val highlighted = asset.id in selectedAssetIds || (asset.groupId != null && asset.groupId in selectedGroupIds)
            val taken = plates.map { it.rect } + badges
            val full = occupancy[asset.id]
            val plate =
                if (full != null) {
                    val name = tentNames[asset.id] ?: asset.label.takeUnless { hasDefaultLabel(asset) || it == preset.name }
                    occupancyPlate(
                        name ?: number.toString(),
                        presetNames.getValue(preset.id).takeIf { name != null },
                        full,
                        body,
                        highlighted,
                        taken,
                        planText,
                    )
                } else if (showNames || highlighted) {
                    val type = presetNames.getValue(preset.id)
                    val name = tentNames[asset.id] ?: assetDisplayLabel(asset, type)
                    namePlate(
                        name,
                        type.takeIf { it != name },
                        preset,
                        body,
                        highlighted,
                        taken,
                        (bodies - asset.id).values,
                        planText,
                        always = highlighted || everyName,
                    )
                } else {
                    null
                }
            if (plate != null) {
                plates += plate
            } else {
                // Zoomed out there is no room for the name; the number is short enough, or else the tent speaks for itself.
                val center = GeometryEngine.metersToOffset(asset.position, ppm) + origin
                val badge = Rect(center, badgeRadius(body.minDimension))
                if (taken.none { it.overlaps(badge) }) {
                    drawNumberBadge(number, center, body.minDimension, planText)
                    badges += badge
                }
            }
        }
    plates.asReversed().forEach { plate ->
        drawRoundRect(
            color = plate.fill,
            topLeft = plate.rect.topLeft,
            size = plate.rect.size,
            cornerRadius = CornerRadius(plate.rect.height / 2f, plate.rect.height / 2f),
        )
        plate.ring?.let { ring ->
            drawRoundRect(
                color = ring,
                topLeft = plate.rect.topLeft,
                size = plate.rect.size,
                cornerRadius = CornerRadius(plate.rect.height / 2f, plate.rect.height / 2f),
                style = Stroke(1.5.dp.toPx()),
            )
        }
        var y = plate.rect.top + plate.padY
        plate.lines.forEach { line ->
            drawText(line, topLeft = Offset(plate.rect.center.x - line.size.width / 2f, y))
            y += line.size.height
        }
    }
}

/** Name, type if it has room, and "2 von 6" on the tent, dark when somebody sleeps there and light when it is empty; or beside it when that spot is taken. */
private fun DrawScope.occupancyPlate(
    name: String,
    type: String?,
    occupancy: Occupancy,
    body: Rect,
    selected: Boolean,
    taken: List<Rect>,
    planText: PlanText,
): NamePlate {
    val ink =
        when {
            selected -> LABEL_ON_SELECTION
            occupancy.isUsed -> BADGE_RING
            else -> LABEL_INK
        }
    val typeLine = type?.let { planText.measure(it, TextStyle(color = ink.copy(alpha = 0.75f), fontSize = 10.sp), maxLines = 1) }
    val lines =
        listOfNotNull(
            planText.measure(
                if (name.length > 30) name.take(29) + "…" else name,
                TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
            ),
            typeLine?.takeIf { selected || it.size.width <= body.width },
            planText.measure(occupancy.text, TextStyle(color = ink, fontSize = 11.sp), maxLines = 1),
        )
    val pad = Offset(10.dp.toPx(), 3.dp.toPx())
    val size = Size(lines.maxOf { it.size.width } + pad.x * 2f, lines.sumOf { it.size.height } + pad.y * 2f)
    val left = body.center.x - size.width / 2f
    val spots = listOf(body.center.y - size.height / 2f, body.bottom, body.top - size.height).map { Rect(Offset(left, it), size) }
    return NamePlate(
        rect = spots.firstOrNull { spot -> taken.none { it.overlaps(spot) } } ?: spots.first(),
        lines = lines,
        padY = pad.y,
        selected = selected,
        fill =
            if (selected) {
                SELECTION_PLATE
            } else if (occupancy.isUsed) {
                BADGE_FILL
            } else {
                LABEL_PLATE
            },
        ring = if (occupancy.isOverfull) SELECTION_PLATE else null,
    )
}

/**
 * Name and size on the tent when they fit on it; else the name alone, smaller, on it, below or above it,
 * where there is room with its [type]. That replaces the size: a tent called after its people is known by it.
 * so the plate does not hide a small tent. Null when that would be crowded, unless the name is wanted [always].
 */
private fun DrawScope.namePlate(
    name: String,
    type: String?,
    preset: TentPreset,
    body: Rect,
    selected: Boolean,
    taken: List<Rect>,
    otherTents: Collection<Rect>,
    planText: PlanText,
    always: Boolean,
): NamePlate? {
    val raw = name.trim()
    if (raw.isEmpty()) return null
    val label = if (raw.length > 30) raw.take(29) + "…" else raw
    val meta = "${"%.1f".format(preset.widthMeters)} × ${"%.1f".format(preset.heightMeters)} m"
    val ink = if (selected) LABEL_ON_SELECTION else LABEL_INK

    fun title(size: TextUnit) =
        planText.measure(
            label,
            TextStyle(color = ink, fontSize = size, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
        )

    fun plate(
        lines: List<TextLayoutResult>,
        pad: Offset,
        place: (Size) -> Offset,
    ): NamePlate {
        val size = Size(lines.maxOf { it.size.width } + pad.x * 2f, lines.sumOf { it.size.height } + pad.y * 2f)
        return NamePlate(Rect(place(size), size), lines, pad.y, selected)
    }

    fun onBody(size: Size) = Offset(body.center.x - size.width / 2f, body.center.y - size.height / 2f)

    fun fits(plate: NamePlate) = plate.rect.width <= body.width && plate.rect.height <= body.height
    val metaLine = planText.measure(type ?: meta, TextStyle(color = ink.copy(alpha = 0.75f), fontSize = 11.sp), maxLines = 1)
    val full = plate(listOf(title(13.sp), metaLine), Offset(10.dp.toPx(), 5.dp.toPx()), ::onBody)
    if (fits(full) && taken.none { it.overlaps(full.rect) }) return full
    val faint = TextStyle(color = ink.copy(alpha = 0.75f), fontSize = 9.sp)
    val typed = type?.let { listOf(title(10.sp), planText.measure(it, faint, maxLines = 1)) }
    val short = listOf(title(10.sp))
    val pad = Offset(6.dp.toPx(), 2.dp.toPx())
    val gap = 2.dp.toPx()

    fun small(lines: List<TextLayoutResult>): NamePlate? {
        val centred = plate(lines, pad, ::onBody)
        val spots =
            listOfNotNull(
                centred.takeIf(::fits),
                plate(lines, pad) { Offset(body.center.x - it.width / 2f, body.bottom + gap) },
                plate(lines, pad) { Offset(body.center.x - it.width / 2f, body.top - gap - it.height) },
            )
        val free = spots.firstOrNull { spot -> taken.none { it.overlaps(spot.rect) } }
        if (selected) return free ?: centred
        // Beside its own tent a name must not lie on another one, which would then seem to be called that.
        val clear = free?.takeIf { plate -> plate === centred || otherTents.none { it.overlaps(plate.rect) } }
        return clear?.takeIf { always || it.rect.width <= body.width * MAX_PLATE_TO_TENT }
    }
    return typed?.let(::small) ?: small(short) ?: plate(short, pad, ::onBody).takeIf { always }
}

/** How much wider than its tent a name may be; beyond that the names say more about each other than about the tents. */
private const val MAX_PLATE_TO_TENT = 2.5f

private fun DrawScope.badgeRadius(tentPx: Float) = (tentPx * 0.4f).coerceIn(6.dp.toPx(), 12.dp.toPx())

/** Numbered round badge for a tent while the plan shows numbers instead of names; shrinks on small tents. */
private fun DrawScope.drawNumberBadge(
    number: Int,
    center: Offset,
    tentPx: Float,
    planText: PlanText,
) {
    val full = 12.dp.toPx()
    val radius = badgeRadius(tentPx)
    drawCircle(BADGE_FILL, radius = radius, center = center)
    drawCircle(BADGE_RING, radius = radius, center = center, style = Stroke(1.5.dp.toPx() * radius / full))
    val layout =
        planText.measure(
            "$number",
            style = TextStyle(color = BADGE_RING, fontSize = 12.sp * (radius / full), fontWeight = FontWeight.Bold),
        )
    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
}

/** Small arrow just outside the entry, pointing out of the tent. */
internal fun DrawScope.drawEntryArrow(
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

internal fun DrawScope.drawGrid(
    project: PlannerProject,
    origin: Offset,
) = if (project.parcel.isRectangle) {
    drawGridLines(project, origin)
} else {
    clipPath(polygonPath(project.parcel.corners, origin, project.pixelsPerMeter)) { drawGridLines(project, origin) }
}

private fun DrawScope.drawGridLines(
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

internal fun DrawScope.drawParcelBounds(
    project: PlannerProject,
    origin: Offset,
) {
    val site = polygonPath(project.parcel.outline, origin, project.pixelsPerMeter)
    // Fresh meadow inside, marked out with a taut light string and corner stakes.
    drawPath(site, color = Color(0x1AFFF8DC))
    translate(1f, 1.5f) { drawPath(site, color = Color(0x55000000), style = Stroke(width = 2f)) }
    drawPath(site, color = PARCEL_STRING, style = Stroke(width = 2f))
    project.parcel.outline.forEach {
        val stake = it.toOffsetPx(project.pixelsPerMeter, origin)
        drawCircle(STAKE, radius = (project.pixelsPerMeter * 0.12f).coerceIn(2f, 4f), center = stake)
    }
}

/** Grass that moves and zooms with the plan. */
internal fun DrawScope.drawGround(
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
}

/** Darker towards the screen edges. */
private fun DrawScope.drawVignette() =
    drawRect(
        Brush.radialGradient(
            0.5f to Color.Transparent,
            1f to Color(0x55142008),
            center = center,
            radius = maxOf(size.width, size.height) * 0.75f,
        ),
    )

internal fun DrawScope.drawBlockZone(
    zone: BlockZone,
    pixelsPerMeter: Float,
    origin: Offset,
    /** Null where a name would not fit. */
    planText: PlanText?,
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
        if (planText != null && zone.label.isNotBlank()) {
            val layout = planText.measure(zone.label, style = TextStyle(color = Color(0xFFF4EBD0), fontSize = 12.sp))
            drawText(layout, topLeft = Offset(centre.x - layout.size.width / 2f, centre.y + r + 2f))
        }
        return
    }
    val area = polygonPath(zone.points, origin, pixelsPerMeter)
    val light = zone.kind == FreeAreaKind.CUSTOM
    if (light) {
        // Kept free on purpose, not forbidden: light instead of red.
        drawPath(area, color = Color(0x66F4EBD0))
        drawPath(area, color = Color(0xCCF4EBD0), style = Stroke(1.5.dp.toPx()))
    } else {
        drawPath(area, color = Color(0x66AA0000))
    }
    if (planText == null || zone.label.isBlank()) return
    val style = TextStyle(color = Color(if (light) 0xFF3A0E05 else 0xFFFFF8E6), fontSize = 12.sp, fontWeight = FontWeight.Medium)
    val layout = planText.measure(zone.label, style = style)
    drawText(layout, topLeft = Offset(centre.x - layout.size.width / 2f, centre.y - layout.size.height / 2f))
}

/** Width above and depth left of the parcel, with end ticks and the length in metres. */
private fun DrawScope.drawParcelDimensionGuides(
    project: PlannerProject,
    origin: Offset,
    planText: PlanText,
) {
    val widthPx = project.parcel.widthMeters * project.pixelsPerMeter
    val heightPx = project.parcel.heightMeters * project.pixelsPerMeter
    val guide = Color(0xAA4A5A4A)
    val text = Color(0xFF2F261A)
    val plate = Color(0xDDF2EADB)

    val widthLabel = planText.measureBold("${"%.1f".format(project.parcel.widthMeters)} m", text)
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
    val heightLabel = planText.measureBold("${"%.1f".format(project.parcel.heightMeters)} m", text)
    // Upright beside the guide line, on the side away from the tents.
    val half = heightLabel.size.height / 2f + 3f
    val center = Offset((leftX - half).coerceAtLeast(half), origin.y + heightPx / 2f)
    rotate(-90f, center) {
        drawTag(heightLabel, Offset(center.x - heightLabel.size.width / 2f, center.y - heightLabel.size.height / 2f), plate)
    }
}

internal fun DrawScope.drawMeasurement(
    pixelsPerMeter: Float,
    start: Vec2?,
    end: Vec2?,
    origin: Offset,
    planText: PlanText,
) {
    if (start == null || end == null) return
    val s = start.toOffsetPx(pixelsPerMeter, origin)
    val e = end.toOffsetPx(pixelsPerMeter, origin)
    drawLine(MEASURE_INK, s, e, strokeWidth = 3f)
    drawCircle(MEASURE_INK, center = s, radius = 5f)
    drawCircle(MEASURE_INK, center = e, radius = 5f)
    val mid = Offset((s.x + e.x) / 2f, (s.y + e.y) / 2f)
    val label = planText.measureBold("${"%.2f".format(GeometryEngine.distance(start, end))} m", MEASURE_INK)
    drawTag(label, Offset(mid.x - label.size.width / 2f, mid.y - label.size.height - 5f), Color(0xE7EAF4FF))
}

internal val ZONE_INK = Color(0xFFAA3333)
private val GUIDE_INK = Color(0xFFFFE08A)

/** Sides shorter than this on the screen get no handle in their middle, or it would lie on those of the corners. */
internal const val MIN_SIDE_FOR_HANDLE_DP = 56f

/** Corners to drag, smaller handles on the sides that become new corners, and the length of every side. */
internal fun DrawScope.drawOutlineHandles(
    points: List<Vec2>,
    pixelsPerMeter: Float,
    origin: Offset,
    planText: PlanText,
) {
    drawPath(polygonPath(points, origin, pixelsPerMeter), color = SELECTION_PLATE, style = Stroke(2.dp.toPx()))
    OutlineOps.middles(points).forEachIndexed { i, middle ->
        val from = points[i]
        val to = points[(i + 1) % points.size]
        val meters = GeometryEngine.distance(from, to)
        if (meters * pixelsPerMeter < MIN_SIDE_FOR_HANDLE_DP.dp.toPx()) return@forEachIndexed
        val at = middle.toOffsetPx(pixelsPerMeter, origin)
        drawCircle(LABEL_PLATE, radius = 5.dp.toPx(), center = at)
        drawCircle(LABEL_ON_SELECTION, radius = 5.dp.toPx(), center = at, style = Stroke(1.5.dp.toPx()))
        val label = planText.measureBold("${"%.1f".format(meters)} m", LABEL_INK)
        // On the inner side of the line, where the plan's own measures are not.
        val across = Vec2(-(to.y - from.y) / meters, (to.x - from.x) / meters)
        val inward = if (Polygons.pointInPolygon(Vec2(middle.x + across.x * 0.05f, middle.y + across.y * 0.05f), points)) 1f else -1f
        val reach = 12.dp.toPx() + (abs(across.x) * label.size.width + abs(across.y) * label.size.height) / 2f
        val centre = at + Offset(across.x, across.y) * (inward * reach)
        drawTag(label, centre - Offset(label.size.width / 2f, label.size.height / 2f), LABEL_PLATE)
    }
    points.forEach { drawCornerHandle(it.toOffsetPx(pixelsPerMeter, origin)) }
}

private fun DrawScope.drawCornerHandle(center: Offset) {
    drawCircle(SELECTION_PLATE, radius = 7.dp.toPx(), center = center)
    drawCircle(LABEL_ON_SELECTION, radius = 7.dp.toPx(), center = center, style = Stroke(1.5.dp.toPx()))
}

/** Outline and, where it can be resized, the corners of the selected zone. */
internal fun DrawScope.drawZoneSelection(
    zone: BlockZone,
    pixelsPerMeter: Float,
    origin: Offset,
    planText: PlanText,
) {
    if (zone.points.size < 3) return
    if (zone.freeForm) return drawOutlineHandles(zone.points, pixelsPerMeter, origin, planText)
    drawPath(polygonPath(zone.points, origin, pixelsPerMeter), color = SELECTION_PLATE, style = Stroke(2.dp.toPx()))
    ZoneOps.corners(zone).forEach { drawCornerHandle(it.toOffsetPx(pixelsPerMeter, origin)) }
}

/** The zone as it would be, with its size. */
internal fun DrawScope.drawZonePreview(
    a: Vec2,
    b: Vec2,
    pixelsPerMeter: Float,
    origin: Offset,
    planText: PlanText,
) {
    val box = Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
    val topLeft = Vec2(box.left, box.top).toOffsetPx(pixelsPerMeter, origin)
    val size = Size(box.width * pixelsPerMeter, box.height * pixelsPerMeter)
    drawRect(Color(0x66AA0000), topLeft, size)
    drawRect(ZONE_INK, topLeft, size, style = Stroke(2.dp.toPx()))
    val label = planText.measureBold("${"%.1f".format(box.width)} × ${"%.1f".format(box.height)} m", Color(0xFF3A0E05))
    drawTag(label, Offset(topLeft.x + (size.width - label.size.width) / 2f, topLeft.y - label.size.height - 6f), Color(0xE7F2EADB))
}

internal fun DrawScope.drawSelectionFrame(
    a: Vec2,
    b: Vec2,
    pixelsPerMeter: Float,
    origin: Offset,
) {
    val from = a.toOffsetPx(pixelsPerMeter, origin)
    val to = b.toOffsetPx(pixelsPerMeter, origin)
    val topLeft = Offset(minOf(from.x, to.x), minOf(from.y, to.y))
    val size = Size(abs(from.x - to.x), abs(from.y - to.y))
    drawRect(SELECTION_PLATE.copy(alpha = 0.2f), topLeft, size)
    drawRect(SELECTION_PLATE, topLeft, size, style = Stroke(1.5.dp.toPx()))
}

/** While tents are moved: the lines they align with, across the site, and the gaps to the nearest neighbours. */
internal fun DrawScope.drawDragHints(
    hints: DragHints,
    project: PlannerProject,
    origin: Offset,
    planText: PlanText,
) {
    val ppm = project.pixelsPerMeter
    val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))

    fun guide(
        from: Vec2,
        to: Vec2,
    ) = drawLine(GUIDE_INK, from.toOffsetPx(ppm, origin), to.toOffsetPx(ppm, origin), 1.5.dp.toPx(), pathEffect = dashes)
    hints.guideX?.let { guide(Vec2(it, 0f), Vec2(it, project.parcel.heightMeters)) }
    hints.guideY?.let { guide(Vec2(0f, it), Vec2(project.parcel.widthMeters, it)) }
    hints.gaps.forEach { drawMeasurement(ppm, it.from, it.to, origin, planText) }
}
