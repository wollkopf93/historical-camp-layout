package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.IssueKind
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlanChecker
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.SpacingRules
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.capped
import kotlin.math.ceil
import kotlin.math.max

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
)

/**
 * Builds a camp draft. Rings: sun sails in the middle, tents around them with the entry
 * (local -y, like the Saxon porch) facing the centre, the open side toward the visitors. Free areas
 * become block zones. Rings, lanes and areas sit in a row along the visitor edge unless pinned.
 * Tents are then fitted into the parcel in priority order; when space runs out the walkway shrinks
 * step by step (down to cloth to cloth) and the lowest-priority tents are left out.
 */
internal object AutoLayout {
    /**
     * Walkways tried when tents don't fit: guy ropes plus 1 m to pass, then cloth to cloth (common when
     * space is short). Ropes still never run into another tent's body; that stays a hard collision.
     */
    private val COMPRESS_STEPS = listOf(1.0f, 0f)

    fun generate(
        req: AutoSetupRequest,
        presetsById: Map<String, TentPreset>,
        obstacleZones: List<BlockZone> = emptyList(),
        obstacleAssets: List<PlacedAsset> = emptyList(),
        newId: (prefix: String) -> String,
    ): AutoLayoutResult {
        // Existing tents move onto the new parcel first, so the draft plans around where they will really stand.
        val kept = PlannerDomainOps.clampAssetsToParcel(PlannerProject(parcel = req.parcel, assets = obstacleAssets), presetsById).assets
        return draft(req, presetsById, obstacleZones, kept, newId).copy(kept = kept)
    }

    private fun draft(
        req: AutoSetupRequest,
        presetsById: Map<String, TentPreset>,
        obstacleZones: List<BlockZone>,
        obstacleAssets: List<PlacedAsset>,
        newId: (prefix: String) -> String,
    ): AutoLayoutResult {
        // strict: the user's own gaps, so the draft must not cause walkway warnings; squeezed drafts may.
        fun attempt(
            rules: SpacingRules,
            strict: Boolean,
        ) = repair(
            DraftBuilder(req, presetsById, obstacleZones, obstacleAssets, rules, strict, newId).build(),
            req.parcel,
            presetsById,
            obstacleZones,
            obstacleAssets,
        )
        var result = attempt(req.spacing, strict = true)
        // The chosen walkway is the user's call: only narrow it when that fits more tents.
        for (clear in COMPRESS_STEPS.filter { it < req.spacing.tentToTent }) {
            if (result.skipped.isEmpty()) break
            val tight = attempt(req.spacing.capped(clear), strict = false)
            if (tight.skipped.size < result.skipped.size) result = tight
        }
        if (!req.optimize) return result
        val tuned =
            repair(
                LayoutRefiner.refine(result, req, presetsById, obstacleZones, obstacleAssets),
                req.parcel,
                presetsById,
                obstacleZones,
                obstacleAssets,
            )

        fun walkwayWarnings(r: AutoLayoutResult) =
            PlanChecker
                .evaluate(
                    PlannerProject(parcel = req.parcel, assets = r.assets + obstacleAssets, spacing = req.spacing),
                    presetsById.values.toList(),
                ).issues
                .count { it.kind == IssueKind.NARROW_WALKWAY }
        val keepTuned = tuned.skipped.size <= result.skipped.size && walkwayWarnings(tuned) <= walkwayWarnings(result)
        return if (keepTuned) tuned else result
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
                if (b.left < 0f || b.top < 0f || b.right > parcel.widthMeters || b.bottom > parcel.heightMeters) bad += a.id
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
     * left out, no walkway squeezed. Keeps the shape of the current parcel while growing, then trims width
     * and depth one after the other. Pins are dropped (they are absolute positions). Null when nothing is
     * chosen or even a [MAX_AREA_GROWTH] times bigger parcel is not enough.
     */
    fun requiredParcel(
        req: AutoSetupRequest,
        presetsById: Map<String, TentPreset>,
        obstacleZones: List<BlockZone> = emptyList(),
        obstacleAssets: List<PlacedAsset> = emptyList(),
    ): Parcel? {
        if (req.tentPresetIds.isEmpty() && req.sailPresetIds.isEmpty() && req.freeAreas.isEmpty()) return null
        // The optimizer only polishes; whether things fit is decided by the draft.
        val base = req.copy(optimize = false, clusterPins = emptyList(), freeAreas = req.freeAreas.map { it.copy(position = null) })

        fun fits(p: Parcel): Boolean {
            var n = 0
            val r = generate(base.copy(parcel = p), presetsById, obstacleZones, obstacleAssets) { "$it${n++}" }
            return r.skipped.isEmpty() && r.walkwayMeters >= req.spacing.tentToTent
        }

        fun up(v: Float) = ceil(v / AREA_STEP) * AREA_STEP
        val w0 = max(req.parcel.widthMeters, AREA_STEP)
        val h0 = max(req.parcel.heightMeters, AREA_STEP)
        var hi = 1f
        while (!fits(Parcel(w0 * hi, h0 * hi))) {
            hi *= 2f
            if (hi > MAX_AREA_GROWTH || max(w0, h0) * hi > Parcel.MAX_METERS) return null
        }
        var lo = 0f
        while ((hi - lo) * max(w0, h0) > AREA_STEP) {
            val mid = (lo + hi) / 2f
            if (fits(Parcel(w0 * mid, h0 * mid))) hi = mid else lo = mid
        }
        // Rounding up can move rings around; only sizes that were checked are kept.
        var w = up(w0 * hi)
        var h = up(h0 * hi)
        var tries = 0
        while (!fits(Parcel(w, h))) {
            if (++tries > MAX_ROUNDING_TRIES) return Parcel(w0 * hi, h0 * hi)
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
        w = trim(w) { fits(Parcel(it, h)) }
        h = trim(h) { fits(Parcel(w, it)) }
        return Parcel(w, h)
    }

    /** Rings the request produces: one per sail (or one for joined sails); at least one. */
    fun ringCount(
        req: AutoSetupRequest,
        presetsById: Map<String, TentPreset>,
    ): Int {
        val sails = req.sailPresetIds.count { id -> presetsById[id]?.let(GeometryEngine::isSunSailPreset) == true }
        val sailRings = if (req.joinSails) minOf(sails, 1) else sails
        return max(1, sailRings)
    }
}
