package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.features.planner.canvas.DraftView
import de.voculupo.historicalcamplayout.features.planner.canvas.drawCampDraft
import de.voculupo.historicalcamplayout.features.planner.canvas.newGrassBrush
import de.voculupo.historicalcamplayout.features.planner.canvas.rememberPlanText
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayoutResult
import de.voculupo.historicalcamplayout.features.planner.state.BlockKey
import de.voculupo.historicalcamplayout.features.planner.state.LayoutBlock

internal val tentBrown = Color(0xFF7A5C3E)
internal val sailCloth = Color(0xFFD9B97A)

/** Grass around the site, for the pegs that stand just outside. */
private val PREVIEW_PAD = 10.dp

/** The draft drawn like the plan; drag a block (sails / open area) to pin it somewhere else. */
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
    val grassBrush = remember { newGrassBrush() }
    val glide = rememberSceneryGlide(result, presetsById)
    val visitorColor = MaterialTheme.colorScheme.tertiary
    var dragged by remember { mutableStateOf<LayoutBlock?>(null) }
    var dragMeters by remember { mutableStateOf(Vec2(0f, 0f)) }
    val current by rememberUpdatedState(result)
    val currentReq by rememberUpdatedState(req)
    val parcel = req.parcel
    Canvas(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.medium)
                .pointerInput(draggable) {
                    if (!draggable) return@pointerInput

                    fun view() = DraftView(size.toSize(), currentReq.parcel, PREVIEW_PAD.toPx())
                    detectDragGestures(
                        onDragStart = { pos ->
                            val m = view().toMeters(pos)
                            dragged =
                                current.blocks.lastOrNull {
                                    m.x in it.bounds.left..it.bounds.right && m.y in it.bounds.top..it.bounds.bottom
                                }
                            dragMeters = Vec2(0f, 0f)
                        },
                        onDrag = { change, amount ->
                            if (dragged != null) {
                                change.consume()
                                val scale = view().pixelsPerMeter
                                dragMeters = Vec2(dragMeters.x + amount.x / scale, dragMeters.y + amount.y / scale)
                            }
                        },
                        onDragEnd = {
                            dragged?.let { block ->
                                glide.drop(glide.now.moved(block.assetIds, block.zoneIds, dragMeters))
                                onChange(currentReq.pinned(block.key, Vec2(block.anchor.x + dragMeters.x, block.anchor.y + dragMeters.y)))
                            }
                            dragged = null
                        },
                        onDragCancel = { dragged = null },
                    )
                },
    ) {
        val view = DraftView(size, parcel, PREVIEW_PAD.toPx())
        val (a, b) =
            when (req.visitorSide) {
                VisitorSide.TOP -> Vec2(0f, 0f) to Vec2(parcel.widthMeters, 0f)
                VisitorSide.BOTTOM -> Vec2(0f, parcel.heightMeters) to Vec2(parcel.widthMeters, parcel.heightMeters)
                VisitorSide.LEFT -> Vec2(0f, 0f) to Vec2(0f, parcel.heightMeters)
                VisitorSide.RIGHT -> Vec2(parcel.widthMeters, 0f) to Vec2(parcel.widthMeters, parcel.heightMeters)
            }
        val scenery = dragged?.let { glide.now.moved(it.assetIds, it.zoneIds, dragMeters) } ?: glide.now
        drawCampDraft(
            PlannerProject(parcel = parcel, assets = scenery.assets, blockZones = userZones + scenery.zones),
            presetsById,
            scenery.hiddenRopes,
            view,
            grassBrush,
            planText,
            alphaOf = { if (glide.isNew(it)) glide.part else 1f },
            // The poles stand once the sails are in place.
            poleAlpha = ((glide.part - 0.7f) / 0.3f).coerceIn(0f, 1f),
        ) { drawLine(visitorColor, view.toPx(a), view.toPx(b), strokeWidth = 6f) }
    }
}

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
