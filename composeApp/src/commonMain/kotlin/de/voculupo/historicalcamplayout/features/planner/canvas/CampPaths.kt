package de.voculupo.historicalcamplayout.features.planner.canvas

import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** A worn spot of ground, in metres; many of them in a row are a path. */
internal data class Footfall(
    val at: Vec2,
    val radius: Float,
)

/** Large sites get a coarser net, so that finding the paths stays quick while a tent is dragged. */
private const val MAX_CELLS = 6000f
private const val MIN_CELL_METERS = 0.75f

/**
 * Where the grass in the camp is worn: from every entry to the fires and the largest sun sail, around tents and closed areas.
 * Visitors have a path in from the road as well.
 * Paths that lead the same way become one, which is wider the more tents use it.
 */
internal fun campPaths(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
): List<Footfall> {
    if (project.assets.isEmpty()) return emptyList()
    val entries =
        project.assets.mapNotNull { asset ->
            presetsById[asset.presetId]?.let { GeometryEngine.entryWorld(asset, it) }?.let { (door, out) ->
                Vec2(
                    door.x + out.x,
                    door.y + out.y,
                )
            }
        }
    val (gate, road) = gateOf(project, presetsById)
    val doors = entries + gate
    val net = PathNet(project, presetsById)
    val ways = goalsOf(project, presetsById).flatMap { goal -> net.waysTo(goal, doors).map { cells -> Triple(cells, cells.first(), goal) } }
    val users = ways.flatMap { it.first.distinct() }.groupingBy { it }.eachCount()
    val doorOf = doors.associateBy(net::cellAt)
    val worn =
        ways.flatMap { (cells, start, goal) ->
            val line = smooth(listOf(doorOf.getValue(start)) + cells.drop(1).dropLast(1).map(net::middleOf) + goal)
            footfalls(line) { share ->
                0.36f + 0.11f * sqrt(users.getValue(cells[(share * (cells.size - 1)).toInt()]).toFloat())
            }
        }
    return worn + footfalls(listOf(road, gate)) { 0.7f } + ways.map { it.third }.distinct().map { Footfall(it, 1.9f) }
}

/** As long as nobody has said otherwise, visitors come from below, as in a new auto setup. */
internal val PlannerProject.visitorSide get() = autoSetup?.visitorSide ?: VisitorSide.BOTTOM

/** Where visitors step onto the site, and where they leave the road for it: as near to the middle of their side as tents and closed areas allow. */
private fun gateOf(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
): Pair<Vec2, Vec2> {
    val side = project.visitorSide
    val (width, height) = project.parcel

    fun at(
        along: Float,
        depth: Float,
    ) = when (side) {
        VisitorSide.TOP -> Vec2(along, depth)
        VisitorSide.RIGHT -> Vec2(width - depth, along)
        VisitorSide.BOTTOM -> Vec2(along, height - depth)
        VisitorSide.LEFT -> Vec2(depth, along)
    }
    val closed = project.blockZones.filter(::isClosed).map { it.points }
    val length = if (side == VisitorSide.TOP || side == VisitorSide.BOTTOM) width else height
    val tents = project.assets.mapNotNull { a -> presetsById[a.presetId]?.takeUnless(GeometryEngine::isSunSailPreset)?.let { a to it } }
    val along =
        generateSequence(0.5f) { it + 0.5f }
            .takeWhile { it < length }
            .filter { along ->
                listOf(0f, 1f, 2f).map { at(along, it) }.none { p ->
                    tents.any { (a, preset) -> GeometryEngine.isPointInAsset(p, a, preset) } ||
                        closed.any { Polygons.pointInPolygon(p, it) }
                }
            }.minByOrNull { abs(it - length / 2f) } ?: (length / 2f)
    return at(along, 0.4f) to at(along, -ROAD_DISTANCE)
}

/** Nobody walks through it: a tree, a neighbour, the arena. Fires are where the paths lead, lanes are there to walk on. */
private fun isClosed(zone: BlockZone) = zone.kind != FreeAreaKind.FIRE && zone.kind != FreeAreaKind.LANE

/** Where people sit together: every fire and the largest sun sail; without any of them the middle of the site. */
private fun goalsOf(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
): List<Vec2> {
    val fires =
        project.blockZones.filter { it.kind == FreeAreaKind.FIRE && it.points.isNotEmpty() }.map { zone ->
            val corners = zone.points
            Vec2(corners.map { it.x }.average().toFloat(), corners.map { it.y }.average().toFloat())
        }
    val sail =
        project.assets
            .mapNotNull { asset -> presetsById[asset.presetId]?.takeIf(GeometryEngine::isSunSailPreset)?.let { asset to it } }
            .maxByOrNull { (_, preset) -> preset.widthMeters * preset.heightMeters }
            ?.first
            ?.position
    return (fires + listOfNotNull(sail)).ifEmpty { listOf(Vec2(project.parcel.widthMeters / 2f, project.parcel.heightMeters / 2f)) }
}

/** Rounds the corners of the net off. */
private fun smooth(line: List<Vec2>): List<Vec2> {
    var points = line
    repeat(4) {
        points =
            points.mapIndexed { i, p ->
                if (i == 0 || i == points.lastIndex) return@mapIndexed p
                val (a, b) = points[i - 1] to points[i + 1]
                Vec2((a.x + 2 * p.x + b.x) / 4f, (a.y + 2 * p.y + b.y) / 4f)
            }
    }
    return points
}

