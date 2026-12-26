package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.RopeSegment
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.centre
import de.voculupo.historicalcamplayout.contains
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
private const val MAX_CELLS = 8000f
private const val MIN_CELL_METERS = 0.4f

/** Guy ropes run from the cloth down to the peg, so nobody walks under them, and beside them only with a little room. */
private const val ROPE_CLEARANCE = 0.35f
private const val WALL_CLEARANCE = 0.2f

/** From an entry, a goal or the gate somebody walks straight on up to here, also between ropes too narrow for the net. */
private const val FIRST_STEPS = 2f

/** Up to here a rope makes a path narrower; more than the widest path takes, see [WORN_EDGE]. */
private const val BARRIER_REACH = 2f

/** The faint outer edge of a [Footfall] in the drawing, as a multiple of its radius. */
internal const val WORN_EDGE = 1.5f

/**
 * Where the grass in the camp is worn: from every entry to the fires and the largest sun sail, around tents, guy ropes and
 * closed areas. Where nobody gets through there is no path.
 * Visitors have a path in from the road as well.
 * Paths that lead the same way become one, which is wider the more tents use it.
 */
internal fun campPaths(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
): List<Footfall> {
    if (project.assets.isEmpty()) return emptyList()
    val barriers = barriersOf(project, presetsById)
    val net = PathNet(project, presetsById, barriers)
    val goals = goalsOf(project, presetsById).map(net::goalAt)

    fun leadsOn(at: Vec2) = goals.any { net.startOf(at, it) != null }
    val entries =
        project.assets.mapNotNull { asset ->
            presetsById[asset.presetId]?.let { preset ->
                stepsOut(asset, preset).firstOrNull { (near, far) -> net.isClear(near, far) && leadsOn(far) }
            }
        }
    val (gate, road) = gateOf(project, presetsById, barriers, ::leadsOn)
    val doors = entries.map { it.second } + gate
    val ways = goals.flatMap { goal -> net.waysTo(goal, doors) }
    val users = ways.flatMap { it.cells.distinct() }.groupingBy { it }.eachCount()
    val worn =
        ways.flatMap { (door, cells, goal) ->
            val line = smooth(listOf(door) + cells.map(net::middleOf) + listOfNotNull(goal.at.takeIf { goal.isOpen }), net::isClear)
            footfalls(line) { share ->
                0.36f + 0.11f * sqrt(users.getValue(cells[(share * (cells.size - 1)).toInt()]).toFloat())
            }
        }
    val places = ways.map { it.goal }.distinct().map { Footfall(if (it.isOpen) it.at else net.middleOf(it.cell), 1.9f) }
    val thresholds = entries.flatMap { (near, far) -> footfalls(listOf(near, far)) { 0.47f } }
    // Ropes lie beside a path, not on it.
    return (worn + thresholds + footfalls(listOf(road, gate)) { 0.7f } + places).mapNotNull { step ->
        val room = net.ropeDistance(step.at, step.radius * WORN_EDGE) / WORN_EDGE
        step.copy(radius = minOf(step.radius, room)).takeIf { room > 0.05f }
    }
}

/** Something nobody walks across: a guy rope or a piece of a wall. */
private class Barrier(
    val line: RopeSegment,
    val clearance: Float,
) {
    val isRope get() = clearance == ROPE_CLEARANCE

    fun blocks(
        from: Vec2,
        to: Vec2,
    ): Boolean {
        val (a, b) = line
        // Most are far away.
        if (minOf(a.x, b.x) - clearance > maxOf(from.x, to.x) || maxOf(a.x, b.x) + clearance < minOf(from.x, to.x)) return false
        if (minOf(a.y, b.y) - clearance > maxOf(from.y, to.y) || maxOf(a.y, b.y) + clearance < minOf(from.y, to.y)) return false
        return Polygons.segmentDistance(a, b, from, to) < clearance
    }

    fun distanceTo(p: Vec2) = Polygons.pointToSegmentDistance(p, line.start, line.end)
}

