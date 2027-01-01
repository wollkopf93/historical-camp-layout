package de.voculupo.historicalcamplayout.app

import androidx.compose.runtime.Composable

/** Opens the system's share sheet; null where there is none. */
@Composable
internal expect fun shareLink(): ((String) -> Unit)?
