package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.CampPlans
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.IssueKind
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlanChecker
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.covers
import de.voculupo.historicalcamplayout.resized
import kotlin.math.hypot

/** A smaller site gives up its free ground first: the tents move together instead of each on its own. */
internal object SiteShrink {
    /**
     * The site in a new size, with everything on it. Typed sizes don't say which side loses ground, so what is free above
     * or to the left goes before the tents have to move closer together; zones stay where they are between the tents.
     * With a locked tent on the plan nothing moves together, as that one is meant to stay.
     */
    fun resized(
        project: PlannerProject,
        widthMeters: Float,
        heightMeters: Float,
        presetsById: Map<String, TentPreset>,
    ): PlannerProject {
        val old = project.parcel
        val sized = project.copy(parcel = old.resized(widthMeters, heightMeters))
        if (project.assets.any { it.isLocked }) return onSite(sized, presetsById)
        val shift = shiftInto(sized, old.widthMeters - widthMeters, old.heightMeters - heightMeters, presetsById)
        return onSite(moved(sized, shift, withSite = true), presetsById)
    }

    /**
     * Tents back onto a site whose lines were just dragged. The ground stays, so only the tents outside move, unless that
     * pushes them into others: then the whole camp moves, if that is better and nothing in it is locked.
     */
    fun settled(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
    ): PlannerProject {
        val each = onSite(project, presetsById)
        if (each.assets == project.assets || project.assets.any { it.isLocked }) return each
        val shift = shiftInto(project, Float.MAX_VALUE, Float.MAX_VALUE, presetsById)
        if (shift == Vec2(0f, 0f)) return each
        val together = onSite(moved(project, shift, withSite = false), presetsById)

        fun errors(plan: PlannerProject) = PlanChecker.evaluate(plan, presetsById.values.toList()).issues.count { it.isError }
        return if (errors(together) < errors(each)) together else each
    }

    /** Every tent on the site. Those beyond a slanted line look for a free place nearby before they stand in another tent. */
    private fun onSite(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
    ): PlannerProject {
        val site = project.parcel
        val boxed = PlannerDomainOps.clampAssetsToParcel(project, presetsById, toOutline = false)
        if (site.isRectangle) return boxed
        val (inside, outside) =
            boxed.assets.partition { asset ->
                presetsById[asset.presetId]?.let { site.covers(GeometryEngine.assetWorldOutline(asset, it)) } ?: true
            }
        val placed = inside.toMutableList()
        outside.forEach { placed += freePlace(it, project.copy(assets = placed.toList()), presetsById) }
        val byId = placed.associateBy { it.id }
        return boxed.copy(assets = boxed.assets.map { byId.getValue(it.id) })
    }

    /** The place on the site nearest to [asset] that is no problem for the tents there; if all are, just the nearest. */
    private fun freePlace(
        asset: PlacedAsset,
        camp: PlannerProject,
        presetsById: Map<String, TentPreset>,
    ): PlacedAsset {
        val preset = presetsById.getValue(asset.presetId)
        val site = camp.parcel
        val nearest = asset.copy(position = PlannerDomainOps.constrainAssetCenterToParcel(asset.position, preset, site, asset.rotationDeg))

        fun isFree(at: PlacedAsset): Boolean {
            if (!site.covers(GeometryEngine.assetWorldOutline(at, preset))) return false
            val report =
                PlanChecker.evaluate(camp.copy(assets = near(at, camp, presetsById) + at), presetsById.values.toList(), drafting = true)
            return report.issues.none { at.id in it.assetIds && (it.isError || it.kind in IN_THE_WAY) }
        }
        if (isFree(nearest)) return nearest
        val steps = -SEARCH_STEPS..SEARCH_STEPS
        return steps
            .flatMap { x -> steps.map { y -> Vec2(x * SEARCH_STEP_METERS, y * SEARCH_STEP_METERS) } }
            .sortedBy { hypot(it.x, it.y) }
            .asSequence()
            .map { nearest.copy(position = Vec2(nearest.position.x + it.x, nearest.position.y + it.y)) }
            .firstOrNull(::isFree) ?: nearest
    }

    /** Only these can be in the way of [asset]; checking the whole camp for every place would take too long. */
    private fun near(
        asset: PlacedAsset,
        camp: PlannerProject,
        presetsById: Map<String, TentPreset>,
    ): List<PlacedAsset> {
        val reach = GeometryEngine.assetBodyAabb(asset, presetsById.getValue(asset.presetId)).inflate(NEAR_METERS)
        return camp.assets.filter { other ->
            presetsById[other.presetId]?.let { GeometryEngine.assetBodyAabb(other, it).overlaps(reach) } == true
        }
    }

    private val IN_THE_WAY = setOf(IssueKind.SAIL_OVERLAP, IssueKind.ENTRY_BLOCKED)
    private const val SEARCH_STEP_METERS = 1f
    private const val SEARCH_STEPS = 15

    /** Ropes of both tents and the room in front of a door fit in here. */
    private const val NEAR_METERS = 8f

    /** How far the camp has to move up and left to fit; ropes count as long as there is free ground for them. */
    private fun shiftInto(
        project: PlannerProject,
        lostWidth: Float,
        lostHeight: Float,
        presetsById: Map<String, TentPreset>,
    ): Vec2 {
        val bodies = project.assets.mapNotNull { asset -> presetsById[asset.presetId]?.let { GeometryEngine.assetBodyAabb(asset, it) } }
        val all = CampPlans.assetBounds(project, presetsById.values.toList())
        if (bodies.isEmpty() || all == null) return Vec2(0f, 0f)
        val site = project.parcel
        return Vec2(
            -shift(bodies.minOf { it.left }, bodies.maxOf { it.right }, all.left, all.right, site.widthMeters, lostWidth),
            -shift(bodies.minOf { it.top }, bodies.maxOf { it.bottom }, all.top, all.bottom, site.heightMeters, lostHeight),
        )
    }

    /** One direction of [shiftInto]. Ropes that stuck out before the site lost ground ([lost]) may go on doing so. */
    private fun shift(
        bodyLow: Float,
        bodyHigh: Float,
        low: Float,
        high: Float,
        size: Float,
        lost: Float,
    ): Float {
        if (lost <= 0f) return 0f
        val forBodies = minOf(bodyHigh - size, bodyLow).coerceAtLeast(0f)
        val withRopes = minOf(high - size, low, lost).coerceAtLeast(0f)
        return maxOf(forBodies, withRopes)
    }

    /** [withSite]: no-go zones move too, as the ground they mark does. */
    private fun moved(
        project: PlannerProject,
        by: Vec2,
        withSite: Boolean,
    ): PlannerProject {
        if (by == Vec2(0f, 0f)) return project

        fun Vec2.moved() = Vec2(x + by.x, y + by.y)
        return project.copy(
            assets = project.assets.map { it.copy(position = it.position.moved()) },
            blockZones =
                project.blockZones.map { zone ->
                    if (zone.isNoGo && !withSite) zone else zone.copy(points = zone.points.map { it.moved() })
                },
        )
    }
}
