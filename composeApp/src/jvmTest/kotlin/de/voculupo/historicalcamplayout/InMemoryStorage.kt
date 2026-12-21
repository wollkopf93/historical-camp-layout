package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap

/** Test double for [ProjectStorage]: keeps the "saved" project in memory so a second ViewModel can reload it. */
class InMemoryStorage : ProjectStorage {
    @Volatile var saved: PlannerProject? = null
    var saveCount = 0

    override fun saveProject(project: PlannerProject) {
        saved = project
        saveCount++
    }

    override fun loadProject(): PlannerProject? = saved

    override fun exportProjectFile(project: PlannerProject) = Unit

    /** What the next import "reads": a project, null for an unreadable file. Unset = the user cancels. */
    var importResult: Result<PlannerProject?>? = null

    override fun importProjectFile(onImported: (PlannerProject?) -> Unit) {
        importResult?.let { onImported(it.getOrNull()) }
    }

    override fun saveInventory(presets: List<TentPreset>) = Unit

    override fun loadInventory(): List<TentPreset>? = null

    var seenHints: Set<String> = setOf(OnboardingHint.INTRO, OnboardingHint.WARNING_LEGEND)

    override fun saveSeenHints(hints: Set<String>) {
        seenHints = hints
    }

    override fun loadSeenHints(): Set<String> = seenHints

    override fun exportProjectPng(image: ImageBitmap) = Unit
}
