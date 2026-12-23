package de.voculupo.historicalcamplayout

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Sun sails joined to one area, with a small gap for the poles in their loops: which ones go together and how each is turned so the edges fit. */
object SailCloth {
    private const val SQUARE_TOLERANCE = 0.05f

    /** Counts a stretch of edge without a neighbour against a turn, but less than a shared one for it. */
    private const val MISFIT = 0.4f

    /** One sail of a joined area: turned by a quarter or not, and the ground it covers. */
    data class Piece(
        val preset: TentPreset,
        val turned: Boolean,
        val box: Rect,
    )

    /** Only sails pitched as an upright rectangle have edges that fit another one; a diamond stands alone. */
    fun isJoinable(preset: TentPreset): Boolean {
        val outline = GeometryEngine.localOutlinePoints(preset)
        if (outline.size != 4) return false
        val b = Polygons.boundsOf(outline)
        return outline.all { p ->
            min(abs(p.x - b.left), abs(p.x - b.right)) < SQUARE_TOLERANCE && min(abs(p.y - b.top), abs(p.y - b.bottom)) < SQUARE_TOLERANCE
        }
    }

    /**
     * The areas [sails] make, as indices into it. Not joined, every sail is its own. Joined, the ones that can be are
     * sorted by their longest edge and stay together except at the seams in [cuts] (seam 0 is behind the first sail).
     */
    fun groups(
        sails: List<TentPreset>,
        join: Boolean,
        cuts: Collection<Int> = emptyList(),
    ): List<List<Int>> {
        if (!join) return sails.indices.map(::listOf)
        val (square, single) = sails.indices.partition { isJoinable(sails[it]) }
        val order =
            square.sortedWith(
                compareByDescending<Int> { size(sails[it], false).let { b -> max(b.width, b.height) } }
                    .thenByDescending { size(sails[it], false).let { b -> b.width * b.height } },
            )
        val joined = mutableListOf<MutableList<Int>>()
        order.forEachIndexed { i, sail -> if (i == 0 || i - 1 in cuts) joined += mutableListOf(sail) else joined.last() += sail }
        return joined + single.map(::listOf)
    }

    /** A block needs four sails of one size; other groups lie behind each other instead. */
    fun canBeBlock(sails: List<TentPreset>): Boolean {
        val boxes = sails.map { size(it, false) }
        return sails.size == 4 && boxes.all { abs(it.width - boxes[0].width) < 0.01f && abs(it.height - boxes[0].height) < 0.01f }
    }

    /** The joined area around the origin, visitors at -y. Each sail shares an edge with the one before it. */
    fun arrange(
        sails: List<TentPreset>,
        layout: SailLayout,
    ): List<Piece> {
        if (sails.isEmpty()) return emptyList()
        val pieces =
            if (layout == SailLayout.BLOCK && canBeBlock(sails)) {
                val b = size(sails[0], false)
                val wide = b.width + SailJoins.GAP_METERS
                val high = b.height + SailJoins.GAP_METERS
                listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1).mapIndexed { i, (column, row) ->
                    Piece(sails[i], false, Rect(column * wide, row * high, column * wide + b.width, row * high + b.height))
                }
            } else {
                line(sails, layout != SailLayout.ROW)
            }
        val all = bounds(pieces)
        return pieces.map { it.copy(box = it.box.translate(-(all.left + all.right) / 2f, -(all.top + all.bottom) / 2f)) }
    }

    fun bounds(pieces: List<Piece>): Rect =
        Polygons.boundsOf(pieces.flatMap { listOf(Vec2(it.box.left, it.box.top), Vec2(it.box.right, it.box.bottom)) })

    /** The middle of the gap between two neighbouring [Piece]s, from end to end. */
    fun seam(
        a: Rect,
        b: Rect,
    ): Pair<Vec2, Vec2> =
        if (min(a.right, b.right) > max(a.left, b.left)) {
            val y = (min(a.bottom, b.bottom) + max(a.top, b.top)) / 2f
            Vec2(max(a.left, b.left), y) to Vec2(min(a.right, b.right), y)
        } else {
            val x = (min(a.right, b.right) + max(a.left, b.left)) / 2f
            Vec2(x, max(a.top, b.top)) to Vec2(x, min(a.bottom, b.bottom))
        }

    private fun line(
        sails: List<TentPreset>,
        deep: Boolean,
    ): List<Piece> {
        val turns = bestTurns(sails, deep)
        var at = 0f
        return sails.mapIndexed { i, preset ->
            val b = size(preset, turns[i])
            // Behind each other they share a middle, next to each other the front edge toward the visitors.
            val box = if (deep) Rect(-b.width / 2f, at, b.width / 2f, at + b.height) else Rect(at, 0f, at + b.width, b.height)
            at += (if (deep) b.height else b.width) + SailJoins.GAP_METERS
            Piece(preset, turns[i], box)
        }
    }

    /** Turns that let neighbours share the most edge, found one sail at a time for both ways the last one can lie. */
    private fun bestTurns(
        sails: List<TentPreset>,
        deep: Boolean,
    ): List<Boolean> {
        fun edge(
            preset: TentPreset,
            turned: Boolean,
        ) = size(preset, turned).let { if (deep) it.width else it.height }

        val ways = listOf(false, true)
        var best = ways.map { listOf(it) to 0f }
        sails.zipWithNext().forEach { (last, next) ->
            best =
                ways.map { turned ->
                    best
                        .map { (turns, score) ->
                            val a = edge(last, turns.last())
                            val b = edge(next, turned)
                            (turns + turned) to score + min(a, b) - MISFIT * abs(a - b)
                        }.maxBy { it.second }
                }
        }
        return best.maxBy { it.second }.first
    }

    private fun size(
        preset: TentPreset,
        turned: Boolean,
    ): Rect {
        val b = Polygons.boundsOf(GeometryEngine.localOutlinePoints(preset))
        return if (turned) Rect(0f, 0f, b.height, b.width) else Rect(0f, 0f, b.width, b.height)
    }
}
