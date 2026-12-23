package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.voculupo.historicalcamplayout.AppSettings
import de.voculupo.historicalcamplayout.AssetRope
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.DragHints
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Notice
import de.voculupo.historicalcamplayout.OnboardingHint
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlanChecker
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.ProjectStorageProvider
import de.voculupo.historicalcamplayout.SpacingRules
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.defaultPresets
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.clampAssetsToParcel
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.constrainAssetCenterToParcel
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.defaultRopes
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.newId
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.rememberRecentPreset
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.sameIgnoringZoom
import de.voculupo.historicalcamplayout.fileName
import de.voculupo.historicalcamplayout.hasDefaultLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Undo model:
 * - [mutateProject]: discrete edit, becomes its own undo step.
 * - [updateProjectLive]: continuous edit (slider, drag, pinch); no undo step yet.
 *   Pending live edits become one step on [commitHistory], before the next discrete edit, or before undo.
 * - Zoom ([PlannerProject.pixelsPerMeter]) is a view setting: never an undo step and never restored by undo.
 */
class PlannerViewModel(
    private val storage: ProjectStorage = ProjectStorageProvider.create(),
) : ViewModel() {
    private val history = UndoHistory()

    private val _uiState = MutableStateFlow(PlannerUiState())
    val uiState: StateFlow<PlannerUiState> = _uiState.asStateFlow()

    /** The saved camps, their templates and files; the plan of the open one is edited here. */
    val camps = CampLibrary(_uiState, storage, show = ::show, editOpen = { mutateProject(transform = it) })

    private val presetsById: Map<String, TentPreset> get() = _uiState.value.presets.associateBy { it.id }

    init {
        val presets = PlannerDomainOps.mergePresets(storage.loadInventory(), defaultPresets())
        val saved = storage.loadProjects().map { PlannerDomainOps.sanitized(it, presets.associateBy { p -> p.id }) }
        // One camp opens right away; with several the user picks.
        val only = saved.filterNot { it.template }.singleOrNull()
        val project = only ?: PlannerProject(id = newId())
        val seen = storage.loadSeenHints().orEmpty()
        _uiState.update {
            it.copy(
                presets = presets,
                project = project,
                camps = saved,
                showCamps = saved.isNotEmpty() && only == null,
                // Someone who already has tents on the plan needs no welcome.
                showIntro = OnboardingHint.INTRO !in seen && saved.all { camp -> camp.assets.isEmpty() },
                showWarningLegend = OnboardingHint.WARNING_LEGEND !in seen,
                darkTheme = storage.loadSettings()?.darkTheme,
            )
        }
        resetHistory(project)

        viewModelScope.launch(Dispatchers.Default) {
            var lastSaveWorked = true
            uiState
                .map { it.project }
                // Zooming alone is not worth a disk write; it is saved with the next real edit.
                .distinctUntilChanged { old, new -> sameIgnoringZoom(old, new) }
                .drop(1)
                .debounce(AUTO_SAVE_DELAY_MS)
                .collect {
                    // A failed save must not end this job: the next edit tries again. Told once, not after every edit.
                    val saved = camps.writeOpen()
                    if (!saved && lastSaveWorked) _uiState.tell(Notice.SAVE_FAILED)
                    lastSaveWorked = saved
                }
        }
    }

    // --- Tools and selection

    /** Also ends a measurement: its line would otherwise stay on the plan. */
    fun setTool(tool: PlannerToolMode) =
        _uiState.update { it.copy(currentTool = tool, pendingBlockZoneStart = null, measurementStart = null, measurementEnd = null) }

    fun setDarkTheme(dark: Boolean) {
        _uiState.update { it.copy(darkTheme = dark) }
        // Not worth a message: the choice still holds until the app closes.
        runCatching { storage.saveSettings(AppSettings(darkTheme = dark)) }
    }

    fun setShowNames(show: Boolean) = _uiState.update { it.copy(showNames = show) }

    fun selectPreset(id: String) =
        _uiState.update { it.copy(activePresetId = id, recentPresetIds = rememberRecentPreset(it.recentPresetIds, id)) }

    fun setSelection(selection: Set<String>) {
        _uiState.update {
            it.copy(
                selectedAssetIds = selection,
                selectedRopeIndex = null,
                selectedZoneId = null,
                currentTool = PlannerToolMode.Select,
            )
        }
    }

    /** Adds or removes [assetId] from the selection; null clears it. */
    fun toggleSelection(assetId: String?) {
        if (assetId == null) return _uiState.update { it.copy(selectedAssetIds = emptySet(), selectedZoneId = null) }
        _uiState.update { state ->
            val selection = if (assetId in state.selectedAssetIds) state.selectedAssetIds - assetId else state.selectedAssetIds + assetId
            state.copy(
                selectedAssetIds = selection,
                selectedRopeIndex = null,
                selectedZoneId = null,
                // Picking several goes on until the user ends it.
                currentTool = state.currentTool.takeIf { it == PlannerToolMode.MultiSelect } ?: PlannerToolMode.Select,
            )
        }
    }

    /** Adds every tent that reaches into the rectangle between [a] and [b]. */
    fun selectInFrame(
        a: Vec2,
        b: Vec2,
    ) = _uiState.update { state ->
        val framed = PlannerDomainOps.assetsInFrame(state.project, state.presets.associateBy { it.id }, a, b)
        state.copy(selectedAssetIds = state.selectedAssetIds + framed, selectedRopeIndex = null, selectedZoneId = null)
    }

    fun selectAll() =
        _uiState.update { state ->
            state.copy(
                selectedAssetIds =
                    state.project.assets
                        .map { it.id }
                        .toSet(),
                selectedRopeIndex = null,
                selectedZoneId = null,
            )
        }

    fun selectZone(id: String) =
        _uiState.update {
            it.copy(
                selectedAssetIds = emptySet(),
                selectedRopeIndex = null,
                selectedZoneId = id,
                currentTool = PlannerToolMode.Select,
            )
        }

    fun selectRopeIndex(index: Int?) {
        _uiState.update { it.copy(selectedRopeIndex = index) }
    }

    // --- Onboarding

    fun finishIntro() {
        _uiState.update { it.copy(showIntro = false) }
        markSeen(OnboardingHint.INTRO)
    }

    fun dismissWarningLegend() {
        _uiState.update { it.copy(showWarningLegend = false) }
        markSeen(OnboardingHint.WARNING_LEGEND)
    }

    /** Hides the start card until the project is reset. */
    fun dismissStartCard() = _uiState.update { it.copy(startCardDismissed = true) }

    /** Name and site size as typed on the start card: applied while typing, without an undo step each. */
    fun editStart(
        name: String? = null,
        widthMeters: Float? = null,
        heightMeters: Float? = null,
    ) {
        val cleanName = name?.trim()?.take(80)?.takeIf { it.isNotBlank() }

        fun Float?.validOr(old: Float) = this?.takeIf { it > 0.5f && it <= Parcel.MAX_METERS } ?: old
        updateProjectLive {
            copy(
                name = cleanName ?: this.name,
                parcel = Parcel(widthMeters.validOr(parcel.widthMeters), heightMeters.validOr(parcel.heightMeters)),
            )
        }
    }

    private fun markSeen(hint: String) = storage.saveSeenHints(storage.loadSeenHints().orEmpty() + hint)

    /** Saves the open camp; see [CampLibrary.saveOpen]. */
    fun saveProject(): Boolean = camps.saveOpen()

    // --- Placing

    /** Places the active preset (tool "place tent"). */
    fun placeAssetAt(position: Vec2) {
        val state = _uiState.value
        val preset = state.presets.firstOrNull { it.id == state.activePresetId } ?: return
        placeFromPreset(preset, position)
    }

    /** Places [presetId] (dropped from the inventory) and makes it the active preset. */
    fun placePresetAt(
        presetId: String,
        position: Vec2,
    ) {
        val preset = presetsById[presetId] ?: return
        placeFromPreset(preset, position)
        selectPreset(presetId)
    }

    private fun placeFromPreset(
        preset: TentPreset,
        position: Vec2,
    ) {
        val project = _uiState.value.project
        val snapped = GeometryEngine.snapToGrid(position, project.gridMeters)
        val newAsset =
            PlacedAsset(
                id = newId(),
                presetId = preset.id,
                label = preset.name,
                position = constrainAssetCenterToParcel(snapped, preset, project.parcel),
                safetyMarginMeters = preset.defaultSafetyMarginMeters,
                heightRange = preset.defaultHeightRange,
                ropes = defaultRopes(preset),
            )
        mutateProject { copy(assets = assets + newAsset) }
        _uiState.update { it.copy(selectedAssetIds = setOf(newAsset.id), selectedRopeIndex = null, currentTool = PlannerToolMode.Select) }
    }

    // --- Measure and block zones

    /** First tap sets the start, the second the end, a third starts over. */
    fun onMeasureTap(point: Vec2) {
        _uiState.update { state ->
            if (state.measurementStart != null && state.measurementEnd == null) {
                state.copy(measurementEnd = point)
            } else {
                state.copy(measurementStart = point, measurementEnd = null)
            }
        }
    }

    /** A measurement drawn in one drag. */
    fun setMeasurement(
        start: Vec2,
        end: Vec2,
    ) = _uiState.update { it.copy(measurementStart = start, measurementEnd = end) }

    /** Two taps span a rectangular no-go zone. */
    fun onBlockZoneTap(point: Vec2) {
        val start = _uiState.value.pendingBlockZoneStart ?: return _uiState.update { it.copy(pendingBlockZoneStart = point) }
        addBlockZone(start, point)
    }

    /** A rectangular no-go zone between two corners, selected so it can be named; a too-thin one is dropped. */
    fun addBlockZone(
        a: Vec2,
        b: Vec2,
    ) {
        _uiState.update { it.copy(pendingBlockZoneStart = null) }
        if (abs(a.x - b.x) < 0.1f || abs(a.y - b.y) < 0.1f) return
        val zone = BlockZone(id = newId("zone-"), points = ZoneOps.rectangle(a, b))
        mutateProject { copy(blockZones = blockZones + zone) }
        selectZone(zone.id)
    }

    /** Moving, resizing (see [ZoneOps]) or renaming the selected zone; live until [commitHistory]. */
    fun editSelectedZone(transform: PlannerProject.(BlockZone) -> BlockZone) {
        val id = _uiState.value.selectedZone?.id ?: return
        updateProjectLive { copy(blockZones = blockZones.map { if (it.id == id) transform(it) else it }) }
    }

    fun clearBlockZones() {
        mutateProject { copy(blockZones = emptyList()) }
    }

    // --- Project

    fun updateParcel(
        widthMeters: Float,
        heightMeters: Float,
    ) {
        if (widthMeters <= 0.5f || heightMeters <= 0.5f || widthMeters > Parcel.MAX_METERS || heightMeters > Parcel.MAX_METERS) return
        val presets = presetsById
        val before = _uiState.value
        mutateProject { clampAssetsToParcel(copy(parcel = Parcel(widthMeters, heightMeters)), presets) }
        val after = _uiState.value
        val pushed = after.project.assets != before.project.assets
        if (pushed && after.warnings.count { it.isError } > before.warnings.count { it.isError }) {
            _uiState.update { it.copy(siteTooTight = true) }
        }
    }

    fun dismissSiteTooTight() = _uiState.update { it.copy(siteTooTight = false) }

    fun setProjectName(name: String) {
        val sanitized = name.trim().take(80)
        if (sanitized.isBlank()) return
        mutateProject { copy(name = sanitized) }
    }

    /**
     * The project with a generated camp draft (see [AutoLayout]); block zones the user drew are kept. Only reads
     * the state, so it can run off the main thread: the optimizer needs a moment on phones.
     */
    fun autoSetupDraft(
        request: AutoSetupRequest,
        rearrange: Boolean = false,
    ): PlannerProject {
        val project = _uiState.value.project
        // Hand-drawn zones stay and are avoided; zones from an earlier auto setup are replaced.
        val userZones = project.blockZones.filterNot { it.isAuto }
        val kept = PlannerDomainOps.keptInAutoSetup(project, request, rearrange, presetsById)
        val result = AutoLayout.generate(request, presetsById, userZones, kept) { newId(it) }
        val replaced = project.assets - kept.toSet()
        val placed =
            if (rearrange) {
                PlannerDomainOps.moveToSpots(result.assets, replaced)
            } else {
                PlannerDomainOps.withNamesOf(replaced, result.assets)
            }
        return project.copy(
            parcel = request.parcel,
            // Placed tents stay loose so each can be moved on its own.
            assets = result.kept + placed.map { it.copy(groupId = null) },
            blockZones = userZones + result.zones,
            autoSetup = request,
            spacing = request.spacing,
        )
    }

    /** Applies an auto setup as one undo step. */
    fun autoSetup(
        request: AutoSetupRequest,
        draft: PlannerProject = autoSetupDraft(request),
    ) {
        mutateProject { draft.copy(pixelsPerMeter = pixelsPerMeter) }
        _uiState.update { it.copy(selectedAssetIds = emptySet(), selectedRopeIndex = null) }
    }

    /** Spacing rules for the warnings; the stored auto setup follows so reopening it shows the same gaps. */
    fun setSpacing(rules: SpacingRules) = mutateProject { copy(spacing = rules, autoSetup = autoSetup?.copy(spacing = rules)) }

    /** Takes tents and zones off the plan; the camp keeps its details, site size and gaps, a template stays one. */
    fun resetProject() = show(_uiState.value.project.copy(assets = emptyList(), blockZones = emptyList(), autoSetup = null))

    private fun show(project: PlannerProject) {
        _uiState.update {
            it.copy(
                project = project,
                startCardDismissed = false,
                siteTooTight = false,
                selectedAssetIds = emptySet(),
                selectedRopeIndex = null,
                selectedZoneId = null,
                dragHints = null,
                currentTool = PlannerToolMode.Select,
                activePresetId = null,
                recentPresetIds = emptyList(),
                measurementStart = null,
                measurementEnd = null,
                pendingBlockZoneStart = null,
            )
        }
        resetHistory(_uiState.value.project)
    }

    // --- Notices, image export and tent types

    fun dismissNotice() = _uiState.update { it.copy(notice = null) }

    /** @param image the plan rendered by the canvas code (renderCampPng), so the export looks like the map. */
    fun exportPng(image: ImageBitmap) {
        storage.exportProjectPng(image) { _uiState.tell(Notice.EXPORT_FAILED) }
    }

    val canShare: Boolean get() = storage.canShare

    /** Offers the [image] to other apps, named after the camp. */
    fun sharePng(image: ImageBitmap) {
        storage.shareProjectPng(_uiState.value.project.fileName(), image) { _uiState.tell(Notice.EXPORT_FAILED) }
    }

    /** Adds or replaces a tent type (by id); marked as user-edited so built-in updates don't overwrite it. */
    fun savePreset(preset: TentPreset) {
        val saved = preset.copy(userModified = true)
        val old = presetsById[saved.id]
        _uiState.update { state -> state.copy(presets = (state.presets.filterNot { it.id == saved.id } + saved).sortedBy { it.name }) }
        camps.saveInventory()
        if (old == null) return recomputeWarnings()
        // Placed tents still on the old defaults follow the type; ones the user tuned keep their own values.
        mutateProject {
            copy(
                assets =
                    assets.map { a ->
                        if (a.presetId != old.id) return@map a
                        a.copy(
                            ropes = if (a.ropes == defaultRopes(old)) defaultRopes(saved) else a.ropes,
                            safetyMarginMeters =
                                if (a.safetyMarginMeters ==
                                    old.defaultSafetyMarginMeters
                                ) {
                                    saved.defaultSafetyMarginMeters
                                } else {
                                    a.safetyMarginMeters
                                },
                        )
                    },
            )
        }
        recomputeWarnings()
    }

    // --- Zoom (a view setting, not an undo step)

    fun zoomIn() = setZoomLive(_uiState.value.project.pixelsPerMeter * ZOOM_STEP)

    fun zoomOut() = setZoomLive(_uiState.value.project.pixelsPerMeter / ZOOM_STEP)

    /** Brings the whole site into view. */
    fun fitPlan() = _uiState.update { it.copy(fitRequests = it.fitRequests + 1) }

    fun setZoomLive(pixelsPerMeter: Float) {
        val target = pixelsPerMeter.coerceIn(PlannerDomainOps.MIN_PIXELS_PER_METER, PlannerDomainOps.MAX_PIXELS_PER_METER)
        if (abs(target - _uiState.value.project.pixelsPerMeter) < 0.01f) return
        _uiState.update { it.copy(project = it.project.copy(pixelsPerMeter = target)) }
    }

    // --- Moving and turning the selection

    /** Canvas drag; a live edit, committed by [finishInteractionWithGridSnap]. */
    fun dragSelection(deltaMeters: Vec2) {
        moveLive(deltaMeters)
        val state = _uiState.value
        val movedIds = movableAssetIds(state)
        if (movedIds.isEmpty()) return
        val hints = DragAssist.hints(state.project, presetsById, movedIds)
        // A small nudge falls back to where the tent stood, so there is nothing to align yet.
        val moved = state.project.assets.first { it.id in movedIds }
        val start = committedPositions()[moved.id] ?: moved.position
        val half = state.project.gridMeters / 2f
        _uiState.update {
            it.copy(
                dragHints =
                    hints.copy(
                        guideX = hints.guideX.takeIf { abs(moved.position.x - start.x) >= half },
                        guideY = hints.guideY.takeIf { abs(moved.position.y - start.y) >= half },
                    ),
            )
        }
    }

    /** Arrow keys: moves the selected tents or zone by exactly this much; live until [finishNudge]. */
    fun nudgeSelection(deltaMeters: Vec2) {
        if (_uiState.value.selectedZone != null) return editSelectedZone { ZoneOps.moved(it, deltaMeters, parcel) }
        moveLive(deltaMeters)
        val state = _uiState.value
        val movedIds = movableAssetIds(state)
        if (movedIds.isEmpty()) return
        val gaps = DragAssist.hints(state.project, presetsById, movedIds).gaps
        _uiState.update { it.copy(dragHints = DragHints(gaps = gaps)) }
    }

    fun finishNudge() {
        clearDragHints()
        commitHistory()
    }

    fun clearDragHints() {
        if (_uiState.value.dragHints != null) _uiState.update { it.copy(dragHints = null) }
    }

    private fun committedPositions(): Map<String, Vec2> =
        history.lastCommitted
            ?.assets
            ?.associate { it.id to it.position }
            .orEmpty()

    private fun moveLive(deltaMeters: Vec2) {
        val state = _uiState.value
        val movableIds = movableAssetIds(state)
        if (movableIds.isEmpty()) return
        val presets = presetsById
        val delta = PlannerDomainOps.clampDeltaForAssetsInParcel(state.project, presets, movableIds, deltaMeters)
        updateProjectLive {
            copy(
                assets =
                    assets.map { asset ->
                        val preset = presets[asset.presetId]
                        if (asset.id !in movableIds || preset == null) return@map asset
                        val target = Vec2(asset.position.x + delta.x, asset.position.y + delta.y)
                        asset.copy(position = constrainAssetCenterToParcel(target, preset, parcel, asset.rotationDeg))
                    },
            )
        }
    }

    /** End of a canvas drag (asset move or rope handle): snap moved assets and commit one undo step. */
    fun finishInteractionWithGridSnap() {
        val state = _uiState.value
        val movedIds = movableAssetIds(state)
        val presets = presetsById
        val committedPositions = committedPositions()
        val hints = state.dragHints
        clearDragHints()
        // The drag and its snap are one undo step; otherwise the first undo only "unsnaps" by millimetres.
        mutateProject(foldLiveEdits = true) {
            val snapped =
                assets.map { asset ->
                    val preset = presets[asset.presetId]
                    if (asset.id !in movedIds || preset == null) return@map asset
                    // Snap the move, not the position: off-grid layouts (auto setup) keep their exact gaps.
                    val start = committedPositions[asset.id] ?: asset.position
                    val raw = Vec2(asset.position.x - start.x, asset.position.y - start.y)
                    val grid = GeometryEngine.snapToGrid(raw, gridMeters)
                    // A guide line beats the grid: that is where the tent was shown to line up.
                    val delta =
                        Vec2(
                            if (hints?.guideX != null) raw.x + hints.shiftX else grid.x,
                            if (hints?.guideY != null) raw.y + hints.shiftY else grid.y,
                        )
                    val target = Vec2(start.x + delta.x, start.y + delta.y)
                    asset.copy(position = constrainAssetCenterToParcel(target, preset, parcel, asset.rotationDeg))
                }
            copy(assets = PlannerDomainOps.snapSailsToNeighbors(snapped, state.selectedAssetIds, presets, parcel))
        }
    }

    /** Two-finger rotate or rotate buttons; a live edit. */
    fun rotateSelected(deltaDeg: Float) {
        updateSelectedUnlocked(live = true) { rotatedInside(it, (it.rotationDeg + deltaDeg + 360f) % 360f) }
    }

    /** Rotation slider; live until [commitHistory]. */
    fun setSelectedRotation(value: Float) {
        updateSelectedUnlocked(live = true) { rotatedInside(it, value) }
    }

    /** Turning near the edge pushes the tent back in, like dragging does, so it never hangs over the parcel. */
    private fun rotatedInside(
        asset: PlacedAsset,
        rotationDeg: Float,
    ): PlacedAsset {
        val preset = presetsById[asset.presetId] ?: return asset.copy(rotationDeg = rotationDeg)
        val position = constrainAssetCenterToParcel(asset.position, preset, _uiState.value.project.parcel, rotationDeg)
        return asset.copy(rotationDeg = rotationDeg, position = position)
    }

    // --- Editing the selection

    /** Label text field (called per keystroke); live until the next commit. */
    fun setSelectedLabel(value: String) {
        // Not trimmed here: this runs per keystroke, and trimming would eat the space before the next word.
        val limited = value.take(60)
        updateSelectedUnlocked(live = true) { it.copy(label = limited) }
    }

    /** Locks all selected assets, or unlocks them if every one is already locked. */
    fun toggleLockSelected() {
        val state = _uiState.value
        if (state.selectedAssets.isEmpty()) return
        val lock = !state.selectionAllLocked
        mutateProject { copy(assets = assets.map { if (it.id in state.selectedAssetIds) it.copy(isLocked = lock) else it }) }
    }

    fun groupSelection() {
        val selected = _uiState.value.selectedAssetIds
        if (selected.size < 2) return
        val group = newId("group-")
        mutateProject { copy(assets = assets.map { if (it.id in selected) it.copy(groupId = group) else it }) }
    }

    fun ungroupSelection() {
        updateSelectedUnlocked { it.copy(groupId = null) }
    }

    /** Deletes the selected zone, or the selected assets except locked ones, which stay selected. False when nothing was deleted. */
    fun deleteSelection(): Boolean {
        _uiState.value.selectedZone?.let { zone ->
            mutateProject { copy(blockZones = blockZones.filterNot { it.id == zone.id }) }
            _uiState.update { it.copy(selectedZoneId = null) }
            return true
        }
        val deletable =
            _uiState.value.selectedAssets
                .filterNot { it.isLocked }
                .map { it.id }
                .toSet()
        if (deletable.isEmpty()) return false
        mutateProject { copy(assets = assets.filterNot { it.id in deletable }) }
        _uiState.update { it.copy(selectedAssetIds = it.selectedAssetIds - deletable, selectedRopeIndex = null) }
        return true
    }

    /** @param copySuffix appended to typed names, in the app language (e.g. "(copy)"). */
    fun duplicateSelection(copySuffix: String) {
        val state = _uiState.value
        if (state.selectedAssets.isEmpty()) return
        val step = maxOf(state.project.gridMeters, 0.5f)
        val presets = presetsById
        // Copies form groups of their own; sharing the original's group would move both together.
        val copiedGroups =
            state.selectedAssets
                .mapNotNull { it.groupId }
                .groupingBy { it }
                .eachCount()
                .filterValues { it > 1 }
                .mapValues { newId("group-") }
        val duplicates =
            state.selectedAssets.map { asset ->
                val target = Vec2(asset.position.x + step, asset.position.y + step)
                val preset = presets[asset.presetId]
                asset.copy(
                    id = newId(),
                    label = if (hasDefaultLabel(asset)) asset.label else "${asset.label} $copySuffix",
                    position = preset?.let { constrainAssetCenterToParcel(target, it, state.project.parcel, asset.rotationDeg) } ?: target,
                    groupId = copiedGroups[asset.groupId],
                    // A copy starts unlocked so it can be moved away from the original.
                    isLocked = false,
                )
            }
        mutateProject { copy(assets = assets + duplicates) }
        _uiState.update { it.copy(selectedAssetIds = duplicates.map { asset -> asset.id }.toSet()) }
    }

    // --- Ropes of the selection

    fun toggleRopesForSelected() {
        updateSelectedUnlocked { it.copy(showRopes = !it.showRopes) }
    }

    fun addRopeToSelected() {
        val presets = presetsById
        updateSelectedUnlocked { asset ->
            val preset = presets[asset.presetId] ?: return@updateSelectedUnlocked asset
            asset.copy(ropes = asset.ropes + PlannerDomainOps.newRope(asset, preset), showRopes = true)
        }
        _uiState.update {
            it.copy(
                selectedRopeIndex =
                    it.selectedAssets
                        .firstOrNull()
                        ?.ropes
                        ?.lastIndex,
            )
        }
    }

    /** Removes the selected rope, or the last one when none is selected. */
    fun removeRopeFromSelected() {
        val index = _uiState.value.selectedRopeIndex
        updateSelectedUnlocked { asset -> asset.copy(ropes = asset.ropes.filterIndexed { i, _ -> i != (index ?: asset.ropes.lastIndex) }) }
        _uiState.update { it.copy(selectedRopeIndex = null) }
    }

    fun restoreDefaultRopesForSelected() {
        val presets = presetsById
        updateSelectedUnlocked { asset -> presets[asset.presetId]?.let { asset.copy(ropes = defaultRopes(it), showRopes = true) } ?: asset }
        _uiState.update {
            it.copy(
                selectedRopeIndex =
                    it.selectedAssets
                        .firstOrNull()
                        ?.ropes
                        ?.indices
                        ?.firstOrNull(),
            )
        }
    }

    fun setSelectedRopeLengthScale(value: Float) = updateSelectedRope { _, rope -> rope.copy(lengthMeters = value.coerceIn(0.3f, 6.0f)) }

    fun setSelectedRopeAngleOffset(value: Float) =
        updateSelectedRope { _, rope -> rope.copy(outwardAngleDeg = value.coerceIn(-180f, 180f)) }

    fun setSelectedRopeAnchorX(value: Float) = updateSelectedRope { _, rope -> rope.copy(localX = value) }

    fun setSelectedRopeAnchorY(value: Float) = updateSelectedRope { _, rope -> rope.copy(localY = value) }

    /** Canvas drag of a rope's stake; committed by [finishInteractionWithGridSnap] at drag end. */
    fun updateRopeStakeWorld(
        ropeIndex: Int,
        world: Vec2,
    ) {
        updateSelectedRope(ropeIndex) { asset, rope ->
            val anchorWorld = GeometryEngine.worldPoint(asset, Vec2(rope.localX, rope.localY))
            val dx = world.x - anchorWorld.x
            val dy = world.y - anchorWorld.y
            val absoluteDeg = GeometryEngine.radToDeg(atan2(dy.toDouble(), dx.toDouble()))
            rope.copy(
                lengthMeters = sqrt(dx * dx + dy * dy).coerceIn(0.3f, 8.0f),
                outwardAngleDeg = PlannerDomainOps.normalizeDegrees(absoluteDeg - asset.rotationDeg),
            )
        }
        selectRopeIndex(ropeIndex)
    }

    /** Canvas drag of a rope's anchor; snaps to the preset's anchor slots. Committed at drag end. */
    fun updateRopeAnchorWorld(
        ropeIndex: Int,
        world: Vec2,
    ) {
        val presets = presetsById
        updateSelectedRope(ropeIndex) { asset, rope ->
            val local = GeometryEngine.localPoint(asset, world)
            val snapped = presets[asset.presetId]?.let { GeometryEngine.snapLocalAnchorToPreset(local, it) } ?: local
            rope.copy(localX = snapped.x, localY = snapped.y)
        }
        selectRopeIndex(ropeIndex)
    }

    // --- Undo

    fun undo() {
        commitHistory()
        history.undo()?.let(::restoreFromHistory)
    }

    fun redo() {
        commitHistory()
        history.redo()?.let(::restoreFromHistory)
    }

    /**
     * Turns pending live edits into one undo step. Called when a slider is released, and implicitly
     * before every discrete edit and before undo/redo. No-op if nothing changed (zoom is ignored).
     */
    fun commitHistory() {
        val current = _uiState.value.project
        val lastCommitted = history.lastCommitted
        if (lastCommitted != null && sameIgnoringZoom(lastCommitted, current)) return
        history.push(current)
        publishUndoFlags()
    }

    private fun restoreFromHistory(snapshot: PlannerProject) {
        _uiState.update {
            it.copy(
                // Undo restores content, not the view: keep the current zoom.
                project = snapshot.copy(pixelsPerMeter = it.project.pixelsPerMeter),
                selectedAssetIds = emptySet(),
                selectedRopeIndex = null,
            )
        }
        publishUndoFlags()
        recomputeWarnings()
    }

    private fun resetHistory(project: PlannerProject) {
        history.reset(project)
        publishUndoFlags()
        recomputeWarnings()
    }

    private fun publishUndoFlags() = _uiState.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }

    // --- Edit plumbing

    /**
     * @param foldLiveEdits true when [transform] finishes the pending live edit (drag end + grid snap),
     * so both become one undo step. Otherwise pending live edits stay a separate step.
     */
    private fun mutateProject(
        foldLiveEdits: Boolean = false,
        transform: PlannerProject.() -> PlannerProject,
    ) {
        if (!foldLiveEdits) commitHistory()
        updateProjectLive(transform)
        commitHistory()
    }

    private fun updateProjectLive(transform: PlannerProject.() -> PlannerProject) {
        val current = _uiState.value.project
        val next = current.transform()
        if (next == current) return
        _uiState.update { it.copy(project = next) }
        recomputeWarnings()
    }

    private fun recomputeWarnings() {
        val state = _uiState.value
        val report = PlanChecker.evaluate(state.project, state.presets)
        _uiState.update {
            it.copy(
                warnings = report.issues,
                warningAssetIds = report.warningCollisions,
                hardCollisionAssetIds = report.hardCollisions,
                hiddenRopeIndices = report.hiddenRopeIndices,
            )
        }
    }

    /** Applies [transform] to every selected asset that isn't locked. */
    private fun updateSelectedUnlocked(
        live: Boolean = false,
        transform: (PlacedAsset) -> PlacedAsset,
    ) {
        val selected = _uiState.value.selectedAssetIds
        if (selected.isEmpty()) return
        val apply: PlannerProject.() -> PlannerProject = {
            copy(assets = assets.map { if (it.id in selected && !it.isLocked) transform(it) else it })
        }
        if (live) updateProjectLive(apply) else mutateProject(transform = apply)
    }

    /** Live edit of rope [ropeIndex] (default: the selected rope) on every selected, unlocked asset. */
    private fun updateSelectedRope(
        ropeIndex: Int? = _uiState.value.selectedRopeIndex,
        transform: (PlacedAsset, AssetRope) -> AssetRope,
    ) {
        val index = ropeIndex ?: return
        updateSelectedUnlocked(live = true) { asset ->
            if (index !in asset.ropes.indices) return@updateSelectedUnlocked asset
            asset.copy(ropes = asset.ropes.toMutableList().also { it[index] = transform(asset, it[index]) })
        }
    }

    /** Selected assets plus everything in their groups, minus locked assets: what a drag moves. */
    private fun movableAssetIds(state: PlannerUiState): Set<String> {
        val selectedGroups = state.selectedAssets.mapNotNull { it.groupId }.toSet()
        return state.project.assets
            .filter { (it.id in state.selectedAssetIds || it.groupId in selectedGroups) && !it.isLocked }
            .map { it.id }
            .toSet()
    }

    private companion object {
        const val AUTO_SAVE_DELAY_MS = 1200L
        const val ZOOM_STEP = 1.15f
    }
}
