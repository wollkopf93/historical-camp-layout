package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.pow

/**
 * Keeps what lies under the camp as a picture that is a bit larger than the screen. Moving the map then only moves the
 * picture; the many trees and walls take longer to draw than a frame has time. New pictures are painted in the
 * background, meanwhile the last one stays.
 */
internal class Backdrop(
    /** Holds the picture: drawn on its own, a bitmap would go to the graphics chip again for every frame. */
    private val layer: GraphicsLayer,
) {
    private class Picture(
        val key: Any?,
        val ppm: Float,
        /** The corner of the site in the picture. */
        val origin: Offset,
        val size: IntSize,
        val density: Density,
        val content: DrawScope.(ppm: Float, origin: Offset) -> Unit,
    ) {
        /** Whether it reaches [spare] pixels beyond a screen of [screen] that shows the site at [at]. */
        fun covers(
            screen: Size,
            screenPpm: Float,
            at: Offset,
            spare: Float,
        ): Boolean {
            val scale = screenPpm / ppm
            val corner = at - origin * scale
            return corner.x <= -spare && corner.y <= -spare &&
                corner.x + size.width * scale >= screen.width + spare && corner.y + size.height * scale >= screen.height + spare
        }

        fun paint() =
            ImageBitmap(size.width, size.height).also { image ->
                CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), size.toSize()) { content(ppm, origin) }
            }
    }

    private var painted by mutableStateOf<Pair<Picture, ImageBitmap>?>(null)

    /** What [layer] holds. */
    private var shown: Picture? = null
    private var wanted by mutableStateOf<Picture?>(null)

    /** Paints the pictures that [draw] asks for, in [context], until it is cancelled. */
    suspend fun paintPictures(context: CoroutineContext) =
        snapshotFlow { wanted }.filterNotNull().conflate().collect { picture ->
            painted = picture to withContext(context) { picture.paint() }
        }

    /**
     * Draws [content] as it looks at [ppm] and [origin]; it is asked again only for a new [key], zoom step or place, and
     * not on the thread that draws. Where the picture does not reach yet, there is [ground].
     */
    fun DrawScope.draw(
        key: Any?,
        ppm: Float,
        origin: Offset,
        ground: DrawScope.(ppm: Float, origin: Offset) -> Unit,
        content: DrawScope.(ppm: Float, origin: Offset) -> Unit,
    ) {
        val full = size * (ZOOM_STEP * MARGIN)
        // Larger ones do not fit into the memory of every graphics chip and would stay blank; a very large screen gets a coarser one.
        val detail = (MAX_PICTURE_PX / full.maxDimension).coerceAtMost(1f)
        val stepPpm = ZOOM_STEP.pow(ceil(log2(ppm) / log2(ZOOM_STEP) - 0.001f)) * detail
        val pictureSize = IntSize(ceil(full.width * detail).toInt(), ceil(full.height * detail).toInt())
        val next = wanted
        val fits =
            next != null && next.key == key && next.ppm == stepPpm && next.size == pictureSize &&
                next.covers(size, ppm, origin, spare = size.minDimension * SPARE)
        if (!fits) {
            // The screen in the middle, so there is room on every side.
            val scale = ppm / stepPpm
            val middle = (origin - center) / scale + Offset(pictureSize.width / 2f, pictureSize.height / 2f)
            wanted = Picture(key, stepPpm, middle, pictureSize, Density(density, fontScale), content)
        }
        val (picture, image) = painted ?: return content(ppm, origin)
        if (shown !== picture) {
            // Only here: Skia crashes when another thread records the layer while this one draws it.
            layer.record(picture.density, LayoutDirection.Ltr, picture.size) { drawImage(image) }
            shown = picture
        }
        if (!picture.covers(size, ppm, origin, 0f)) ground(ppm, origin)
        val scale = ppm / picture.ppm
        val at = origin - picture.origin * scale
        withTransform({
            translate(at.x, at.y)
            scale(scale, scale, Offset.Zero)
        }) { drawLayer(layer) }
    }

    private companion object {
        /** Small steps, so that the picture is never shrunk enough to look soft. */
        const val ZOOM_STEP = 1.19f
        const val MARGIN = 1.3f

        /** The next picture is painted when the edge of this one is this near, as a share of the screen. */
        const val SPARE = 0.05f
        const val MAX_PICTURE_PX = 4096f
    }
}

@Composable
internal fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    val backdrop = remember(layer) { Backdrop(layer) }
    // Screenshots must not depend on how fast the background is.
    val context = if (LocalScenerySeed.current == null) Dispatchers.Default else null
    LaunchedEffect(backdrop) { backdrop.paintPictures(context ?: EmptyCoroutineContext) }
    return backdrop
}
