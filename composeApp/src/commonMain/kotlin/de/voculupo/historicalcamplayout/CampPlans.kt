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
    /** Null for an empty plan. */
    val area: Parcel?,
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
        val tents = tentCount(project, presets.associateBy { it.id })
        val area = usedArea(project, presets)
        return CampNeeds(
            tents = tents,
            sails = project.assets.size - tents,
            area = area?.let { Parcel(roundedUp(it.width), roundedUp(it.height)) },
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

    /** The plan cut to the space it needs, for the sketch an organizer gets: no spare ground, no zones of the old site. */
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
            assets = project.assets.map { it.copy(position = it.position.moved()) },
            blockZones = campZones(project).map { zone -> zone.copy(points = zone.points.map { it.moved() }) },
        )
    }

    /** Site, tents, zones and gaps of [source]; name, place, dates and notes stay. */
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
        )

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

    /** Fire pits, arenas and lanes of the auto setup belong to the camp; zones drawn by hand to the site it stood on. */
    private fun campZones(project: PlannerProject) = project.blockZones.filter { it.isAuto }

    private fun usedArea(
        project: PlannerProject,
        presets: List<TentPreset>,
    ): Rect? {
        val assets = assetBounds(project, presets) ?: return null
        return campZones(project).filter { it.points.isNotEmpty() }.map { Polygons.boundsOf(it.points) }.fold(assets, ::union)
    }

    private fun union(
        a: Rect,
        b: Rect,
    ) = Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom))

    // The small tolerance keeps float noise from adding half a metre.
    private fun roundedUp(meters: Float) = ceil((meters - 0.01f) / AREA_STEP_METERS) * AREA_STEP_METERS
}
