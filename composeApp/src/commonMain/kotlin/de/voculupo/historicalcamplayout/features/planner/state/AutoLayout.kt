package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.IssueKind
import de.voculupo.historicalcamplayout.MIN_ZONE_CLEAR
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlanChecker
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.SQUEEZED_WALKWAY
import de.voculupo.historicalcamplayout.SailCloth
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.SpacingRules
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.capped
import de.voculupo.historicalcamplayout.covers
import de.voculupo.historicalcamplayout.resized
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** A draggable part of the draft: a sail ring (index into clusterPins) or a free area (index into freeAreas). */
data class BlockKey(
    val isRing: Boolean,
    val index: Int,
)

data class LayoutBlock(
    val key: BlockKey,
    val anchor: Vec2,
    /** What you grab in the preview: the sails/free area, or the tents of a ring without a centre. */
    val bounds: Rect,
    val assetIds: Set<String>,
    val zoneIds: Set<String>,
)

data class AutoLayoutResult(
    val assets: List<PlacedAsset>,
    val zones: List<BlockZone>,
    /** Names of tents that did not fit, lowest priority last in the request. */
    val skipped: List<String>,
    val walkwayMeters: Float,
    val blocks: List<LayoutBlock>,
    /** Tents that had to leave their spot in the arrangement to fit (search fallback). */
    val displaced: Int = 0,
    /** Tents the optimizer may move: searched spots and edge / spread tents. Ring spots keep their shape. */
    val movableIds: Set<String> = emptySet(),
    /** The existing tents the draft was planned around, moved onto the requested parcel. */
    val kept: List<PlacedAsset> = emptyList(),
    /** The draft was only allowed spots with every guy rope pegged inside the parcel. */
    val ropesInside: Boolean = true,
    /** Tents and sails with a rope beyond the parcel edge. */
    val ropesOutside: Int = 0,
    /** Distance the draft kept between fires and tents; less than asked for when space was short. */
    val fireMeters: Float = SpacingRules().fireToTent,
)

/**
 * Builds a camp draft. Rings: sun sails in the middle, a fire pit in front of them (or in the middle itself), tents
 * around them with the entry (local -y, like the Saxon porch) facing the centre, the open side toward the visitors.
 * The ring bends to the parcel: an oval, or a U with a longer or shorter back row. Free areas become block zones.
 * Rings, lanes and areas sit in a row along the visitor edge unless pinned. Tents are then fitted into the parcel in
 * priority order; when space runs out the walkway shrinks step by step (down to cloth to cloth), then guy ropes may
 * leave the parcel, and at last the lowest-priority tents are left out.
 */
internal object AutoLayout {
    /**
     * Walkways tried when tents don't fit, on top of the tents' safety margins; the last one is cloth to cloth
     * (common when space is short). Ropes still never run into another tent's body; that stays a hard collision.
     */
    private val COMPRESS_STEPS = listOf(1.0f, 0.5f, 0.2f, 0f)

    /** Walkway from which on ropes may leave the parcel, when the tents don't fit otherwise. */
    private const val ROPES_OUTSIDE_FROM = 0.5f

    /**
     * @param obstacleAssets tents that stay on the plan. With [AutoSetupRequest.replaceExisting] these are the ones the
     * user locked: they count as part of the request (the camp has as many tents as asked for, locked ones included).
     * @param checkActive called now and then; may throw to stop a draft nobody waits for any more.
     */
    fun generate(
        req: AutoSetupRequest,
        presetsById: Map<String, TentPreset>,
        obstacleZones: List<BlockZone> = emptyList(),
        obstacleAssets: List<PlacedAsset> = emptyList(),
        checkActive: () -> Unit = {},
        newId: (prefix: String) -> String,
    ): AutoLayoutResult {
        val job = Job(req, presetsById, obstacleZones, obstacleAssets, checkActive, newId)
        val result = job.draft()
        return result.copy(kept = job.kept, ropesOutside = job.ropesOutside(result))
    }

