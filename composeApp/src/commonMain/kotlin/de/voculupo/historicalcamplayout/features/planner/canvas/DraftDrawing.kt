package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.withSaveLayer
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2

/** Fits a site into a small picture, [padPx] away from its edges so that the pegs just outside still show. */
internal class DraftView(
    canvas: Size,
    parcel: Parcel,
    padPx: Float,
) {
    val pixelsPerMeter =
        minOf((canvas.width - 2 * padPx) / parcel.widthMeters, (canvas.height - 2 * padPx) / parcel.heightMeters).coerceAtLeast(0.1f)
    val origin =
        Offset(
            (canvas.width - parcel.widthMeters * pixelsPerMeter) / 2f,
            (canvas.height - parcel.heightMeters * pixelsPerMeter) / 2f,
        )

    fun toPx(p: Vec2) = p.toOffsetPx(pixelsPerMeter, origin)

    fun toMeters(px: Offset) = Vec2((px.x - origin.x) / pixelsPerMeter, (px.y - origin.y) / pixelsPerMeter)
}

/**
 * A camp that is not on the plan yet, drawn like [drawCampPlan] but without what lies around the site.
 * Without [planText] there is no room for the grid and the names of the areas.
 */
internal fun DrawScope.drawCampDraft(
    camp: PlannerProject,
    presetsById: Map<String, TentPreset>,
    hiddenRopeIndices: Map<String, Set<Int>>,
    view: DraftView,
    grassBrush: Brush,
    planText: PlanText?,
    /** Below 1 while a tent fades in. */
    alphaOf: (PlacedAsset) -> Float = { 1f },
    poleAlpha: Float = 1f,
    /** On the ground, below tents and names. */
    drawBelow: DrawScope.() -> Unit = {},
) {
    val ppm = view.pixelsPerMeter
    val origin = view.origin
    val scaled = camp.copy(pixelsPerMeter = ppm)
    drawGround(grassBrush, ppm, origin)
    if (planText != null) drawGrid(scaled, origin)
    drawParcelBounds(scaled, origin)
    drawBelow()
    camp.blockZones.forEach { drawBlockZone(it, ppm, origin, planText) }
    val sails = sailOutlines(camp.assets, presetsById)
    // Low tents first, so a sail's canopy covers what stands under it.
    camp.assets.sortedBy { it.heightRange.maxMeters }.forEach { asset ->
        val preset = presetsById[asset.presetId] ?: return@forEach
        faded(alphaOf(asset)) {
            drawAsset(
                asset,
                preset,
                ppm,
                highlighted = false,
                warning = false,
                hardCollision = false,
                origin = origin,
                selectedRopeIndex = null,
                hiddenRopeIndices = hiddenRopeIndices[asset.id].orEmpty(),
                sails = sails,
            )
            drawEntryArrow(asset, preset, ppm, origin)
        }
    }
    drawSeamPoles(SailJoins.poles(camp.assets, presetsById), ppm, poleAlpha, view::toPx)
}

private fun DrawScope.faded(
    alpha: Float,
    draw: DrawScope.() -> Unit,
) {
    if (alpha >= 1f) {
        draw()
    } else {
        drawContext.canvas.withSaveLayer(Rect(Offset.Zero, size), Paint().apply { this.alpha = alpha }) { draw() }
    }
}
