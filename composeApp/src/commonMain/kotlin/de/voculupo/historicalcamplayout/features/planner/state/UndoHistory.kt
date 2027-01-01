package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.PlannerProject

/** Committed project versions; the newest undo entry is the state the project was last committed in. */
internal class UndoHistory(
    private val limit: Int = 100,
) {
    private val undoStack = ArrayDeque<PlannerProject>()
    private val redoStack = ArrayDeque<PlannerProject>()

    val canUndo: Boolean get() = undoStack.size > 1
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val lastCommitted: PlannerProject? get() = undoStack.lastOrNull()

    /** Forgets everything; [project] becomes the only version (new, loaded or imported project). */
    fun reset(project: PlannerProject) {
        undoStack.clear()
        push(project)
    }

    /** A new version; whatever could be redone is gone. */
    fun push(project: PlannerProject) {
        undoStack.addLast(project)
        while (undoStack.size > limit) undoStack.removeFirst()
        redoStack.clear()
    }

    /** The version to go back to, or null when there is none. */
    fun undo(): PlannerProject? {
        if (undoStack.size <= 1) return null
        redoStack.addLast(undoStack.removeLast())
        return undoStack.last()
    }

    /** Changes every version alike, for what undo must not take back. */
    fun changeAll(transform: (PlannerProject) -> PlannerProject) {
        undoStack.indices.forEach { undoStack[it] = transform(undoStack[it]) }
        redoStack.indices.forEach { redoStack[it] = transform(redoStack[it]) }
    }

    /** Forgets all but the newest [count] versions in each direction. */
    fun keepNewest(count: Int) {
        while (undoStack.size > count) undoStack.removeFirst()
        while (redoStack.size > count) redoStack.removeFirst()
    }

    fun redo(): PlannerProject? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(next)
        return next
    }
}
