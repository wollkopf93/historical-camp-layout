package de.voculupo.historicalcamplayout

import kotlin.math.ceil

/** How many tents or sails of one type are on the plan. */
data class TypeCount(
    val presetId: String,
    /** Name to show when this device doesn't know the type. */
    val label: String,
    val count: Int,
)

/** Ropes of about the same length. */
data class RopeCount(
    val meters: Float,
    val count: Int,
)

/** What the plan says has to be packed. */
data class MaterialCount(
    val tents: List<TypeCount>,
    val sails: List<TypeCount>,
    /** Longest first. */
    val ropes: List<RopeCount>,
) {
    val ropeCount: Int get() = ropes.sumOf { it.count }

    /** Every rope has a peg of its own. */
    val pegCount: Int get() = ropeCount
}

/** The material list of a camp: what is counted from its plan, and the user's own entries. */
object CampMaterials {
    private const val ROPE_STEP_METERS = 0.5f
    const val MAX_NAME = 80
    const val MAX_COUNT = 9999

    fun count(
        project: PlannerProject,
        presets: List<TentPreset>,
    ): MaterialCount {
        val presetsById = presets.associateBy { it.id }
        val (sails, tents) = project.assets.partition { presetsById[it.presetId]?.let(GeometryEngine::isSunSailPreset) == true }
        // Joined sails share the poles of their seam and need no ropes there. Ropes switched off on the plan are pegged out all the same.
        val hidden = SailJoins.hiddenRopeIndices(project, presets)
        val ropes = project.assets.flatMap { asset -> asset.ropes.filterIndexed { i, _ -> i !in hidden[asset.id].orEmpty() } }
        return MaterialCount(
            tents = byType(tents),
            sails = byType(sails),
            ropes =
                ropes
                    .groupingBy { roundedUp(it.lengthMeters) }
                    .eachCount()
                    .map { (meters, count) -> RopeCount(meters, count) }
                    .sortedByDescending { it.meters },
        )
    }

    /** [own] and those of [others] whose name is not among them. */
    fun merged(
        own: List<MaterialItem>,
        others: List<MaterialItem>,
    ): List<MaterialItem> {
        val names = own.map { key(it) }.toSet()
        return own + others.filter { key(it) !in names }
    }

    /** Without empty entries, and within what the list accepts. */
    fun cleaned(items: List<MaterialItem>): List<MaterialItem> =
        items
            .map { MaterialItem(it.name.trim().take(MAX_NAME), it.count?.coerceIn(0, MAX_COUNT)) }
            .filterNot { it.isBlank }

    private fun key(item: MaterialItem) = item.name.trim().lowercase()

    private fun byType(assets: List<PlacedAsset>) =
        assets
            .groupBy { it.presetId }
            .map { (id, same) -> TypeCount(id, same.first().label, same.size) }
            .sortedByDescending { it.count }

    // The small tolerance keeps float noise from adding half a metre.
    private fun roundedUp(meters: Float) = ceil((meters - 0.01f) / ROPE_STEP_METERS) * ROPE_STEP_METERS
}