/** Spots along [line], a little to the left and right and of uneven size: nobody walks along a ruler. */
private fun footfalls(
    line: List<Vec2>,
    radiusAt: (share: Float) -> Float,
): List<Footfall> =
    line.zipWithNext().flatMapIndexed { i, (a, b) ->
        val steps = ceil(GeometryEngine.distance(a, b) / 0.3f).toInt().coerceAtLeast(1)
        (0 until steps).map { step ->
            val t = step.toFloat() / steps
            val x = a.x + (b.x - a.x) * t
            val y = a.y + (b.y - a.y) * t
            // Depends on the place alone, so the ground stays still while something else is moved.
            val uneven = 1f + 0.16f * sin(x * 4.1f + y * 2.3f) + 0.14f * sin(y * 5.3f - x * 3.1f)
            Footfall(Vec2(x + 0.09f * sin(y * 6.7f), y + 0.09f * sin(x * 5.9f)), radiusAt((i + t) / (line.size - 1)) * uneven)
        }
    }

/** A net of cells over the site; crossing a tent or a closed area is hard work, following a lane or a path that is already there is easy. */
private class PathNet(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
) {
    private val cell = maxOf(MIN_CELL_METERS, sqrt(project.parcel.widthMeters * project.parcel.heightMeters / MAX_CELLS))
    private val columns = ceil(project.parcel.widthMeters / cell).toInt().coerceAtLeast(1)
    private val rows = ceil(project.parcel.heightMeters / cell).toInt().coerceAtLeast(1)
    private val effort = FloatArray(columns * rows) { 0.8f + Random(it).nextFloat() * 0.5f }
    private val trodden = BooleanArray(columns * rows)

    init {
        val bodies =
            project.assets.mapNotNull { a ->
                presetsById[a.presetId]?.takeUnless(GeometryEngine::isSunSailPreset)?.let { GeometryEngine.assetWorldOutline(a, it) }
            }
        project.blockZones.filter { it.kind == FreeAreaKind.LANE }.forEach { lane -> cellsIn(lane.points).forEach { effort[it] *= 0.4f } }
        val closed = project.blockZones.filter(::isClosed).map { it.points }
        // Not forbidden: a tent in the way of every path must not leave its neighbours without one.
        (bodies + closed).flatMap(::cellsIn).toSet().forEach { effort[it] += 40f }
    }

    /** The cells with their middle in [outline]. */
    private fun cellsIn(outline: List<Vec2>): List<Int> {
        if (outline.isEmpty()) return emptyList()
        val box = Polygons.boundsOf(outline)
        val from = cellAt(Vec2(box.left, box.top))
        val to = cellAt(Vec2(box.right, box.bottom))
        return (from / columns..to / columns).flatMap { row ->
            (from % columns..to % columns).map { row * columns + it }.filter { Polygons.pointInPolygon(middleOf(it), outline) }
        }
    }

    /** The cells from each of [doors] to [goal], both included; the cheapest ways, found from the goal outwards (Dijkstra). */
    fun waysTo(
        goal: Vec2,
        doors: List<Vec2>,
    ): List<List<Int>> {
        val towardsGoal = IntArray(effort.size) { it }
        val cost = FloatArray(effort.size) { Float.MAX_VALUE }
        val open = CellQueue(cost)
        val start = cellAt(goal)
        cost[start] = 0f
        open.add(start)
        while (true) {
            val here = open.poll() ?: break
            neighbours(here) { next, length ->
                val through = cost[here] + effort[next] * length
                if (through < cost[next]) {
                    cost[next] = through
                    towardsGoal[next] = here
                    open.add(next)
                }
            }
        }
        val ways = doors.map { door -> generateSequence(cellAt(door)) { here -> towardsGoal[here].takeIf { it != here } }.toList() }
        ways.flatten().forEach { i ->
            if (!trodden[i]) effort[i] *= 0.5f
            trodden[i] = true
        }
        return ways
    }

    fun middleOf(index: Int) = Vec2((index % columns + 0.5f) * cell, (index / columns + 0.5f) * cell)

    fun cellAt(p: Vec2) = (p.y / cell).toInt().coerceIn(0, rows - 1) * columns + (p.x / cell).toInt().coerceIn(0, columns - 1)

    private inline fun neighbours(
        index: Int,
        visit: (next: Int, length: Float) -> Unit,
    ) {
        val x = index % columns
        val y = index / columns
        for (dy in -1..1) {
            for (dx in -1..1) {
                if ((dx == 0 && dy == 0) || x + dx !in 0 until columns || y + dy !in 0 until rows) continue
                visit(index + dy * columns + dx, if (dx != 0 && dy != 0) 1.414f else 1f)
            }
        }
    }
}

/** Cells by [cost], cheapest first (a binary heap; common Kotlin has no priority queue). */
private class CellQueue(
    private val cost: FloatArray,
) {
    private val cells = ArrayList<Int>()

    /** Cost when added: it may have fallen since, then the cell is in here again. */
    private val costs = ArrayList<Float>()

    fun add(cell: Int) {
        cells += cell
        costs += cost[cell]
        var i = cells.lastIndex
        while (i > 0 && costs[i] < costs[(i - 1) / 2]) {
            swap(i, (i - 1) / 2)
            i = (i - 1) / 2
        }
    }

    fun poll(): Int? {
        if (cells.isEmpty()) return null
        swap(0, cells.lastIndex)
        costs.removeAt(costs.lastIndex)
        val first = cells.removeAt(cells.lastIndex)
        var i = 0
        var child = cheapestChild(i)
        while (child != null && costs[child] < costs[i]) {
            swap(i, child)
            i = child
            child = cheapestChild(i)
        }
        return first
    }

    private fun cheapestChild(i: Int): Int? = (2 * i + 1..2 * i + 2).filter { it < costs.size }.minByOrNull { costs[it] }

    private fun swap(
        a: Int,
        b: Int,
    ) {
        cells[a] = cells[b].also { cells[b] = cells[a] }
        costs[a] = costs[b].also { costs[b] = costs[a] }
    }
}
