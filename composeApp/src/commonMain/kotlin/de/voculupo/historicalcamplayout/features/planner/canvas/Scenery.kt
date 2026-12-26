package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.runtime.staticCompositionLocalOf
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Stands in for the camp's id where every run has to show the same surroundings (screenshot tests). */
internal val LocalScenerySeed = staticCompositionLocalOf<String?> { null }

internal enum class SceneryKind { Pond, Castle, Ruin, Tourney, Field, Hay, Barrel, Cart, Fire, Person, Tent, Stall, Bush, Tree, Conifer }

/** The one big thing beside a camp. */
private val LANDMARKS =
    listOf(SceneryKind.Castle, SceneryKind.Castle, SceneryKind.Ruin, SceneryKind.Pond, SceneryKind.Tourney, SceneryKind.Field)

/** Sure about a castle or a ruin; anything else only makes something likelier, for there are castles in parks and towns too. */
private val LANDMARKS_BY_NAME =
    listOf(
        Regex("ruine?\\b|ruinen|ruins|ruined") to listOf(SceneryKind.Ruin),
        // Towns called something-burg or something-castle count too: whoever camps at the Ronneburg expects to see it.
        Regex("\\bburg(?!er)|\\Bburg|schlo(ss|ß)(?!er)|festung|\\bveste\\b|castle|fortress|\\bfort\\b|citadel") to
            listOf(SceneryKind.Castle),
        Regex("turnier|tjost|tournament|tourney|joust") to LANDMARKS + List(LANDMARKS.size) { SceneryKind.Tourney },
        Regex("see\\b|teich|weiher|\\blake|\\bpond") to LANDMARKS + List(LANDMARKS.size) { SceneryKind.Pond },
        Regex("stadt|dorf|park|wald|wiese|feld|town|\\bcity|village|forest|\\bwoods?\\b|meadow|field") to
            LANDMARKS + listOf(SceneryKind.Pond, SceneryKind.Tourney, SceneryKind.Field),
    )

/** What may stand beside a camp of this [name] at this [place]: a castle at a "Burgfest", less often one in a "Stadtpark". */
internal fun landmarksFor(
    name: String,
    place: String = "",
): List<SceneryKind> {
    val words = "$name $place".lowercase()
    return LANDMARKS_BY_NAME.firstOrNull { (hint, _) -> hint.containsMatchIn(words) }?.second ?: LANDMARKS
}

/** Something beside the site, in metres. It is only looked at: never part of the plan, never tapped. */
internal data class SceneryItem(
    val kind: SceneryKind,
    val at: Vec2,
    val radius: Float,
    val rotationDeg: Float,
    /** Picks colours and details. */
    val variant: Int,
)

internal data class Scenery(
    val roads: List<List<Vec2>>,
    /** In drawing order, low things first. */
    val items: List<SceneryItem>,
    val outworks: Outworks? = null,
)

/** Walls that lead away from a castle until they are out of sight. */
internal data class Outworks(
    val of: SceneryItem,
    val walls: List<Pair<Vec2, Vec2>>,
    val towers: List<Vec2>,
) {
    fun distanceTo(p: Vec2): Float =
        minOf(
            walls.minOfOrNull { (a, b) -> distanceToLine(p, a, b) } ?: Float.MAX_VALUE,
            towers.minOfOrNull { GeometryEngine.distance(it, p) - 4f } ?: Float.MAX_VALUE,
        )
}

private fun distanceToLine(
    p: Vec2,
    a: Vec2,
    b: Vec2,
): Float {
    val length = GeometryEngine.distance(a, b).coerceAtLeast(0.01f)
    val share = (((p.x - a.x) * (b.x - a.x) + (p.y - a.y) * (b.y - a.y)) / (length * length)).coerceIn(0f, 1f)
    return GeometryEngine.distance(p, between(a, b, share))
}

private fun between(
    a: Vec2,
    b: Vec2,
    share: Float,
) = Vec2(a.x + (b.x - a.x) * share, a.y + (b.y - a.y) * share)

