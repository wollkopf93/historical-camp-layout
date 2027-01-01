package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2

/** A sun sail on the plan: where it hangs and how high. */
internal class SailCover(
    val outline: List<Vec2>,
    val heightMeters: Float,
)

/** The sun sails on the plan by asset id. */
internal fun sailCovers(
    assets: List<PlacedAsset>,
    presetsById: Map<String, TentPreset>,
): Map<String, SailCover> =
    assets
        .mapNotNull { a ->
            presetsById[a.presetId]?.takeIf(GeometryEngine::isSunSailPreset)?.let {
                a.id to SailCover(GeometryEngine.assetWorldOutline(a, it), a.heightRange.maxMeters)
            }
        }.toMap()

/** Low tents first, so a sail's canopy covers what stands under it, also what is just as high. */
internal fun inDrawingOrder(
    assets: List<PlacedAsset>,
    sails: Map<String, SailCover>,
): List<PlacedAsset> = assets.sortedWith(compareBy({ it.heightRange.maxMeters }, { it.id in sails }))

/** The [sails] that hang lower than the top of [asset], a tent, and close enough to cover some of it or to lie in its shadow. */
internal fun sailsBelowTop(
    asset: PlacedAsset,
    preset: TentPreset,
    sails: Map<String, SailCover>,
): List<SailCover> {
    if (asset.id in sails) return emptyList()
    val top = asset.heightRange.maxMeters
    val bounds = Polygons.boundsOf(GeometryEngine.assetWorldOutline(asset, preset))
    val reach = maxOf(top * SHADOW_PER_HEIGHT, asset.safetyMarginMeters)
    return sails.values
        .filter { it.heightMeters < top && Polygons.boxDistance(bounds, Polygons.boundsOf(it.outline)) <= reach }
        .sortedBy { it.heightMeters }
}

/**
 * A tent higher than the sails [sheets] (outlines on the canvas with their heights): its low parts are under the cloth,
 * only what is higher than a sail shows above it and throws a shadow on it, as long as it stands out.
 * [draw] draws the tent, [tip] gives the part of it above a height, or null.
 */
internal fun DrawScope.drawThroughSails(
    sheets: List<Pair<Path, Float>>,
    tip: (aboveMeters: Float) -> Path?,
    tipShadow: DrawScope.(tip: Path, sailMeters: Float) -> Unit,
    draw: DrawScope.() -> Unit,
) {
    val covered = Path().apply { sheets.forEach { (sheet) -> addPath(sheet) } }
    clipPath(covered, ClipOp.Difference) { draw() }
    sheets.forEachIndexed { i, (sheet, height) ->
        val above = tip(height) ?: return@forEachIndexed
        // Where sails overlap, the upper one is what the tent has to get through.
        val higher = Path().apply { sheets.drop(i + 1).forEach { (other) -> addPath(other) } }
        clipPath(sheet) {
            clipPath(higher, ClipOp.Difference) {
                tipShadow(above, height)
                clipPath(above) { draw() }
            }
        }
    }
}
