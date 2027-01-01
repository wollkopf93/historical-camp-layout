package de.voculupo.historicalcamplayout

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** What an organizer asks for: how many tents and sails, and the space they take up to the outermost pegs. */
data class CampNeeds(
    val tents: Int,
    val sails: Int,
    /** Null when there is nothing to measure. */
    val area: Parcel?,
    /** Tents of a type this device doesn't know; they are missing from [area]. */
    val unmeasured: Int = 0,
    val fires: Int = 0,
)

/** Other plans to start from: those with a fitting number of tents, then the rest, closest first. */
data class PlanChoices(
    val matching: List<PlannerProject>,
    val others: List<PlannerProject>,
)

/** Reusing the plan of one camp for another, and the figures of a plan. */
object CampPlans {
    /** Finer than half a metre nobody marks out a site. */
    private const val AREA_STEP_METERS = 0.5f

    fun tentCount(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
    ): Int = project.assets.count { !isSail(it, presetsById) }

    fun needs(
        project: PlannerProject,
        presets: List<TentPreset>,
    ): CampNeeds {
        val presetsById = presets.associateBy { it.id }
        val tents = tentCount(project, presetsById)
        val area = usedArea(project, presets)
        return CampNeeds(
            tents = tents,
            sails = project.assets.size - tents,
            area = area?.let { Parcel(roundedUp(it.width), roundedUp(it.height)) },
            unmeasured = project.assets.count { it.presetId !in presetsById },
            fires = project.blockZones.count { it.kind == FreeAreaKind.FIRE },
        )
    }

    /** Bounds of every tent, sail and visible rope in metres; null when there are none. */
    fun assetBounds(
        project: PlannerProject,
        presets: List<TentPreset>,
    ): Rect? {
        val presetsById = presets.associateBy { it.id }
        val hidden = SailJoins.hiddenRopeIndices(project, presets)
        return project.assets
            .flatMap { asset ->
                val preset = presetsById[asset.presetId] ?: return@flatMap emptyList()
                val ropes = GeometryEngine.visibleRopeSegments(asset, hidden[asset.id].orEmpty()).map { (_, rope) -> rope }
                listOf(GeometryEngine.assetBodyAabb(asset, preset)) +
                    ropes.map {
                        Rect(min(it.start.x, it.end.x), min(it.start.y, it.end.y), max(it.start.x, it.end.x), max(it.start.y, it.end.y))
                    }
            }.reduceOrNull(::union)
    }

    /**
     * The plan cut to the space it needs, for the sketch an organizer gets: no spare ground, no zones of the old site,
     * and every rope, also those switched off on the plan.
     */
    fun sketch(
        project: PlannerProject,
        presets: List<TentPreset>,
    ): PlannerProject {
        val bounds = usedArea(project, presets) ?: return project
        val site = Parcel(roundedUp(bounds.width), roundedUp(bounds.height))
        val dx = (site.widthMeters - bounds.width) / 2 - bounds.left
        val dy = (site.heightMeters - bounds.height) / 2 - bounds.top

        fun Vec2.moved() = Vec2(x + dx, y + dy)
        return project.copy(
            parcel = site,
            assets = project.assets.map { it.copy(position = it.position.moved(), showRopes = true) },
            blockZones =
                campZones(project).mapNotNull { clipped(it, bounds) }.map { zone -> zone.copy(points = zone.points.map { it.moved() }) },
        )
    }

    /** Site, tents, zones and gaps of [source]; name, place, dates, notes and people stay, and so does their number if it is known. */
    fun withPlanOf(
        camp: PlannerProject,
        source: PlannerProject,
    ): PlannerProject =
        camp.copy(
            parcel = source.parcel,
            assets = source.assets,
            blockZones = source.blockZones,
            autoSetup = source.autoSetup,
            spacing = source.spacing,
            people = camp.people ?: source.people,
            campers = if (camp.template) source.campers else intoTentsOf(camp.campers, source),
        )

    /** Whoever had a tent in the plan of [source] gets it again. */
    private fun intoTentsOf(
        campers: List<Camper>,
        source: PlannerProject,
    ): List<Camper> {
        val tents = source.assets.map { it.id }.toSet()
        val before = source.campers.associateBy { it.id }
        return campers.map { camper ->
            val old = before[camper.id]
            if (camper.tentId in tents || old == null) camper else camper.copy(tentId = old.tentId, tentSince = old.tentSince)
        }
    }

    /** Every saved camp with something on its plan, except the open one. Templates first, then the latest camps. */
    fun sources(
        camps: List<PlannerProject>,
        openId: String,
    ): List<PlannerProject> =
        camps
            .filter { it.id != openId && it.assets.isNotEmpty() }
            .sortedWith(compareByDescending<PlannerProject> { it.template }.thenByDescending { it.startDate }.thenBy { it.name })

    fun choices(
        sources: List<PlannerProject>,
        presetsById: Map<String, TentPreset>,
        tents: IntRange,
    ): PlanChoices {
        val (matching, others) = sources.partition { tentCount(it, presetsById) in tents }
        return PlanChoices(
            matching,
            others.sortedBy { camp -> tentCount(camp, presetsById).let { min(abs(it - tents.first), abs(it - tents.last)) } },
        )
    }

    private fun isSail(
        asset: PlacedAsset,
        presetsById: Map<String, TentPreset>,
    ) = presetsById[asset.presetId]?.let(GeometryEngine::isSunSailPreset) == true

    /** Fire pits, arenas, lanes and other free areas belong to the camp; no-go zones to the site it stood on. */
    private fun campZones(project: PlannerProject) = project.blockZones.filterNot { it.isNoGo }

    private fun usedArea(
        project: PlannerProject,
        presets: List<TentPreset>,
    ): Rect? {
        // Ropes switched off on the plan are pegged out all the same.
        val roped = project.copy(assets = project.assets.map { it.copy(showRopes = true) })
        val assets = assetBounds(roped, presets) ?: return null
        // A lane runs across the whole old site, so it says nothing about the space the camp needs.
        return campZones(project)
            .filter { it.kind != FreeAreaKind.LANE && it.points.isNotEmpty() }
            .map { Polygons.boundsOf(it.points) }
            .fold(assets, ::union)
    }

    /** A lane cut to [bounds], null when it runs beside them; other zones lie inside anyway. Lanes are square to the site. */
    private fun clipped(
        zone: BlockZone,
        bounds: Rect,
    ): BlockZone? {
        if (zone.kind != FreeAreaKind.LANE || zone.points.isEmpty()) return zone
        if (!Polygons.boxesOverlap(Polygons.boundsOf(zone.points), bounds)) return null
        val points = zone.points.map { Vec2(it.x.coerceIn(bounds.left, bounds.right), it.y.coerceIn(bounds.top, bounds.bottom)) }
        return zone.copy(points = points)
    }

    private fun union(
        a: Rect,
        b: Rect,
    ) = Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom))

    // The small tolerance keeps float noise from adding half a metre.
    private fun roundedUp(meters: Float) = ceil((meters - 0.01f) / AREA_STEP_METERS) * AREA_STEP_METERS
}