    /** One request with everything it is planned around. */
    private class Job(
        request: AutoSetupRequest,
        private val presetsById: Map<String, TentPreset>,
        private val zones: List<BlockZone>,
        obstacleAssets: List<PlacedAsset>,
        private val checkActive: () -> Unit,
        private val newId: (prefix: String) -> String,
    ) {
        /** Existing tents move onto the new parcel first, so the draft plans around where they will really stand. */
        val kept =
            PlannerDomainOps
                .clampAssetsToParcel(
                    PlannerProject(parcel = request.parcel, assets = obstacleAssets),
                    presetsById,
                ).assets
        private val lockedSails: List<PlacedAsset?>
        private val req: AutoSetupRequest

        init {
            val locked = if (request.replaceExisting) kept.toMutableList() else mutableListOf()

            fun take(presetId: String) = locked.firstOrNull { it.presetId == presetId }?.also { locked -= it }
            lockedSails = request.sailPresetIds.map(::take)
            // From the end, so the free tents keep the better spots.
            val open =
                request.tentPresetIds.indices
                    .reversed()
                    .filter { take(request.tentPresetIds[it]) == null }
                    .reversed()
            req =
                request.copy(
                    tentPresetIds = open.map { request.tentPresetIds[it] },
                    tentRings = open.map { request.tentRings.getOrNull(it) },
                )
        }

        private val ringCache = mutableMapOf<Triple<SpacingRules, Boolean, Boolean>, List<Block>>()
        private val fireOrders =
            if (req.freeAreas.any {
                    it.kind == FreeAreaKind.FIRE && it.position == null
                }
            ) {
                listOf(true, false)
            } else {
                listOf(true)
            }

        private fun attempt(
            rules: SpacingRules,
            ropesInside: Boolean,
            fireFirst: Boolean,
            bend: Boolean,
            maxSkipped: Int,
        ): AutoLayoutResult? {
            checkActive()
            val draft =
                DraftBuilder(
                    req,
                    presetsById,
                    zones,
                    kept,
                    rules,
                    ropesInside,
                    fireFirst,
                    bend,
                    lockedSails,
                    ringCache,
                    maxSkipped,
                    newId,
                ).build()
                    ?: return null
            return repair(draft, req.parcel, presetsById, zones, kept)
        }

        /** Whether everything fits with the user's own gaps and all ropes inside. */
        fun fitsAsWanted() =
            fireOrders.any {
                val draft = attempt(req.spacing, ropesInside = true, fireFirst = it, bend = true, maxSkipped = 0)
                // Tents only get spots with their ropes inside, but the sails in the middle are placed without asking.
                draft != null && ropesOutside(draft) == 0
            }

        /** Tents and sails of [result] with a rope beyond the parcel edge. */
        fun ropesOutside(result: AutoLayoutResult): Int {
            val camp = PlannerProject(parcel = req.parcel, assets = result.assets + kept)
            val hidden = SailJoins.hiddenRopeIndices(camp, presetsById.values.toList())
            return result.assets.count { PlanChecker.ropeLeaves(it, req.parcel, hidden[it.id].orEmpty()) }
        }

        fun draft(): AutoLayoutResult {
            // The chosen walkway is the user's call: only narrow it when that fits more tents.
            val walkways = listOf(req.spacing.tentToTent) + COMPRESS_STEPS.filter { it < req.spacing.tentToTent }
            val squeezed = walkways.map { if (it < req.spacing.tentToTent) req.spacing.capped(it) else req.spacing }
            // Tents that stand close by choice leave nothing to squeeze but the fire distance.
            val closeToFire = req.spacing.copy(fireToTent = min(req.spacing.fireToTent, MIN_ZONE_CLEAR))
            val gaps = if (req.spacing.tentToTent < SQUEEZED_WALKWAY) (squeezed + closeToFire).distinct() else squeezed
            val tries = gaps.map { it to true } + gaps.filter { it.tentToTent <= ROPES_OUTSIDE_FROM }.map { it to false }
            // Where even the bent ring overflows, the plain one sometimes leaves better gaps for the tents beside it.
            val bends = if (req.shape == RingShape.EDGE || req.shape == RingShape.SPREAD) listOf(true) else listOf(true, false)
            val orders = fireOrders.flatMap { fire -> bends.map { fire to it } }
            val attempts = tries.flatMap { t -> orders.map { t to it } }
            var best: AutoLayoutResult? = null
            for ((t, order) in attempts) {
                val (rules, ropesInside) = t
                val (fireFirst, bend) = order
                val next = attempt(rules, ropesInside, fireFirst, bend, best?.skipped?.size ?: Int.MAX_VALUE)
                if (next != null && best.let { it == null || rank(next) < rank(it) }) best = next
                if (best?.skipped?.isEmpty() == true) break
            }
            val result = best!!
            return if (req.optimize) tuned(result) else result
        }

        /** Fewest left out; the tent of honour is the last one to go. */
        private fun rank(r: AutoLayoutResult): Int {
            val first = req.tentPresetIds.firstOrNull()
            return r.skipped.size * 2 + if (first != null && r.assets.none { it.presetId == first }) 1 else 0
        }

        private fun tuned(result: AutoLayoutResult): AutoLayoutResult {
            val refined = LayoutRefiner.refine(result, req, presetsById, zones, kept, checkActive)
            if (refined === result) return result
            val tuned = repair(refined, req.parcel, presetsById, zones, kept)

            fun warnings(r: AutoLayoutResult) =
                PlanChecker
                    .evaluate(
                        PlannerProject(parcel = req.parcel, assets = r.assets + kept, blockZones = r.zones + zones, spacing = req.spacing),
                        presetsById.values.toList(),
                    ).issues
                    .count {
                        it.kind in
                            setOf(IssueKind.NARROW_WALKWAY, IssueKind.NEAR_PATH, IssueKind.NEAR_FIRE, IssueKind.ROPE_OUTSIDE_PARCEL)
                    }
            return if (tuned.skipped.size <= result.skipped.size && warnings(tuned) <= warnings(result)) tuned else result
        }
    }