internal const val ROAD_DISTANCE = 4.6f
internal const val ROAD_WIDTH = 3f

/** How far the surroundings reach beyond the site, at least. */
private const val REACH = 130f

/**
 * How far the surroundings of [parcel] reach beyond it; nobody gets to see what is farther out. Three times the longer
 * side in both directions, so that a screen of any shape can show the whole site without leaving them.
 */
internal fun sceneryReach(parcel: Parcel): Float {
    val longer = maxOf(parcel.widthMeters, parcel.heightMeters)
    return maxOf(REACH, (3f * longer - minOf(parcel.widthMeters, parcel.heightMeters)) / 2f)
}

/** Roads go on for this much more, until they are out of sight. */
private const val ROAD_BEYOND_REACH = 80f
private const val ROAD_STEP = 2f

/** Enough walls to lead out of sight, for surroundings that reach as far as [REACH]. */
private const val OUTWORKS_STEPS = 6
private const val OUTWORKS_CLEARANCE = 2f

/** Woods have at most one tree in a square of this size. */
private const val WOODS_CELL = 7.5f

/** One castle in so many belongs to a town. */
private const val TOWN_CASTLES = 4

/** Walls end this far from the middle of a tower: one of the castle, or one of their own. */
private const val CASTLE_TOWER = 4.6f
private const val OUTWORKS_TOWER = 2.8f

/** Room for the stalls between the road and the landmark. */
private const val STALLS_DEPTH = 5f

/** Nothing stands closer to the site than this. */
internal const val SCENERY_CLEARANCE = 1.5f

/**
 * The market around a site: roads, stalls, people, woods and one landmark, put together at random. The same [seed]
 * (the camp's id) and site always give the same surroundings, so a camp looks familiar when it is opened again.
 * The landmark is one of [landmarks]. Where the visitors come from are the road, the stalls and most people.
 */
internal fun sceneryFor(
    seed: String,
    parcel: Parcel,
    landmarks: List<SceneryKind> = LANDMARKS,
    visitorSide: VisitorSide = VisitorSide.BOTTOM,
): Scenery = SceneryBuilder(Random(seed.hashCode()), parcel, landmarks, visitorSide.ordinal).build()

