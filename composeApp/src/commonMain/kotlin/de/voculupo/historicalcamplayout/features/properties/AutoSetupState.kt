package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerJson
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayout
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayoutResult
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.resized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val DRAFT_DELAY_MS = 60L
private const val SUGGESTION_DELAY_MS = 250L

internal enum class AreaSearch { Idle, Running, NotFound }

/** What the auto setup knows and has worked out so far, the same for the steps on phones and the one page on desktops. */
@Stable
internal class AutoSetupState(
    request: MutableState<AutoSetupRequest>,
    width: MutableState<String>,
    height: MutableState<String>,
    unknown: MutableState<Boolean>,
    picked: MutableState<Boolean>,
    seenTypes: MutableState<List<String>>,
    /** The site as it is on the plan; another size stretches its shape. */
    private val site: Parcel,
) {
    var req by request
        private set
    var widthInput by width
        private set
    var heightInput by height
        private set

    /** The user doesn't know the site: the smallest area for the chosen tents counts, not the typed size. */
    var sizeUnknown by unknown
        private set

    /** Until the user picks a shape, the one that suits the site best is taken. */
    var shapePicked by picked
        private set

    /** Tent and sail types touched in this setup; they keep their card at 0. */
    var seen by seenTypes
        private set
    var result by mutableStateOf(AutoLayoutResult(emptyList(), emptyList(), emptyList(), req.spacing.tentToTent, emptyList()))

    /** Every shape once, without fine-tuning. */
    var drafts by mutableStateOf<Map<RingShape, AutoLayoutResult>>(emptyMap())
        private set

    /** The shapes to choose from. They keep their places while only the choice changes. */
    private var suggested by mutableStateOf<List<RingShape>>(emptyList())
    private var rankedFor: AutoSetupRequest? = null
    private var draftedFor: AutoSetupRequest? = null
    val suggestions get() =
        if (req.tentPresetIds.isEmpty()) {
            emptyList()
        } else {
            suggested.mapNotNull { shape -> drafts[shape]?.takeIf { it.assets.isNotEmpty() }?.let { shape to it } }
        }

    /** The first drafts are still being made; the page keeps the room for them. */
    val awaitsSuggestions get() = req.tentPresetIds.isNotEmpty() && drafts.isEmpty()
    var search by mutableStateOf(AreaSearch.Idle)

    /** Smallest area on which everything fits as wanted; looked for when the size is unknown or too tight. */
    var needed by mutableStateOf<Parcel?>(null)

    val typedParcel: Parcel?
        get() {
            val width = parsePositive(widthInput) ?: return null
            // A size nobody knows yet has no special shape either.
            return parsePositive(heightInput)?.let { if (sizeUnknown) Parcel(width, it) else site.resized(width, it) }
        }

    /** The size to offer when the site is too tight. */
    val betterSize get() =
        needed?.takeIf { isTight && (it.widthMeters != req.parcel.widthMeters || it.heightMeters != req.parcel.heightMeters) }
    val hasContent get() = req.tentPresetIds.isNotEmpty() || req.sailPresetIds.isNotEmpty()
    val sizeReady get() = if (sizeUnknown) needed != null else typedParcel != null
    val isTight get() = result.skipped.isNotEmpty() || result.ropesOutside > 0 || result.walkwayMeters < req.spacing.tentToTent

    fun change(request: AutoSetupRequest) {
        req = request
    }

    fun changeTent(
        preset: TentPreset,
        add: Boolean,
        presetsById: Map<String, TentPreset>,
    ) {
        if (preset.id !in seen) seen = seen + preset.id
        req = req.withTent(preset, add, presetsById)
    }

    fun changeSail(
        preset: TentPreset,
        add: Boolean,
    ) {
        if (preset.id !in seen) seen = seen + preset.id
        req = req.withSail(preset.id, add)
    }

    fun pickShape(shape: RingShape) {
        shapePicked = true
        if (shape !in suggested) suggested = suggested + shape
        req = req.copy(shape = shape)
    }

    fun typeSize(
        width: String,
        height: String,
    ) {
        widthInput = width
        heightInput = height
        typedParcel?.let { req = req.copy(parcel = it, clusterPins = emptyList()) }
    }

    fun changeUnknown(unknown: Boolean) {
        sizeUnknown = unknown
        if (!unknown) typeSize(widthInput, heightInput)
    }

    /** The site gets the size the chosen camp needs. */
    fun growSite() {
        val size = needed ?: return
        if (sizeUnknown) req = req.copy(parcel = size) else typeSize(fmt(size.widthMeters), fmt(size.heightMeters))
        req = req.withoutPins()
    }

    /** Fills in the best shape while the user has not picked one. */
    fun showDrafts(
        all: Map<RingShape, AutoLayoutResult>,
        request: AutoSetupRequest,
    ) {
        drafts = all
        draftedFor = request
        // Another shape brings another size with it when the site is unknown; that is no reason to rank anew.
        val wish = req.copy(shape = RingShape.U_SHAPE, parcel = if (sizeUnknown) Parcel(1f, 1f) else req.parcel).withoutPins()
        if (wish == rankedFor && suggested.isNotEmpty()) return
        rankedFor = wish
        val best = bestShapes(all).map { it.first }
        if (!shapePicked) best.firstOrNull()?.let { req = req.copy(shape = it) }
        suggested = if (req.shape in best) best else best + req.shape
    }

    /** Shows the ready-made draft of the chosen shape at once; fine-tuning it takes seconds on phones. */
    fun showChosenDraft() {
        if (draftedFor == req.anyShape()) drafts[req.shape]?.let { result = it }
    }
}

