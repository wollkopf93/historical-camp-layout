package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayoutResult
import de.voculupo.historicalcamplayout.features.planner.state.BlockKey
import de.voculupo.historicalcamplayout.features.planner.state.LayoutBlock
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.visitors
import org.jetbrains.compose.resources.stringResource
import kotlin.math.min

/** Scaled parcel with the draft; drag a block (sails / open area) to pin it somewhere else. */
@Composable
internal fun AutoSetupPreview(
    result: AutoLayoutResult,
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    userZones: List<BlockZone>,
    onChange: (AutoSetupRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val visitors = stringResource(Res.string.visitors)
    val colors = MaterialTheme.colorScheme
    var dragged by remember { mutableStateOf<LayoutBlock?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    val current by rememberUpdatedState(result)
    val currentReq by rememberUpdatedState(req)
    val parcel = req.parcel
    Canvas(
        modifier =
            modifier
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            val p = currentReq.parcel
                            val m =
                                Vec2(
                                    pos.x / scale - originX(size.width.toFloat(), scale, p),
                                    pos.y / scale - originY(size.height.toFloat(), scale, p),
                                )
                            dragged =
                                current.blocks.lastOrNull {
                                    m.x in it.bounds.left..it.bounds.right && m.y in it.bounds.top..it.bounds.bottom
                                }
                            dragOffset = Offset.Zero
                        },
                        onDrag = { change, amount ->
                            if (dragged != null) {
                                change.consume()
                                dragOffset += amount / scale
                            }
                        },
                        onDragEnd = {
                            dragged?.let { block ->
                                onChange(currentReq.pinned(block.key, Vec2(block.anchor.x + dragOffset.x, block.anchor.y + dragOffset.y)))
                            }
                            dragged = null
                        },
                        onDragCancel = { dragged = null },
                    )
                },
    ) {
        scale = min(size.width / parcel.widthMeters, size.height / parcel.heightMeters)
        val ox = originX(size.width, scale, parcel)
        val oy = originY(size.height, scale, parcel)

        fun px(
            p: Vec2,
            shift: Offset = Offset.Zero,
        ) = Offset((p.x + ox + shift.x) * scale, (p.y + oy + shift.y) * scale)

        fun poly(
            points: List<Vec2>,
            shift: Offset,
        ) = Path().apply {
            points.forEachIndexed { i, p -> px(p, shift).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            close()
        }
        val moving = dragged
        val parcelSize = Size(parcel.widthMeters * scale, parcel.heightMeters * scale)
        drawRect(colors.surfaceVariant, topLeft = px(Vec2(0f, 0f)), size = parcelSize)
        drawRect(colors.outline, topLeft = px(Vec2(0f, 0f)), size = parcelSize, style = Stroke(2f))
        val (a, b) =
            when (req.visitorSide) {
                VisitorSide.TOP -> Vec2(0f, 0f) to Vec2(parcel.widthMeters, 0f)
                VisitorSide.BOTTOM -> Vec2(0f, parcel.heightMeters) to Vec2(parcel.widthMeters, parcel.heightMeters)
                VisitorSide.LEFT -> Vec2(0f, 0f) to Vec2(0f, parcel.heightMeters)
                VisitorSide.RIGHT -> Vec2(parcel.widthMeters, 0f) to Vec2(parcel.widthMeters, parcel.heightMeters)
            }
        drawLine(colors.tertiary, px(a), px(b), strokeWidth = 6f)
        val label = textMeasurer.measure(AnnotatedString(visitors), TextStyle(color = colors.tertiary, fontSize = 12.sp))
        val mid = px(Vec2((a.x + b.x) / 2, (a.y + b.y) / 2))
        drawText(
            label,
            topLeft =
                Offset(
                    (mid.x - label.size.width / 2).coerceIn(0f, (size.width - label.size.width).coerceAtLeast(0f)),
                    (mid.y - label.size.height / 2).coerceIn(0f, (size.height - label.size.height).coerceAtLeast(0f)),
                ),
        )
        userZones.filter { it.points.size >= 3 }.forEach { drawPath(poly(it.points, Offset.Zero), Color(0x55666666)) }
        result.zones.forEach { zone ->
            val shift = if (moving != null && zone.id in moving.zoneIds) dragOffset else Offset.Zero
            drawPath(poly(zone.points, shift), Color(0x66AA0000))
            if (zone.label.isNotBlank()) {
                val t = textMeasurer.measure(AnnotatedString(zone.label), TextStyle(color = colors.onSurface, fontSize = 10.sp))
                val c =
                    px(
                        Vec2(
                            zone.points
                                .map { it.x }
                                .average()
                                .toFloat(),
                            zone.points
                                .map { it.y }
                                .average()
                                .toFloat(),
                        ),
                        shift,
                    )
                drawText(t, topLeft = Offset(c.x - t.size.width / 2, c.y - t.size.height / 2))
            }
        }
        (result.kept + result.assets).forEach { asset ->
            val preset = presetsById[asset.presetId] ?: return@forEach
            val shift = if (moving != null && asset.id in moving.assetIds) dragOffset else Offset.Zero
            val path = poly(GeometryEngine.assetWorldOutline(asset, preset), shift)
            val sail = GeometryEngine.isSunSailPreset(preset)
            drawPath(path, if (sail) Color(0x88D9B97A) else Color(0xFF7A5C3E))
            drawPath(path, colors.onSurface.copy(alpha = 0.6f), style = Stroke(1.2f))
            GeometryEngine.entryWorld(asset, preset)?.let { (entry, out) ->
                val tip = Vec2(entry.x + out.x * 0.9f, entry.y + out.y * 0.9f)
                val l = Vec2(entry.x + out.x * 0.2f - out.y * 0.45f, entry.y + out.y * 0.2f + out.x * 0.45f)
                val r = Vec2(entry.x + out.x * 0.2f + out.y * 0.45f, entry.y + out.y * 0.2f - out.x * 0.45f)
                drawPath(poly(listOf(tip, l, r), shift), colors.primary)
            }
        }
    }
}

private fun originX(
    widthPx: Float,
    scale: Float,
    parcel: Parcel,
) = (widthPx / scale - parcel.widthMeters) / 2f

private fun originY(
    heightPx: Float,
    scale: Float,
    parcel: Parcel,
) = (heightPx / scale - parcel.heightMeters) / 2f

private fun AutoSetupRequest.pinned(
    key: BlockKey,
    pin: Vec2,
): AutoSetupRequest =
    if (key.isRing) {
        val pins = clusterPins + List((key.index + 1 - clusterPins.size).coerceAtLeast(0)) { null }
        copy(clusterPins = pins.replaced(key.index, pin))
    } else {
        copy(freeAreas = freeAreas.replaced(key.index, freeAreas[key.index].copy(position = pin)))
    }
