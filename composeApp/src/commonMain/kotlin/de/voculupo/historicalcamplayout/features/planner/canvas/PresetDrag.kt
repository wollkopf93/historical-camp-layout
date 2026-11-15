package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

/** A preset being dragged out of the inventory: [label] follows the finger at [rootPosition]. */
internal data class DraggedPreset(
    val presetId: String,
    val label: String,
    val rootPosition: Offset,
)

/** A preset released at [rootPosition]; [token] makes two drops at the same spot distinct. */
internal data class PresetDropRequest(
    val presetId: String,
    val rootPosition: Offset,
    val token: Long = kotlin.random.Random.nextLong(),
)

/** Drag of a preset from the inventory onto the canvas, shared by both panes. */
@Stable
internal class PresetDrag {
    var dragged by mutableStateOf<DraggedPreset?>(null)
        private set
    var drop by mutableStateOf<PresetDropRequest?>(null)
        private set

    /** Briefly true after a drop, so the release is not also read as a tap on the canvas. */
    var suppressTap by mutableStateOf(false)

    fun start(
        presetId: String,
        label: String,
        rootPosition: Offset,
    ) {
        dragged = DraggedPreset(presetId, label, rootPosition)
    }

    fun move(rootPosition: Offset) {
        dragged = dragged?.copy(rootPosition = rootPosition)
    }

    fun end(
        presetId: String,
        rootPosition: Offset,
    ) {
        suppressTap = true
        drop = PresetDropRequest(presetId, rootPosition)
        dragged = null
    }

    fun cancel() {
        dragged = null
    }

    fun dropHandled() {
        drop = null
    }
}