/** [compareShapes]: whether the suggestions are needed yet; drafting all shapes takes a moment on phones. */
@Composable
internal fun rememberAutoSetupState(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
    userZones: List<BlockZone>,
    rearrange: Boolean,
    compareShapes: Boolean,
    startTents: List<String> = emptyList(),
): AutoSetupState {
    // Saveable so rotating the device keeps the half-done setup.
    val request =
        rememberSaveable(
            stateSaver = jsonSaver<AutoSetupRequest>(),
        ) {
            val new = AutoSetupRequest(project.parcel, startTents, emptyList(), VisitorSide.BOTTOM, shape = RingShape.U_SHAPE)
            val last = project.autoSetup ?: new
            // Spots picked for another site mean nothing on this one.
            val onSite = if (last.parcel == project.parcel) last else last.copy(parcel = project.parcel).withoutPins()
            mutableStateOf(onSite.copy(spacing = project.spacing))
        }
    val width = rememberSaveable { mutableStateOf(fmt(request.value.parcel.widthMeters)) }
    val height = rememberSaveable { mutableStateOf(fmt(request.value.parcel.heightMeters)) }
    val unknown = rememberSaveable { mutableStateOf(false) }
    val picked = rememberSaveable { mutableStateOf(project.autoSetup != null) }
    val seen = rememberSaveable { mutableStateOf((request.value.tentPresetIds + request.value.sailPresetIds).distinct()) }
    val state = remember { AutoSetupState(request, width, height, unknown, picked, seen, project.parcel) }
    val req = state.req
    val kept =
        remember(project, req.replaceExisting, rearrange, presetsById) {
            PlannerDomainOps.keptInAutoSetup(project, req, rearrange, presetsById)
        }
    // Drafts are made off the main thread: the optimizer needs a moment on phones, taps must stay smooth.
    LaunchedEffect(req, presetsById, userZones, kept) {
        state.showChosenDraft()
        // Several quick taps on + need only the last draft.
        delay(DRAFT_DELAY_MS)
        state.result = draftInBackground(req, presetsById, userZones, kept)
    }
    val anyShape = req.anyShape()
    // Without a size the shapes would be ranked on a site nobody has: the best one there may not fit on the one found later.
    val compare = compareShapes && (!state.sizeUnknown || state.needed != null)
    LaunchedEffect(anyShape, presetsById, userZones, kept, compare) {
        if (!compare) return@LaunchedEffect
        delay(SUGGESTION_DELAY_MS)
        val drafts = RingShape.entries.associateWith { draftInBackground(anyShape.copy(shape = it), presetsById, userZones, kept) }
        state.showDrafts(drafts, anyShape)
    }
    val search = state.hasContent && (state.sizeUnknown || state.isTight)
    // Neither the size nor the pins count: the search starts from the typed size, and its own result must not restart it.
    val wanted =
        anyShape
            .copy(
                parcel = state.typedParcel ?: project.parcel,
                shape = if (state.shapePicked) req.shape else RingShape.U_SHAPE,
            ).withoutPins()
    LaunchedEffect(wanted, presetsById, userZones, kept, search, state.sizeUnknown) {
        state.needed = null
        state.search = if (search) AreaSearch.Running else AreaSearch.Idle
        if (!search) return@LaunchedEffect
        delay(SUGGESTION_DELAY_MS)
        val found =
            withContext(Dispatchers.Default) { AutoLayout.requiredParcel(wanted, presetsById, userZones, kept) { ensureActive() } }
        state.needed = found
        state.search = if (found == null) AreaSearch.NotFound else AreaSearch.Idle
        if (state.sizeUnknown) state.growSite()
    }
    return state
}

/** The request all shapes are drafted for: neither the chosen one nor fine-tuning counts. */
private fun AutoSetupRequest.anyShape() = copy(shape = RingShape.U_SHAPE, optimize = false)

/** A draft off the main thread that stops as soon as nobody waits for it any more. */
private suspend fun draftInBackground(
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    userZones: List<BlockZone>,
    kept: List<PlacedAsset>,
): AutoLayoutResult =
    withContext(Dispatchers.Default) {
        var n = 0
        AutoLayout.generate(req, presetsById, userZones, kept, checkActive = { ensureActive() }) { "$it${n++}" }
    }

/** Keeps a half-done edit when the device is rotated. */
internal inline fun <reified T : Any> jsonSaver() =
    Saver<T, String>(
        save = { PlannerJson.json.encodeToString(it) },
        restore = { PlannerJson.json.decodeFromString<T>(it) },
    )