private fun barriersOf(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
): List<Barrier> {
    val hidden = SailJoins.hiddenRopeIndices(project, presetsById.values.toList())
    val ropes =
        project.assets.filter { it.presetId in presetsById }.flatMap { asset ->
            GeometryEngine.visibleRopeSegments(asset, hidden[asset.id].orEmpty()).map { Barrier(it.value, ROPE_CLEARANCE) }
        }
    val walls =
        closedOutlines(project, presetsById).flatMap { outline ->
            outline.indices.map { Barrier(RopeSegment(outline[it], outline[(it + 1) % outline.size]), WALL_CLEARANCE) }
        }
    return ropes + walls
}

/** Tents and closed areas; under a sun sail people walk about. */
private fun closedOutlines(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
): List<List<Vec2>> =
    project.assets.mapNotNull { a ->
        presetsById[a.presetId]?.takeUnless(GeometryEngine::isSunSailPreset)?.let { GeometryEngine.assetWorldOutline(a, it) }
    } + project.blockZones.filter(::isClosed).map { it.points }

/**
 * Ways to step out of the entry, the best one first: from right in front of it to where one can turn. Beside the middle where
 * a guy rope is in front of the entry, and farther out where ropes stand on both sides.
 */
private fun stepsOut(
    asset: PlacedAsset,
    preset: TentPreset,
): List<Pair<Vec2, Vec2>> {
    val (door, out) = GeometryEngine.entryWorld(asset, preset) ?: return emptyList()

    fun at(
        far: Float,
        aside: Float,
    ) = Vec2(door.x + out.x * far - out.y * aside, door.y + out.y * far + out.x * aside)
    return listOf(1f, 1.5f, 2f, 2.5f).flatMap { far ->
        listOf(0f, 0.25f, -0.25f, 0.5f, -0.5f, 0.75f, -0.75f).map { aside -> at(0.9f, aside) to at(far, aside) }
    }
}

/** As long as nobody has said otherwise, visitors come from below, as in a new auto setup. */
internal val PlannerProject.visitorSide get() = autoSetup?.visitorSide ?: VisitorSide.BOTTOM

/**
 * Where visitors step onto the site, and where they leave the road for it: as near to the middle of their side as tents,
 * guy ropes and closed areas allow, and if possible where a way [leadsOn].
 */
private fun gateOf(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
    barriers: List<Barrier>,
    leadsOn: (Vec2) -> Boolean,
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
    val closed = closedOutlines(project, presetsById)
    val length = if (side == VisitorSide.TOP || side == VisitorSide.BOTTOM) width else height
    val free =
        generateSequence(0.5f) { it + 0.5f }
            .takeWhile { it < length }
            .filter { along -> listOf(0f, 1f, 2f).map { at(along, it) }.none { p -> closed.any { Polygons.pointInPolygon(p, it) } } }
            .sortedBy { abs(it - length / 2f) }
            .toList()
    val along =
        free.firstOrNull { along ->
            barriers.none { it.blocks(at(along, -ROAD_DISTANCE), at(along, 0.4f)) } && leadsOn(at(along, 0.4f))
        } ?: free.firstOrNull() ?: (length / 2f)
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
    return (fires + listOfNotNull(sail)).ifEmpty { listOf(project.parcel.centre) }
}

