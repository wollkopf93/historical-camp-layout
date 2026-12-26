package de.voculupo.historicalcamplayout.platform

import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties

expect fun Modifier.platformScrollZoom(
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
): Modifier

/** System back (Android button/gesture). No-op on desktop. */
@androidx.compose.runtime.Composable
expect fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
)

/**
 * Whether the clock and battery at the top and the buttons at the bottom of the screen are dark, for a light background,
 * or light. Applies to the window this is called in: a dialog has its own. No-op on desktop.
 */
@androidx.compose.runtime.Composable
expect fun SystemBarIcons(
    darkStatusBarIcons: Boolean,
    darkNavigationBarIcons: Boolean,
)

/** The version of the installed app, or null when it runs from source. */
@androidx.compose.runtime.Composable
expect fun appVersion(): String?

/**
 * For dialogs with text fields. Android otherwise pushes the whole dialog about at every letter typed; with these, the
 * dialog has to keep clear of the keyboard and the system bars itself.
 */
expect fun textDialogProperties(usePlatformDefaultWidth: Boolean = true): DialogProperties