    /**
     * Last safety net, checked with the app's own rules: while a tent still has a hard collision (body,
     * rope, closed zone), stands outside the parcel or blocks a door, the lowest-priority tent involved
     * is left out. Sails and existing assets are never removed.
     */
    private fun repair(
        result: AutoLayoutResult,
        parcel: Parcel,
        presetsById: Map<String, TentPreset>,
        obstacleZones: List<BlockZone>,
        obstacleAssets: List<PlacedAsset>,
    ): AutoLayoutResult {
        val known = obstacleAssets.filter { it.presetId in presetsById }
        val presets = presetsById.values.toList()
        var assets = result.assets
        val dropped = mutableListOf<PlacedAsset>()
        while (true) {
            val all = assets + known
            val report =
                PlanChecker.evaluate(
                    PlannerProject(parcel = parcel, assets = all, blockZones = result.zones + obstacleZones),
                    presets,
                    autoZonesHard = true,
                )
            val bad = report.hardCollisions.toMutableSet()
            all.forEach { a ->
                val p = presetsById.getValue(a.presetId)
                val b = GeometryEngine.assetBodyAabb(a, p)
                if (b.left < 0f || b.top < 0f || b.right > parcel.widthMeters || b.bottom > parcel.heightMeters ||
                    !parcel.covers(GeometryEngine.assetWorldOutline(a, p))
                ) {
                    bad += a.id
                }
                all.forEach { o ->
                    if (o !== a && GeometryEngine.blocksEntry(a, p, o, presetsById.getValue(o.presetId))) bad += listOf(a.id, o.id)
                }
            }
            val victim = assets.lastOrNull { it.id in bad && !GeometryEngine.isSunSailPreset(presetsById.getValue(it.presetId)) } ?: break
            assets = assets - victim
            dropped += victim
        }
        if (dropped.isEmpty()) return result
        val gone = dropped.map { it.id }.toSet()
        return result.copy(
            assets = assets,
            skipped = result.skipped + dropped.map { presetsById.getValue(it.presetId).name },
            blocks = result.blocks.map { it.copy(assetIds = it.assetIds - gone) },
            movableIds = result.movableIds - gone,
        )
    }

