package de.voculupo.historicalcamplayout

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * [count] ropes evenly around the wall of a round or oval tent, [length] meters from wall to peg.
 * The door, in the middle of the front (-y), lies halfway between two ropes.
 */
internal fun wallRopes(
    width: Float,
    depth: Float,
    count: Int,
    length: Float,
): List<RopeAnchor> {
    val radius = depth / 2f
    val straight = (width - depth) / 2f
    val bend = PI.toFloat() * radius

    fun onEnd(
        side: Float,
        angleDeg: Float,
    ): RopeAnchor {
        val a = angleDeg * PI.toFloat() / 180f
        return RopeAnchor(side * straight + radius * cos(a), radius * sin(a), length, angleDeg)
    }
    return List(count) { i ->
        // Counterclockwise from the door: half the front, the right end, the back, the left end, the rest of the front.
        val d = (i + 0.5f) * (4f * straight + 2f * bend) / count
        val back = d - straight - bend
        val left = back - 2f * straight
        when {
            d < straight -> RopeAnchor(d, -radius, length, -90f)
            back < 0f -> onEnd(1f, -90f + 180f * (d - straight) / bend)
            left < 0f -> RopeAnchor(straight - back, radius, length, 90f)
            left < bend -> onEnd(-1f, 90f + 180f * left / bend)
            else -> RopeAnchor(left - bend - straight, -radius, length, -90f)
        }
    }
}

/** One rope per side pole of a rectangular tent: at the corners (diagonal) and evenly in between. */
internal fun boxRopes(
    width: Float,
    depth: Float,
    alongWidth: Int,
    alongDepth: Int,
    length: Float,
): List<RopeAnchor> {
    val longSides =
        listOf(-1f, 1f).flatMap { side ->
            (0..alongWidth).map { i ->
                val angle =
                    when (i) {
                        0 -> 135f
                        alongWidth -> 45f
                        else -> 90f
                    }
                RopeAnchor(-width / 2f + width * i / alongWidth, side * depth / 2f, length, side * angle)
            }
        }
    val shortSides =
        (1 until alongDepth).flatMap { i ->
            val y = -depth / 2f + depth * i / alongDepth
            listOf(RopeAnchor(-width / 2f, y, length, 180f), RopeAnchor(width / 2f, y, length, 0f))
        }
    return longSides + shortSides
}

/** Two ropes from the poles 1 m left and right of the middle, two from the porch poles at -[front]. */
private fun porchRopes(
    ridgeLength: Float,
    front: Float,
    porchLength: Float,
) = listOf(
    RopeAnchor(-1f, 0f, ridgeLength, 180f),
    RopeAnchor(1f, 0f, ridgeLength, 0f),
    RopeAnchor(1f, -front, porchLength, -45f),
    RopeAnchor(-1f, -front, porchLength, 225f),
)

