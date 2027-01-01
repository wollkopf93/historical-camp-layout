package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.CampPlans
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlanChecker
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.resized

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
        if (project.assets.any { it.isLocked }) return PlannerDomainOps.clampAssetsToParcel(sized, presetsById)
        val shift = shiftInto(sized, old.widthMeters - widthMeters, old.heightMeters - heightMeters, presetsById)
        return PlannerDomainOps.clampAssetsToParcel(moved(sized, shift, withSite = true), presetsById)
    }

    /**
     * Tents back onto a site whose lines were just dragged. The ground stays, so only the tents outside move, unless that
     * pushes them into others: then the whole camp moves, if that is better and nothing in it is locked.
     */
    fun settled(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
    ): PlannerProject {
        val each = PlannerDomainOps.clampAssetsToParcel(project, presetsById)
        if (each.assets == project.assets || project.assets.any { it.isLocked }) return each
        val shift = shiftInto(project, Float.MAX_VALUE, Float.MAX_VALUE, presetsById)
        if (shift == Vec2(0f, 0f)) return each
        val together = PlannerDomainOps.clampAssetsToParcel(moved(project, shift, withSite = false), presetsById)

        fun errors(plan: PlannerProject) = PlanChecker.evaluate(plan, presetsById.values.toList()).issues.count { it.isError }
        return if (errors(together) < errors(each)) together else each
    }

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
