package de.voculupo.historicalcamplayout.platform

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalComposeUiApi::class)
actual fun Modifier.platformScrollZoom(
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
): Modifier =
    this.onPointerEvent(PointerEventType.Scroll) { event ->
        val scrollY =
            event.changes
                .firstOrNull()
                ?.scrollDelta
                ?.y ?: 0f
        if (scrollY == 0f) return@onPointerEvent
        if (scrollY < 0f) onZoomIn() else onZoomOut()
        event.changes.forEach { change ->
            if (change.scrollDelta != Offset.Zero) {
                change.consume()
            }
        }
    }

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) = Unit

@androidx.compose.runtime.Composable
actual fun SystemBarIcons(
    darkStatusBarIcons: Boolean,
    darkNavigationBarIcons: Boolean,
) = Unit

/** jpackage sets this only in an installed app. */
@androidx.compose.runtime.Composable
actual fun appVersion(): String? = System.getProperty("jpackage.app-version")

actual fun textDialogProperties(usePlatformDefaultWidth: Boolean): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = usePlatformDefaultWidth)
