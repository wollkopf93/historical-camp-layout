package de.voculupo.historicalcamplayout.platform

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

actual fun Modifier.platformScrollZoom(
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
): Modifier = this

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) = androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)

@androidx.compose.runtime.Composable
actual fun SystemBarIcons(
    darkStatusBarIcons: Boolean,
    darkNavigationBarIcons: Boolean,
) {
    val view = LocalView.current
    val activity = LocalActivity.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: activity?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkStatusBarIcons
            isAppearanceLightNavigationBars = darkNavigationBarIcons
        }
    }
}

@androidx.compose.runtime.Composable
actual fun appVersion(): String? {
    val context = LocalContext.current
    return remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
}

actual fun textDialogProperties(usePlatformDefaultWidth: Boolean): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = usePlatformDefaultWidth, decorFitsSystemWindows = false)
