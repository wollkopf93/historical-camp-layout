package de.voculupo.historicalcamplayout.features.planner.state

fun PlannerViewModel.zoomIn() = setZoomLive(uiState.value.project.pixelsPerMeter * ZOOM_STEP)

fun PlannerViewModel.zoomOut() = setZoomLive(uiState.value.project.pixelsPerMeter / ZOOM_STEP)

private const val ZOOM_STEP = 1.15f