/** Tents known from finds or medieval pictures, in the sizes and with the ropes reenactment tent makers sell them. */
internal fun medievalTents(): List<TentPreset> =
    listOf(
        // On a wooden frame, no ropes. The two larger ones have the size of the Oseberg finds.
        TentPreset(
            id = "viking_3x2_7",
            name = "Wikingerzelt 2,7×3",
            shape = TentShapeType.A_FRAME,
            widthMeters = 2.7f,
            heightMeters = 3.0f,
            defaultHeightRange = HeightRange(0f, 2.0f),
            defaultSafetyMarginMeters = 0.2f,
        ),
        TentPreset(
            id = "viking_oseberg_small",
            name = "Wikingerzelt 4,2×5,3",
            shape = TentShapeType.A_FRAME,
            widthMeters = 4.15f,
            heightMeters = 5.3f,
            defaultHeightRange = HeightRange(0f, 2.67f),
            defaultSafetyMarginMeters = 0.2f,
        ),
        TentPreset(
            id = "viking_oseberg_large",
            name = "Wikingerzelt 4,5×5,3",
            shape = TentShapeType.A_FRAME,
            widthMeters = 4.45f,
            heightMeters = 5.25f,
            defaultHeightRange = HeightRange(0f, 3.45f),
            defaultSafetyMarginMeters = 0.2f,
        ),
        // Pegged down along the hem, no ropes.
        TentPreset(
            id = "geteld_4x2_5",
            name = "Geteld 2,5×4",
            shape = TentShapeType.SAXON,
            widthMeters = 4.0f,
            heightMeters = 2.5f,
            polygonPoints = saxonOutline(ridgeHalf = 0.95f, halfDepth = 1.25f, halfLength = 2.0f),
            defaultHeightRange = HeightRange(0f, 2.8f),
            defaultSafetyMarginMeters = 0.3f,
        ),
        TentPreset(
            id = "geteld_5x3",
            name = "Geteld 3×5",
            shape = TentShapeType.SAXON,
            widthMeters = 5.0f,
            heightMeters = 3.0f,
            polygonPoints = saxonOutline(ridgeHalf = 1.0f, halfDepth = 1.5f, halfLength = 2.5f),
            defaultHeightRange = HeightRange(0f, 3.2f),
            defaultSafetyMarginMeters = 0.3f,
        ),
        TentPreset(
            id = "norman_6x3",
            name = "Normannenzelt 3×6",
            shape = TentShapeType.SAXON,
            widthMeters = 6.0f,
            heightMeters = 3.0f,
            polygonPoints = saxonOutline(ridgeHalf = 1.625f, halfDepth = 1.5f, halfLength = 3.0f),
            defaultHeightRange = HeightRange(0f, 2.35f),
            defaultSafetyMarginMeters = 0.3f,
        ),
        TentPreset(
            id = "soldier_2_75x1_25",
            name = "Soldatenzelt 1,3×2,8",
            shape = TentShapeType.SAXON,
            widthMeters = 2.75f,
            heightMeters = 1.25f,
            polygonPoints = saxonOutline(ridgeHalf = 0.85f, halfDepth = 0.625f, halfLength = 1.375f),
            defaultHeightRange = HeightRange(0f, 1.25f),
            defaultSafetyMarginMeters = 0.3f,
        ),
        TentPreset(
            id = "soldier_4x2_5",
            name = "Soldatenzelt 2,5×4",
            shape = TentShapeType.SAXON,
            widthMeters = 4.0f,
            heightMeters = 2.5f,
            polygonPoints = saxonOutline(ridgeHalf = 0.85f, halfDepth = 1.25f, halfLength = 2.0f),
            defaultHeightRange = HeightRange(0f, 2.05f),
            defaultSafetyMarginMeters = 0.3f,
        ),
        TentPreset(
            id = "cone_3",
            name = "Kegelzelt 3 m",
            shape = TentShapeType.CIRCLE,
            widthMeters = 3.0f,
            heightMeters = 3.0f,
            defaultHeightRange = HeightRange(0f, 2.6f),
            defaultSafetyMarginMeters = 0.3f,
        ),
        TentPreset(
            id = "cone_4",
            name = "Kegelzelt 4 m",
            shape = TentShapeType.CIRCLE,
            widthMeters = 4.0f,
            heightMeters = 4.0f,
            defaultHeightRange = HeightRange(0f, 3.0f),
            defaultSafetyMarginMeters = 0.3f,
        ),
        TentPreset(
            id = "cone_5",
            name = "Kegelzelt 5 m",
            shape = TentShapeType.CIRCLE,
            widthMeters = 5.0f,
            heightMeters = 5.0f,
            defaultHeightRange = HeightRange(0f, 3.35f),
            defaultSafetyMarginMeters = 0.3f,
        ),
        // One rope per side pole. The pegs stand at least 1.5 m from the wall, farther in wind.
        TentPreset(
            id = "pavilion_4",
            name = "Ritterzelt rund 4 m, 16 Seile",
            shape = TentShapeType.CIRCLE,
            widthMeters = 4.0f,
            heightMeters = 4.0f,
            ropeAnchors = wallRopes(4f, 4f, count = 16, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 3.5f),
            defaultSafetyMarginMeters = 0.6f,
        ),
        TentPreset(
            id = "pavilion_3x6",
            name = "Ritterzelt oval 3×6",
            shape = TentShapeType.CAPSULE,
            widthMeters = 6.0f,
            heightMeters = 3.0f,
            ropeAnchors = wallRopes(6f, 3f, count = 20, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 3.5f),
            defaultSafetyMarginMeters = 0.6f,
        ),
        TentPreset(
            id = "pavilion_4x8",
            name = "Ritterzelt oval 4×8",
            shape = TentShapeType.CAPSULE,
            widthMeters = 8.0f,
            heightMeters = 4.0f,
            ropeAnchors = wallRopes(8f, 4f, count = 26, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 3.5f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        TentPreset(
            id = "pavilion_7x11",
            name = "Ritterzelt oval 7×11",
            shape = TentShapeType.CAPSULE,
            widthMeters = 11.0f,
            heightMeters = 7.0f,
            ropeAnchors = wallRopes(11f, 7f, count = 40, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 4.0f),
            defaultSafetyMarginMeters = 0.8f,
        ),
    )

/** Sold as medieval and common on markets, but hardly known from the Middle Ages; the list marks them. */
internal fun marketTents(): List<TentPreset> =
    listOf(
        TentPreset(
            id = "knight_square_3",
            name = "Ritterzelt eckig 3×3",
            shape = TentShapeType.RECTANGLE,
            widthMeters = 3.0f,
            heightMeters = 3.0f,
            ropeAnchors = boxRopes(3f, 3f, alongWidth = 2, alongDepth = 2, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 2.6f),
            defaultSafetyMarginMeters = 0.6f,
        ),
        TentPreset(
            id = "knight_square_4",
            name = "Ritterzelt eckig 4×4",
            shape = TentShapeType.RECTANGLE,
            widthMeters = 4.0f,
            heightMeters = 4.0f,
            ropeAnchors = boxRopes(4f, 4f, alongWidth = 4, alongDepth = 4, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 3.0f),
            defaultSafetyMarginMeters = 0.6f,
        ),
        TentPreset(
            id = "knight_square_5",
            name = "Ritterzelt eckig 5×5",
            shape = TentShapeType.RECTANGLE,
            widthMeters = 5.0f,
            heightMeters = 5.0f,
            ropeAnchors = boxRopes(5f, 5f, alongWidth = 4, alongDepth = 4, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 3.0f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        TentPreset(
            id = "knight_square_6",
            name = "Ritterzelt eckig 6×6",
            shape = TentShapeType.RECTANGLE,
            widthMeters = 6.0f,
            heightMeters = 6.0f,
            ropeAnchors = boxRopes(6f, 6f, alongWidth = 5, alongDepth = 5, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 3.0f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        TentPreset(
            id = "knight_rect_4x6",
            name = "Ritterzelt eckig 4×6",
            shape = TentShapeType.RECTANGLE,
            widthMeters = 6.0f,
            heightMeters = 4.0f,
            ropeAnchors = boxRopes(6f, 4f, alongWidth = 6, alongDepth = 4, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 3.5f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        TentPreset(
            id = "knight_rect_5x8",
            name = "Ritterzelt eckig 5×8",
            shape = TentShapeType.RECTANGLE,
            widthMeters = 8.0f,
            heightMeters = 5.0f,
            ropeAnchors = boxRopes(8f, 5f, alongWidth = 6, alongDepth = 4, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 3.5f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        TentPreset(
            id = "trader_4x2_5",
            name = "Händlerzelt 2,5×4",
            shape = TentShapeType.SAXON,
            widthMeters = 4.0f,
            heightMeters = 4.05f,
            polygonPoints = saxonOutline(ridgeHalf = 1.0f, halfDepth = 1.25f, halfLength = 2.0f, porchHalfWidth = 1.0f, porchDepth = 1.55f),
            ropeAnchors = porchRopes(ridgeLength = 2f, front = 2.8f, porchLength = 1.5f),
            defaultHeightRange = HeightRange(0f, 2.5f),
            defaultSafetyMarginMeters = 0.5f,
        ),
        TentPreset(
            id = "trader_4x6",
            name = "Händlerzelt 4×6",
            shape = TentShapeType.SAXON,
            widthMeters = 6.0f,
            heightMeters = 5.6f,
            polygonPoints = saxonOutline(ridgeHalf = 1.0f, halfDepth = 2.0f, halfLength = 3.0f, porchHalfWidth = 1.0f, porchDepth = 1.6f),
            ropeAnchors = porchRopes(ridgeLength = 3f, front = 3.6f, porchLength = 1.8f),
            defaultHeightRange = HeightRange(0f, 3.0f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        TentPreset(
            id = "saxon_5x7",
            name = "Sachsenzelt 5×7 mit Vordach",
            shape = TentShapeType.SAXON,
            widthMeters = 7.0f,
            heightMeters = 6.5f,
            polygonPoints = saxonOutline(ridgeHalf = 1.0f, halfDepth = 2.5f, halfLength = 3.5f, porchHalfWidth = 1.0f, porchDepth = 1.5f),
            ropeAnchors = porchRopes(ridgeLength = 3.5f, front = 4f, porchLength = 2f),
            defaultHeightRange = HeightRange(0f, 3.5f),
            defaultSafetyMarginMeters = 0.8f,
        ),
    )

private val marketTentIds = marketTents().map { it.id }.toSet()

internal fun isMarketTent(preset: TentPreset) = preset.id in marketTentIds