/** Rounds the corners of the net off, but not across anything in the way. */
private fun smooth(
    line: List<Vec2>,
    isClear: (Vec2, Vec2) -> Boolean,
): List<Vec2> {
    val points = line.toMutableList()
    repeat(6) {
        for (i in 1 until points.lastIndex) {
            val (a, p, b) = points.subList(i - 1, i + 2)
            val rounded = Vec2((a.x + 2 * p.x + b.x) / 4f, (a.y + 2 * p.y + b.y) / 4f)
            if (isClear(a, rounded) && isClear(rounded, b)) points[i] = rounded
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

/** Where paths lead to: a place and the cell next to it; not [isOpen] when a tent stands there, then they end at the cell. */
private data class Goal(
    val at: Vec2,
    val cell: Int,
    val isOpen: Boolean,
)

/** From [door] over [cells] to [goal]. */
private data class Way(
    val door: Vec2,
    val cells: List<Int>,
    val goal: Goal,
)

private const val OFF_SITE_EFFORT = 15f

/** A net of cells over the site; no step crosses a barrier, and following a lane or a path that is already there is easy. */
private class PathNet(
    project: PlannerProject,
    presetsById: Map<String, TentPreset>,
    private val barriers: List<Barrier>,
) {
    private val cell = maxOf(MIN_CELL_METERS, sqrt(project.parcel.widthMeters * project.parcel.heightMeters / MAX_CELLS))
    private val columns = ceil(project.parcel.widthMeters / cell).toInt().coerceAtLeast(1)
    private val rows = ceil(project.parcel.heightMeters / cell).toInt().coerceAtLeast(1)
    private val site = Rect(0f, 0f, columns * cell, rows * cell)
    private val effort = FloatArray(columns * rows) { 0.8f + Random(it).nextFloat() * 0.5f }
    private val trodden = BooleanArray(columns * rows)

    /** The barriers around a cell, so that nobody has to look at all of them. */
    private val near = arrayOfNulls<MutableList<Barrier>>(columns * rows)

    /** A bit per direction of [neighbours] in which something is in the way. */
    private val blocked = IntArray(columns * rows)

    /** Cells with the same number can be reached from each other; -1 = nobody walks there. */
    private val region = IntArray(columns * rows) { -1 }
    private val regionSizes = mutableListOf<Int>()

    init {
        project.blockZones.filter { it.kind == FreeAreaKind.LANE }.forEach { lane -> cellsIn(lane.points).forEach { effort[it] *= 0.4f } }
        // Beyond the line of the site only the way to and from the road is worth it.
        if (!project.parcel.isRectangle) {
            for (i in effort.indices) if (!project.parcel.contains(middleOf(i))) effort[i] *= OFF_SITE_EFFORT
        }
        val closed = BooleanArray(effort.size)
        closedOutlines(project, presetsById).flatMap(::cellsIn).forEach { closed[it] = true }
        barriers.forEach { barrier ->
            val box = Polygons.boundsOf(listOf(barrier.line.start, barrier.line.end)).inflate(BARRIER_REACH + 1.5f * cell)
            if (Polygons.boxesOverlap(box, site)) {
                cellsOf(box).forEach { i ->
                    val around = near[i] ?: mutableListOf<Barrier>().also { near[i] = it }
                    around += barrier
                }
            }
        }
        for (i in effort.indices) {
            val around = near[i] ?: continue
            val here = middleOf(i)
            if (around.any { it.isRope && it.distanceTo(here) < 2 * ROPE_CLEARANCE }) effort[i] *= 1.5f
            neighbours(i, evenBlocked = true) { next, _, direction ->
                val there = middleOf(next)
                if (closed[i] || closed[next] || around.any { it.blocks(here, there) }) blocked[i] = blocked[i] or (1 shl direction)
            }
        }
        for (i in effort.indices) if (region[i] < 0 && !closed[i]) numberRegion(i)
    }

    private fun numberRegion(start: Int) {
        val number = regionSizes.size
        val open = ArrayDeque(listOf(start))
        region[start] = number
        var size = 0
        while (open.isNotEmpty()) {
            size++
            neighbours(open.removeFirst()) { next, _, _ ->
                if (region[next] < 0) {
                    region[next] = number
                    open += next
                }
            }
        }
        regionSizes += size
    }

    private fun cellsOf(box: Rect): List<Int> {
        val from = cellAt(Vec2(box.left, box.top))
        val to = cellAt(Vec2(box.right, box.bottom))
        return (from / columns..to / columns).flatMap { row -> (from % columns..to % columns).map { row * columns + it } }
    }

    /** The cells with their middle in [outline]. */
    private fun cellsIn(outline: List<Vec2>): List<Int> {
        if (outline.isEmpty()) return emptyList()
        return cellsOf(Polygons.boundsOf(outline)).filter { Polygons.pointInPolygon(middleOf(it), outline) }
    }

    /** Whether somebody can walk straight from [from] to [to], which are near each other. */
    fun isClear(
        from: Vec2,
        to: Vec2,
    ) = near[cellAt(from)].orEmpty().none { it.blocks(from, to) }

    /** How far the next guy rope is from [p]; not looked for beyond [enough]. */
    fun ropeDistance(
        p: Vec2,
        enough: Float,
    ): Float {
        val around = if (enough <= BARRIER_REACH && site.contains(Offset(p.x, p.y))) near[cellAt(p)].orEmpty() else barriers
        return around.filter { it.isRope }.minOfOrNull { it.distanceTo(p) }?.coerceAtMost(enough) ?: enough
    }

    /** The cells around [p] that can be reached straight from there. */
    private fun cellsFrom(p: Vec2) =
        cellsOf(Rect(p.x, p.y, p.x, p.y).inflate(maxOf(cell, FIRST_STEPS))).filter { region[it] >= 0 && isClear(p, middleOf(it)) }

    fun goalAt(p: Vec2): Goal {
        val nearest = compareBy<Int> { GeometryEngine.distance(p, middleOf(it)) }
        cellsFrom(p).minWithOrNull(compareByDescending<Int> { regionSizes[region[it]] }.then(nearest))?.let { return Goal(p, it, true) }
        // A tent stands there, or a rope is in the way: as near as possible.
        val instead = effort.indices.filter { region[it] >= 0 }.minWithOrNull(nearest) ?: cellAt(p)
        return Goal(p, instead, false)
    }

    /** The first cell on the way from [door] to [goal]; null when there is no way. */
    fun startOf(
        door: Vec2,
        goal: Goal,
    ): Int? = cellsFrom(door).filter { region[it] == region[goal.cell] }.minByOrNull { GeometryEngine.distance(door, middleOf(it)) }

    /** The ways from those of [doors] that have one to [goal]; the cheapest ones, found from the goal outwards (Dijkstra). */
    fun waysTo(
        goal: Goal,
        doors: List<Vec2>,
    ): List<Way> {
        val towardsGoal = IntArray(effort.size) { it }
        val cost = FloatArray(effort.size) { Float.MAX_VALUE }
        val open = CellQueue(cost)
        cost[goal.cell] = 0f
        open.add(goal.cell)
        while (true) {
            val here = open.poll() ?: break
            neighbours(here) { next, length, _ ->
                val through = cost[here] + effort[next] * length
                if (through < cost[next]) {
                    cost[next] = through
                    towardsGoal[next] = here
                    open.add(next)
                }
            }
        }
        val ways =
            doors.mapNotNull { door ->
                val start = startOf(door, goal) ?: return@mapNotNull null
                Way(door, generateSequence(start) { here -> towardsGoal[here].takeIf { it != here } }.toList(), goal)
            }
        ways.flatMap { it.cells }.forEach { i ->
            if (!trodden[i]) effort[i] *= 0.5f
            trodden[i] = true
        }
        return ways
    }

    fun middleOf(index: Int) = Vec2((index % columns + 0.5f) * cell, (index / columns + 0.5f) * cell)

    private fun cellAt(p: Vec2) = (p.y / cell).toInt().coerceIn(0, rows - 1) * columns + (p.x / cell).toInt().coerceIn(0, columns - 1)

    private inline fun neighbours(
        index: Int,
        evenBlocked: Boolean = false,
        visit: (next: Int, length: Float, direction: Int) -> Unit,
    ) {
        val x = index % columns
        val y = index / columns
        for (dy in -1..1) {
            for (dx in -1..1) {
                val direction = (dy + 1) * 3 + dx + 1
                val isWay = evenBlocked || blocked[index] and (1 shl direction) == 0
                if (!isWay || (dx == 0 && dy == 0) || x + dx !in 0 until columns || y + dy !in 0 until rows) continue
                visit(index + dy * columns + dx, if (dx != 0 && dy != 0) 1.414f else 1f, direction)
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
