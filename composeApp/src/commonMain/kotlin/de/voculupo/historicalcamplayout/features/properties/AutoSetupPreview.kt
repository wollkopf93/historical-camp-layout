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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.features.planner.canvas.drawSeamPoles
import de.voculupo.historicalcamplayout.features.planner.canvas.rememberPlanText
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayoutResult
import de.voculupo.historicalcamplayout.features.planner.state.BlockKey
import de.voculupo.historicalcamplayout.features.planner.state.LayoutBlock
import kotlin.math.min

internal val tentBrown = Color(0xFF7A5C3E)
internal val sailCloth = Color(0xFFD9B97A)

/** Scaled parcel with the draft; drag a block (sails / open area) to pin it somewhere else. */
@Composable
internal fun AutoSetupPreview(
    result: AutoLayoutResult,
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    userZones: List<BlockZone>,
    onChange: (AutoSetupRequest) -> Unit,
    modifier: Modifier = Modifier,
    /** False where the preview sits in a scrolling page: a drag there has to scroll. */
    draggable: Boolean = true,
) {
    val planText = rememberPlanText()
    val glide = rememberSceneryGlide(result)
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
                .pointerInput(draggable) {
                    if (!draggable) return@pointerInput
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
                                glide.drop(glide.now.moved(block.assetIds, block.zoneIds, Vec2(dragOffset.x, dragOffset.y)))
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

        fun px(p: Vec2) = Offset((p.x + ox) * scale, (p.y + oy) * scale)

        fun poly(points: List<Vec2>) =
            Path().apply {
                points.forEachIndexed { i, p -> px(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                close()
            }
        val scenery = dragged?.let { glide.now.moved(it.assetIds, it.zoneIds, Vec2(dragOffset.x, dragOffset.y)) } ?: glide.now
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
        userZones.filter { it.points.size >= 3 }.forEach { drawPath(poly(it.points), Color(0x55666666)) }
        scenery.zones.forEach { zone ->
            drawPath(poly(zone.points), Color(0x66AA0000))
            if (zone.label.isNotBlank()) {
                val t = planText.measure(zone.label, TextStyle(color = colors.onSurface, fontSize = 10.sp))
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
                    )
                drawText(t, topLeft = Offset(c.x - t.size.width / 2, c.y - t.size.height / 2))
            }
        }
        scenery.assets.forEach { asset ->
            val preset = presetsById[asset.presetId] ?: return@forEach
            val alpha = if (glide.isNew(asset)) glide.part else 1f
            val path = poly(GeometryEngine.assetWorldOutline(asset, preset))
            val sail = GeometryEngine.isSunSailPreset(preset)
            drawPath(path, if (sail) Color(0x88D9B97A) else tentBrown, alpha = alpha)
            drawPath(path, colors.onSurface.copy(alpha = 0.6f), alpha = alpha, style = Stroke(1.2f))
            GeometryEngine.entryWorld(asset, preset)?.let { (entry, out) ->
                val tip = Vec2(entry.x + out.x * 0.9f, entry.y + out.y * 0.9f)
                val l = Vec2(entry.x + out.x * 0.2f - out.y * 0.45f, entry.y + out.y * 0.2f + out.x * 0.45f)
                val r = Vec2(entry.x + out.x * 0.2f + out.y * 0.45f, entry.y + out.y * 0.2f - out.x * 0.45f)
                drawPath(poly(listOf(tip, l, r)), colors.primary, alpha = alpha)
            }
        }
        // The poles stand once the sails are in place.
        drawSeamPoles(SailJoins.poles(scenery.assets, presetsById), scale, alpha = ((glide.part - 0.7f) / 0.3f).coerceIn(0f, 1f)) { px(it) }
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
