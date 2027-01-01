package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.HeightRange

internal const val MIN_TOP_METERS = 0.5f
internal const val MAX_TOP_METERS = 6f

/** How high the selected tent or sail is, live while a slider moves; the lowest place never gets above the highest. */
internal fun PlannerViewModel.setSelectedHeight(
    lowestMeters: Float? = null,
    highestMeters: Float? = null,
) {
    val selected = uiState.value.selectedAssetIds
    session.updateProjectLive {
        copy(
            assets =
                assets.map { a ->
                    if (a.id !in selected) return@map a
                    val before = a.heightRange
                    val range =
                        if (highestMeters != null) {
                            val top = highestMeters.coerceIn(MIN_TOP_METERS, MAX_TOP_METERS)
                            HeightRange(minOf(before.minMeters, top), top)
                        } else {
                            val low = (lowestMeters ?: before.minMeters).coerceIn(0f, MAX_TOP_METERS)
                            HeightRange(low, maxOf(before.maxMeters, low))
                        }
                    a.copy(heightRange = range, ownHeight = true)
                },
        )
    }
}
