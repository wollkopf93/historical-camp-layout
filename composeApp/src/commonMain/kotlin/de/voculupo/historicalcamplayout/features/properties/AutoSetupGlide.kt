package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayoutResult

internal const val GLIDE_MS = 450

/** What stands on the site in one draft. */
internal class Scenery(
    val assets: List<PlacedAsset>,
    val zones: List<BlockZone>,
    /** Ropes that joined sails do without, by asset id. */
    val hiddenRopes: Map<String, Set<Int>>,
) {
    fun moved(
        assetIds: Collection<String>,
        zoneIds: Collection<String>,
        by: Vec2,
    ) = Scenery(
        assets.map { if (it.id in assetIds) it.copy(position = it.position + by) else it },
        zones.map { zone -> if (zone.id in zoneIds) zone.copy(points = zone.points.map { it + by }) else zone },
        hiddenRopes,
    )
}

/** Lets tents, sails and areas glide from one draft to the next instead of jumping. */
@Stable
internal class SceneryGlide(
    first: Scenery,
) {
    private var from by mutableStateOf(first)
    private var to by mutableStateOf(first)
    private val progress = Animatable(1f)

    /** 0 to 1; what is new in a draft fades in with it. */
    val part get() = progress.value

    /** Where everything is at this moment. */
    val now
        get() =
            if (part >= 1f) {
                to
            } else {
                Scenery(assetsBetween(from.assets, to.assets, part), zonesBetween(from.zones, to.zones, part), to.hiddenRopes)
            }

    fun isNew(asset: PlacedAsset) = part < 1f && from.assets.none { it.id == asset.id }

    suspend fun glideTo(next: Scenery) {
        val start = now
        // Every draft gives its tents new ids: each one goes to the nearest place for its type.
        val waiting = start.assets.toMutableList()
        val matched = mutableListOf<PlacedAsset>()
        next.assets.forEach { target ->
            val nearest = waiting.filter { it.presetId == target.presetId }.minByOrNull { squaredDistance(it.position, target.position) }
            if (nearest != null) {
                waiting -= nearest
                matched += nearest.copy(id = target.id)
            }
        }
        val zones = next.zones.mapIndexedNotNull { i, zone -> start.zones.getOrNull(i)?.copy(id = zone.id) }
        progress.snapTo(0f)
        from = Scenery(matched, zones, next.hiddenRopes)
        to = next
        progress.animateTo(1f, tween(GLIDE_MS, easing = FastOutSlowInEasing))
    }

    /** What was dragged stays where it was dropped until the next draft is there. */
    fun drop(scenery: Scenery) {
        from = scenery
        to = scenery
    }
}

@Composable
internal fun rememberSceneryGlide(
    result: AutoLayoutResult,
    presetsById: Map<String, TentPreset>,
): SceneryGlide {
    val scenery = remember(result, presetsById) { result.scenery(presetsById) }
    val glide = remember { SceneryGlide(scenery) }
    LaunchedEffect(scenery) { glide.glideTo(scenery) }
    return glide
}

internal fun AutoLayoutResult.scenery(presetsById: Map<String, TentPreset>): Scenery {
    val all = kept + assets
    return Scenery(all, zones, SailJoins.hiddenRopeIndices(PlannerProject(assets = all), presetsById.values.toList()))
}

/** [to] on its way from the places in [from], matched by id. */
internal fun assetsBetween(
    from: List<PlacedAsset>,
    to: List<PlacedAsset>,
    part: Float,
): List<PlacedAsset> {
    val starts = from.associateBy { it.id }
    return to.map { asset ->
        val start = starts[asset.id] ?: return@map asset
        asset.copy(
            position = lerp(start.position, asset.position, part),
            rotationDeg = start.rotationDeg + shortestTurn(start.rotationDeg, asset.rotationDeg) * part,
        )
    }
}

private fun zonesBetween(
    from: List<BlockZone>,
    to: List<BlockZone>,
    part: Float,
): List<BlockZone> {
    val starts = from.associateBy { it.id }
    return to.map { zone ->
        val start = starts[zone.id]?.takeIf { it.points.size == zone.points.size } ?: return@map zone
        zone.copy(points = zone.points.mapIndexed { i, p -> lerp(start.points[i], p, part) })
    }
}

/** From -180 to 180 degrees, so nothing spins the long way round. */
internal fun shortestTurn(
    from: Float,
    to: Float,
): Float = ((to - from) % 360f + 540f) % 360f - 180f

internal fun lerp(
    a: Vec2,
    b: Vec2,
    part: Float,
) = Vec2(a.x + (b.x - a.x) * part, a.y + (b.y - a.y) * part)

private operator fun Vec2.plus(other: Vec2) = Vec2(x + other.x, y + other.y)

private fun squaredDistance(
    a: Vec2,
    b: Vec2,
) = (a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y)
