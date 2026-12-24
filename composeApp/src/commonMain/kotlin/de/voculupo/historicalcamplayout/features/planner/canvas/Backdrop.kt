package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.pow

/**
 * Keeps what lies under the camp as a picture that is a bit larger than the screen. Moving the map then only moves the
 * picture; drawing every tree and wall again for each frame is too slow on phones.
 */
internal class Backdrop(
    private val layer: GraphicsLayer,
) {
    private var drawnFor: Any? = null
    private var drawnPpm = 0f

    /** The corner of the site in the picture. */
    private var drawnOrigin = Offset.Zero

    /** Draws [content] as it looks at [ppm] and [origin]; it is asked again only for a new [key], zoom step or place. */
    fun DrawScope.draw(
        key: Any?,
        ppm: Float,
        origin: Offset,
        content: DrawScope.(ppm: Float, origin: Offset) -> Unit,
    ) {
        val full = size * (ZOOM_STEP * MARGIN)
        // Larger ones do not fit into the memory of every graphics chip and would stay blank; a very large screen gets a coarser one.
        val detail = (MAX_PICTURE_PX / full.maxDimension).coerceAtMost(1f)
        val picture = IntSize(ceil(full.width * detail).toInt(), ceil(full.height * detail).toInt())
        val stepPpm = ZOOM_STEP.pow(ceil(log2(ppm) / log2(ZOOM_STEP) - 0.001f)) * detail
        val scale = ppm / stepPpm
        val corner = origin - drawnOrigin * scale
        val covers =
            corner.x <= 0f && corner.y <= 0f &&
                corner.x + picture.width * scale >= size.width && corner.y + picture.height * scale >= size.height
        if (key != drawnFor || stepPpm != drawnPpm || layer.size != picture || !covers) {
            drawnFor = key
            drawnPpm = stepPpm
            // The screen in the middle, so there is room on every side.
            drawnOrigin =
                Offset(
                    (origin.x + (picture.width * scale - size.width) / 2f) / scale,
                    (origin.y + (picture.height * scale - size.height) / 2f) / scale,
                )
            layer.compositingStrategy = CompositingStrategy.Offscreen
            layer.record(size = picture) { content(stepPpm, drawnOrigin) }
        }
        withTransform({
            val at = origin - drawnOrigin * scale
            translate(at.x, at.y)
            scale(scale, scale, Offset.Zero)
        }) { drawLayer(layer) }
    }

    private companion object {
        /** Small steps, so that the picture is never shrunk enough to look soft. */
        const val ZOOM_STEP = 1.19f
        const val MARGIN = 1.2f
        const val MAX_PICTURE_PX = 4096f
    }
}
