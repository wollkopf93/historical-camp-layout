package de.voculupo.historicalcamplayout.app

internal object AppUiLogic {
    /** Material "expanded" width: enough room for inventory, canvas and properties side by side. */
    const val EXPANDED_BREAKPOINT_DP = 840f

    fun shouldUseCompactShell(
        isAndroid: Boolean,
        widthDp: Float,
    ): Boolean = isAndroid && widthDp < EXPANDED_BREAKPOINT_DP
}