    /** Parcel sizes the area search tries: half metres, like pitches are measured out. */
    private const val AREA_STEP = 0.5f
    private const val MAX_AREA_GROWTH = 16f
    private const val MAX_ROUNDING_TRIES = 8

    /**
     * Smallest parcel (in [AREA_STEP]s) on which everything in [req] fits with the chosen gaps: no tent
     * left out, no walkway squeezed, no rope outside. Keeps the shape of the current parcel while growing, then trims width
     * and depth one after the other. Pins are dropped (they are absolute positions). Null when nothing is
     * chosen or even a [MAX_AREA_GROWTH] times bigger parcel is not enough.
     */
    fun requiredParcel(
        req: AutoSetupRequest,
        presetsById: Map<String, TentPreset>,
        obstacleZones: List<BlockZone> = emptyList(),
        obstacleAssets: List<PlacedAsset> = emptyList(),
        checkActive: () -> Unit = {},
    ): Parcel? {
        if (req.tentPresetIds.isEmpty() && req.sailPresetIds.isEmpty() && req.freeAreas.isEmpty()) return null
        // The optimizer only polishes; whether things fit is decided by the draft.
        val base = req.copy(optimize = false, clusterPins = emptyList(), freeAreas = req.freeAreas.map { it.copy(position = null) })

        fun fits(p: Parcel): Boolean {
            var n = 0
            return Job(base.copy(parcel = p), presetsById, obstacleZones, obstacleAssets, checkActive) { "$it${n++}" }.fitsAsWanted()
        }

        fun up(v: Float) = ceil(v / AREA_STEP) * AREA_STEP
        val w0 = max(req.parcel.widthMeters, AREA_STEP)
        val h0 = max(req.parcel.heightMeters, AREA_STEP)
        var hi = 1f
        while (!fits(req.parcel.resized(w0 * hi, h0 * hi))) {
            hi *= 2f
            if (hi > MAX_AREA_GROWTH || max(w0, h0) * hi > Parcel.MAX_METERS) return null
        }
        var lo = 0f
        while ((hi - lo) * max(w0, h0) > AREA_STEP) {
            val mid = (lo + hi) / 2f
            if (fits(req.parcel.resized(w0 * mid, h0 * mid))) hi = mid else lo = mid
        }
        // Rounding up can move rings around; only sizes that were checked are kept.
        var w = up(w0 * hi)
        var h = up(h0 * hi)
        var tries = 0
        while (!fits(req.parcel.resized(w, h))) {
            if (++tries > MAX_ROUNDING_TRIES) return req.parcel.resized(w0 * hi, h0 * hi)
            w += AREA_STEP
            h += AREA_STEP
        }

        fun trim(
            v: Float,
            ok: (Float) -> Boolean,
        ): Float {
            var bad = 0f
            var good = v
            while (good - bad > AREA_STEP) {
                val mid = up((bad + good) / 2f)
                if (mid >= good) break
                if (ok(mid)) good = mid else bad = mid
            }
            return good
        }
        w = trim(w) { fits(req.parcel.resized(it, h)) }
        h = trim(h) { fits(req.parcel.resized(w, it)) }
        return req.parcel.resized(w, h)
    }

    /** Rings the request produces: one per sail or joined group of sails; at least one. */
    fun ringCount(
        req: AutoSetupRequest,
        presetsById: Map<String, TentPreset>,
    ): Int {
        val sails = req.sailPresetIds.mapNotNull { presetsById[it]?.takeIf(GeometryEngine::isSunSailPreset) }
        return max(1, SailCloth.groups(sails, req.joinSails, req.sailCuts).size)
    }
}
