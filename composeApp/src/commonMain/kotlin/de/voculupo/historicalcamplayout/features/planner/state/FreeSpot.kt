package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlanChecker
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import kotlin.math.max

/** Where a tent can go that nobody has shown a place for: near the others, with room around it. */
internal object FreeSpot {
    /** Spots tried along each side of the site, at most. */
    private const val STEPS = 25

    /** The checker looks at everything and is slow on a phone, so only the nearest spots get that far. */
    private const val CHECKED = 24
    private const val ROOM_METERS = 1.5f

    fun find(
        camp: PlannerProject,
        asset: PlacedAsset,
        presets: List<TentPreset>,
    ): Vec2 {
        val byId = presets.associateBy { it.id }
        val preset = byId[asset.presetId] ?: return asset.position
        val site = camp.parcel
        val center = Vec2(site.widthMeters / 2, site.heightMeters / 2)
        val others = camp.assets.mapNotNull { other -> byId[other.presetId]?.let { GeometryEngine.assetBodyAabb(other, it) } }
        val near =
            if (others.isEmpty()) {
                center
            } else {
                Vec2(others.map { it.center.x }.average().toFloat(), others.map { it.center.y }.average().toFloat())
            }
        val step = max(1f, max(site.widthMeters, site.heightMeters) / STEPS)
        val spots =
            (0..(site.widthMeters / step).toInt())
                .flatMap { x -> (0..(site.heightMeters / step).toInt()).map { y -> Vec2(x * step, y * step) } }
                .map { PlannerDomainOps.constrainAssetCenterToParcel(it, preset, site) }
                .distinct()
                .sortedBy { GeometryEngine.distance(it, near) }

        fun free(room: Float) =
            spots.filter { spot ->
                val body = GeometryEngine.assetBodyAabb(asset.copy(position = spot), preset).inflate(room)
                others.none { it.overlaps(body) }
            }
        val open = free(ROOM_METERS).ifEmpty { free(0f) }
        return open.take(CHECKED).firstOrNull { spot ->
            val placed = asset.copy(position = spot)
            PlanChecker.evaluate(camp.copy(assets = camp.assets + placed), presets, drafting = true).issues.none { asset.id in it.assetIds }
        } ?: open.firstOrNull() ?: PlannerDomainOps.constrainAssetCenterToParcel(center, preset, site)
    }
}