private class SceneryBuilder(
    private val random: Random,
    private val parcel: Parcel,
    private val landmarks: List<SceneryKind>,
    /** The index of a [Side]. */
    private val visitorSide: Int,
) {
    private val reach = sceneryReach(parcel)
    private val roads = mutableListOf<List<Vec2>>()
    private val items = mutableListOf<SceneryItem>()
    private var outworks: Outworks? = null

    /** 0 top, 1 right, 2 bottom, 3 left. */
    private inner class Side(
        val index: Int,
    ) {
        val length = if (index % 2 == 0) parcel.widthMeters else parcel.heightMeters

        /** Turns something that looks up, so that it looks at the site. */
        val facingDeg = (index * 90f + 180f) % 360f

        /** The point [along] the side and [out] metres away from it. */
        fun at(
            along: Float,
            out: Float,
        ) = when (index) {
            0 -> Vec2(along, -out)
            1 -> Vec2(parcel.widthMeters + out, along)
            2 -> Vec2(along, parcel.heightMeters + out)
            else -> Vec2(-out, along)
        }
    }

    private fun between(
        from: Float,
        to: Float,
    ) = from + random.nextFloat() * (to - from)

    private fun distanceToSite(p: Vec2): Float {
        val dx = maxOf(-p.x, p.x - parcel.widthMeters, 0f)
        val dy = maxOf(-p.y, p.y - parcel.heightMeters, 0f)
        return GeometryEngine.distance(Vec2(0f, 0f), Vec2(dx, dy))
    }

    private fun isFree(
        at: Vec2,
        radius: Float,
        onRoad: Boolean,
    ) = distanceToSite(at) >= radius + SCENERY_CLEARANCE &&
        outworks.let { it == null || it.distanceTo(at) > radius + OUTWORKS_CLEARANCE } &&
        items.none { GeometryEngine.distance(it.at, at) < it.radius + radius } &&
        (onRoad || isOffRoad(at, radius))

    private fun isOffRoad(
        at: Vec2,
        radius: Float,
    ) = roads.none { road -> road.any { GeometryEngine.distance(it, at) < radius + ROAD_WIDTH / 2f + 0.3f } }

    private fun place(
        kind: SceneryKind,
        at: Vec2,
        radius: Float,
        rotationDeg: Float = random.nextFloat() * 360f,
        onRoad: Boolean = false,
    ): Boolean {
        if (!isFree(at, radius, onRoad)) return false
        items += SceneryItem(kind, at, radius, rotationDeg, random.nextInt(1000))
        return true
    }

    fun build(): Scenery {
        // The only road: behind the camps is just grass. The landmark is across it, as a way leads there.
        val front = Side(visitorSide)
        roads += roadAlong(front)
        placeLandmark(front)
        val bustle = between(0.45f, 0.95f)
        placeStalls(front, bustle)
        repeat(3 + random.nextInt(4)) { placeNeighbours(Side(random.nextInt(4))) }
        repeat((20 + 40 * bustle).toInt()) { placePeople() }
        placeWoods()
        return Scenery(roads, items.sortedBy { it.kind.ordinal }, outworks)
    }

    /** Straight past the site, winding further out. */
    private fun roadAlong(side: Side): List<Vec2> {
        val phase = between(0f, 6f)
        val swing = between(2f, 9f)
        val roadReach = reach + ROAD_BEYOND_REACH
        val steps = ((side.length + 2 * roadReach) / ROAD_STEP).toInt()
        return (0..steps).map { i ->
            val along = -roadReach + i * ROAD_STEP
            val beyond = maxOf(-along - ROAD_DISTANCE, along - side.length - ROAD_DISTANCE, 0f)
            // Only ever away from the site, so it never turns up behind the camp.
            val bend = (1f + sin(along / 13f + phase)) * swing * (beyond / 30f).coerceAtMost(1f)
            side.at(along, ROAD_DISTANCE + 0.35f * sin(along / 5f + phase) + bend)
        }
    }

    /** Castles are the size of real ones, like the Ronneburg: far bigger than most camps. */
    private fun radiusOf(landmark: SceneryKind) =
        when (landmark) {
            SceneryKind.Castle, SceneryKind.Ruin -> between(44f, 50f)
            SceneryKind.Field -> between(16f, 24f)
            SceneryKind.Tourney -> between(15f, 19f)
            else -> between(9f, 14f)
        }

    /** The first thing to be placed, so only the roads can be in its way: they lead around it. */
    private fun placeLandmark(side: Side) {
        val kind = landmarks[random.nextInt(landmarks.size)]
        val radius = radiusOf(kind)
        val at = side.at(side.length * between(0.2f, 0.8f), ROAD_DISTANCE + ROAD_WIDTH / 2f + STALLS_DEPTH + radius + between(0f, 3f))
        place(kind, at, radius, side.facingDeg, onRoad = true)
        roads.replaceAll { road -> road.map { aroundLandmark(it, at, radius + ROAD_WIDTH / 2f + 1f) } }
        when (kind) {
            SceneryKind.Castle, SceneryKind.Ruin -> {
                roads += pathTo(at, side, radius * 0.7f)
                // Only where a castle guards a town do its walls join those of the town, somewhere out of sight.
                val castle = items.last()
                if (kind == SceneryKind.Castle && castle.variant / 3 % TOWN_CASTLES == 0) outworks = outworksOf(castle)
            }

            SceneryKind.Tourney -> {
                roads += pathTo(at, side, radius * 0.45f)
            }

            else -> {
                Unit
            }
        }
    }

    /** From both flanks of the castle out into the country, slowly away from the site. */
    private fun outworksOf(castle: SceneryItem): Outworks {
        val shape = Random(castle.variant)
        val towers = mutableListOf<Vec2>()
        val walls = mutableListOf<Pair<Vec2, Vec2>>()
        val away = (castle.rotationDeg + 90f) * PI.toFloat() / 180f
        flanksOf(castle).forEach { flank ->
            val dx = flank.x - castle.at.x
            val dy = flank.y - castle.at.y
            // Along the front of the castle, to the side on which this flank is.
            val sideways = if (dx * -sin(away) + dy * cos(away) > 0f) 1f else -1f
            var from = flank
            var tower = CASTLE_TOWER
            repeat(ceil(OUTWORKS_STEPS * reach / REACH).toInt()) {
                val turn = 0.05f + shape.nextFloat() * 0.4f
                val along = Vec2(-sin(away) * sideways + cos(away) * turn, cos(away) * sideways + sin(away) * turn)
                val length = 26f + shape.nextFloat() * 10f
                val to = Vec2(from.x + along.x * length, from.y + along.y * length)
                walls += between(from, to, tower / length) to between(from, to, 1f - OUTWORKS_TOWER / length)
                towers += to
                from = to
                tower = OUTWORKS_TOWER
            }
        }
        return Outworks(castle, walls, towers)
    }

    private fun aroundLandmark(
        p: Vec2,
        landmark: Vec2,
        clearance: Float,
    ): Vec2 {
        val distance = GeometryEngine.distance(p, landmark)
        if (distance >= clearance || distance < 0.01f) return p
        val push = clearance / distance
        return Vec2(landmark.x + (p.x - landmark.x) * push, landmark.y + (p.y - landmark.y) * push)
    }

    /** From the road to the gate of the landmark at [at], which is [reach] in front of its middle. */
    private fun pathTo(
        at: Vec2,
        side: Side,
        reach: Float,
    ): List<Vec2> {
        val along = if (side.index % 2 == 0) at.x else at.y
        val out = distanceToSite(at)
        val end = out - reach
        val steps = ((end - ROAD_DISTANCE) / ROAD_STEP).toInt() + 1
        return (0..steps).map { side.at(along, ROAD_DISTANCE + (end - ROAD_DISTANCE) * it / steps) }
    }

    private fun placeStalls(
        side: Side,
        bustle: Float,
    ) {
        var along = between(-6f, 0f)
        while (along < side.length + 6f) {
            val at = side.at(along, ROAD_DISTANCE + ROAD_WIDTH / 2f + 2.5f)
            if (random.nextFloat() < bustle && place(SceneryKind.Stall, at, 2f, side.facingDeg + between(-5f, 5f))) {
                placeGoods(side, along)
            }
            along += between(4.6f, 6.5f)
        }
    }

    private fun placeGoods(
        side: Side,
        along: Float,
    ) = repeat(random.nextInt(4)) {
        val at = side.at(along + between(-3f, 3f), ROAD_DISTANCE + ROAD_WIDTH / 2f + between(4f, 7f))
        when (random.nextInt(5)) {
            0 -> place(SceneryKind.Cart, at, 1.4f)
            1, 2 -> place(SceneryKind.Hay, at, 0.7f)
            else -> place(SceneryKind.Barrel, at, 0.4f)
        }
    }

    /** Another group's camp behind the stalls: tents around a fire, their entries towards it. */
    private fun placeNeighbours(side: Side) {
        val fire = side.at(between(-20f, side.length + 20f), between(17f, 30f))
        if (!place(SceneryKind.Fire, fire, 0.8f)) return
        val tents = 4 + random.nextInt(4)
        val turn = random.nextFloat() * 360f
        repeat(tents) {
            val degrees = turn + it * 360f / tents + between(-10f, 10f)
            val angle = degrees * PI.toFloat() / 180f
            val away = between(5.5f, 7f)
            // Looking up is -90 degrees; the entry looks back at the fire.
            place(SceneryKind.Tent, Vec2(fire.x + cos(angle) * away, fire.y + sin(angle) * away), between(1.7f, 2.4f), degrees - 90f)
        }
        repeat(1 + random.nextInt(4)) {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            place(SceneryKind.Person, Vec2(fire.x + cos(angle) * 2f, fire.y + sin(angle) * 2f), 0.3f, angle * 180f / PI.toFloat() - 90f)
        }
    }

    /** One to three people walking together, mostly near the site. */
    private fun placePeople() {
        val road =
            (
                if (random.nextFloat() <
                    0.75f
                ) {
                    roads.first()
                } else {
                    roads[random.nextInt(roads.size)]
                }
            ).filter { distanceToSite(it) < 25f }
        if (road.isEmpty()) return
        val spot = road[random.nextInt(road.size)]
        repeat(1 + random.nextInt(3)) {
            place(SceneryKind.Person, Vec2(spot.x + between(-1.2f, 1.2f), spot.y + between(-1.2f, 1.2f)), 0.3f, onRoad = true)
        }
    }

    /** Loose groups of trees; every camp has its own mix, and more of them on one side than on the others. */
    private fun placeWoods() {
        val density = between(0.2f, 0.6f)
        val conifers = random.nextFloat()
        val towards = random.nextFloat() * 2f * PI.toFloat()
        val lean = Vec2(cos(towards), sin(towards))
        val centre = Vec2(parcel.widthMeters / 2f, parcel.heightMeters / 2f)
        // Whole cells, so that the far woods go on where the near ones end.
        val far = ceil((reach - REACH) / WOODS_CELL).toInt()
        val columns = ((parcel.widthMeters + 2 * REACH) / WOODS_CELL).toInt()
        val rows = ((parcel.heightMeters + 2 * REACH) / WOODS_CELL).toInt()
        // The near ones first: they stay the same however far the others reach.
        val near = (0..rows).flatMap { row -> (0..columns).map { it to row } }
        val others =
            (-far..rows + far).flatMap { row ->
                (-far..columns + far).filter { row !in 0..rows || it !in 0..columns }.map { it to row }
            }
        listOf(near, others).forEach { cells ->
            for ((column, row) in cells) {
                val at = Vec2(-REACH + (column + random.nextFloat()) * WOODS_CELL, -REACH + (row + random.nextFloat()) * WOODS_CELL)
                val away = GeometryEngine.distance(at, centre).coerceAtLeast(1f)
                val leaning = ((at.x - centre.x) * lean.x + (at.y - centre.y) * lean.y) / away
                if (random.nextFloat() > density * (1f + 0.8f * leaning)) continue
                val big = distanceToSite(at) > 9f && random.nextFloat() < 0.8f
                when {
                    cells === others -> placeFarTree(at, conifers)
                    !big -> place(SceneryKind.Bush, at, between(0.6f, 1.1f))
                    isConifer(at, conifers) -> place(SceneryKind.Conifer, at, between(1.5f, 2.4f))
                    else -> place(SceneryKind.Tree, at, between(1.9f, 3.4f))
                }
            }
        }
    }

    /** Conifers and other trees stand in groups; [share] is how many are conifers. */
    private fun isConifer(
        at: Vec2,
        share: Float,
    ) = abs(sin(at.x / 17f) * cos(at.y / 19f)) < share * 0.6f

    /** Only roads and walls get this far. Trees may touch: checking each against thousands of others takes too long. */
    private fun placeFarTree(
        at: Vec2,
        conifers: Float,
    ) {
        val conifer = isConifer(at, conifers)
        val radius = if (conifer) between(1.5f, 2.4f) else between(1.9f, 3.4f)
        if (!isOffRoad(at, radius) || outworks.let { it != null && it.distanceTo(at) <= radius + OUTWORKS_CLEARANCE }) return
        val kind = if (conifer) SceneryKind.Conifer else SceneryKind.Tree
        items += SceneryItem(kind, at, radius, random.nextFloat() * 360f, random.nextInt(1000))
    }
}
