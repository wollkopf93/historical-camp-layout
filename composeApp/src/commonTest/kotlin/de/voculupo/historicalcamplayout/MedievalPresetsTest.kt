package de.voculupo.historicalcamplayout

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MedievalPresetsTest {
    private val presets = defaultPresets().associateBy { it.id }

    /** Ropes as the tent makers list them (their number, or that of the large pegs). */
    @Test
    fun ropeCounts_matchTheMakers() {
        val expected =
            mapOf(
                "round_3x3" to 10,
                "round_4" to 12,
                "round_5" to 16,
                "oval_6x4" to 18,
                "pavilion_4" to 16,
                "pavilion_3x6" to 20,
                "pavilion_4x8" to 26,
                "pavilion_7x11" to 40,
                "knight_square_3" to 8,
                "knight_square_4" to 16,
                "knight_square_5" to 16,
                "knight_square_6" to 20,
                "knight_rect_4x6" to 20,
                "knight_rect_5x8" to 20,
                "saxon_5x7" to 4,
                "trader_4x2_5" to 4,
                "trader_4x6" to 4,
                "viking_3x2_7" to 0,
                "geteld_5x3" to 0,
                "cone_5" to 0,
            )
        assertEquals(expected, expected.mapValues { (id, _) -> presets.getValue(id).ropeAnchors.size })
    }

    @Test
    fun wallRopes_areEvenAndLeaveTheDoorFree() {
        listOf(4f to 4f, 6f to 3f, 8f to 4f, 11f to 7f).forEach { (width, depth) ->
            val ropes = wallRopes(width, depth, count = 20, length = 1.5f)
            val half = (width - depth) / 2f
            ropes.forEach {
                val fromRidge = hypot((abs(it.localX) - half).coerceAtLeast(0f), it.localY)
                assertEquals(depth / 2f, fromRidge, 0.001f, "$width×$depth: ${it.localX}, ${it.localY} is on the wall")
            }
            ropes.forEach { rope -> assertTrue(ropes.any { abs(it.localX + rope.localX) < 0.01f && abs(it.localY - rope.localY) < 0.01f }) }
            assertTrue(ropes.none { abs(it.localX) < 0.1f && it.localY < 0f }, "$width×$depth: a rope blocks the door")
            assertEquals(ropes.size, ropes.map { it.localX to it.localY }.toSet().size)
        }
    }

    @Test
    fun ropesPointAwayFromTheTent() {
        presets.values.forEach { preset ->
            preset.ropeAnchors.filter { it.localX != 0f || it.localY != 0f }.forEach {
                val a = (it.outwardAngleDeg ?: 0f) * 3.14159f / 180f
                val out = it.localX * kotlin.math.cos(a) + it.localY * kotlin.math.sin(a)
                assertTrue(out > 0f, "${preset.id}: rope at ${it.localX}, ${it.localY} points inwards")
            }
        }
    }

    @Test
    fun outlines_haveTheStatedSizeAndNoRepeatedCorner() {
        presets.values.filter { it.shape == TentShapeType.SAXON }.forEach { preset ->
            val points = GeometryEngine.localOutlinePoints(preset)
            assertEquals(preset.widthMeters, points.maxOf { it.x } - points.minOf { it.x }, 0.01f, preset.id)
            assertEquals(preset.heightMeters, points.maxOf { it.y } - points.minOf { it.y }, 0.01f, preset.id)
            assertEquals(points.size, points.toSet().size, preset.id)
        }
    }
}
