package de.voculupo.historicalcamplayout

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.max
import kotlin.math.min

/** Size and scale of the PNG export; the image itself is drawn by the planner canvas code. */
data class PngExportScene(
    val widthPx: Int,
    val heightPx: Int,
    val pixelsPerMeter: Float,
    /** The parcel in image pixels; its top-left is where the plan's origin lands. */
    val parcel: Rect,
)

private const val EXPORT_PX = 2400f
private const val MIN_PIXELS_PER_METER = 30f
private const val MAX_EXPORT_PX = 6000

fun buildPngExportScene(
    project: PlannerProject,
    presets: List<TentPreset>,
    paddingMeters: Float = 1.0f,
): PngExportScene {
    val assets = CampPlans.assetBounds(project, presets)
    var minX = min(0f, assets?.left ?: 0f)
    var minY = min(0f, assets?.top ?: 0f)
    var maxX = max(project.parcel.widthMeters, assets?.right ?: 0f)
    var maxY = max(project.parcel.heightMeters, assets?.bottom ?: 0f)
    minX -= paddingMeters
    minY -= paddingMeters
    maxX += paddingMeters
    maxY += paddingMeters

    // From the plan's size only, so the image does not depend on the zoom or the device. Scaled down rather than cropped.
    val longest = max(maxX - minX, maxY - minY)
    val ppm = min(max(EXPORT_PX / longest, MIN_PIXELS_PER_METER), MAX_EXPORT_PX / longest)
    return PngExportScene(
        widthPx = ((maxX - minX) * ppm).toInt().coerceIn(1, MAX_EXPORT_PX),
        heightPx = ((maxY - minY) * ppm).toInt().coerceIn(1, MAX_EXPORT_PX),
        pixelsPerMeter = ppm,
        parcel =
            Rect(
                offset = Offset(-minX * ppm, -minY * ppm),
                size = Size(project.parcel.widthMeters * ppm, project.parcel.heightMeters * ppm),
            ),
    )
}
