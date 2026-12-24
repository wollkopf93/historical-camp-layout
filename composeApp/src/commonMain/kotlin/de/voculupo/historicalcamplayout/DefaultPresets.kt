package de.voculupo.historicalcamplayout

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Saxon tent footprint: straight sides under the ridge, rounded (half-elliptic) ends where the end gores
 * come down, and an optional porch sticking out at the front (-y, the entry side).
 */
internal fun saxonOutline(
    ridgeHalf: Float,
    halfDepth: Float,
    halfLength: Float,
    porchHalfWidth: Float = 0f,
    porchDepth: Float = 0f,
): List<Vec2> {
    val steps = 6
    val rx = halfLength - ridgeHalf

    fun arc(
        sign: Float,
        from: Float,
        to: Float,
    ) = (1 until steps).map { i ->
        val a = from + (to - from) * i / steps
        Vec2(sign * (ridgeHalf + rx * cos(a)), halfDepth * sin(a))
    }
    val quarter = (PI / 2).toFloat()
    val porch =
        if (porchDepth > 0f) {
            listOf(
                Vec2(porchHalfWidth, -halfDepth),
                Vec2(porchHalfWidth, -halfDepth - porchDepth),
                Vec2(-porchHalfWidth, -halfDepth - porchDepth),
                Vec2(-porchHalfWidth, -halfDepth),
            )
        } else {
            emptyList()
        }
    val outline =
        listOf(Vec2(-ridgeHalf, halfDepth), Vec2(ridgeHalf, halfDepth)) +
            arc(1f, quarter, -quarter) +
            Vec2(ridgeHalf, -halfDepth) +
            porch +
            Vec2(-ridgeHalf, -halfDepth) +
            arc(-1f, -quarter, quarter)
    return outline.distinct() // a porch as wide as the ridge starts at the same corner
}

private fun formerPorchRopes(
    side: Float,
    porchX: Float,
    porchY: Float,
    length: Float,
    porchLength: Float,
) = listOf(
    RopeAnchor(-side, 0f, length, 180f),
    RopeAnchor(side, 0f, length, 0f),
    RopeAnchor(porchX, porchY, porchLength, -45f),
    RopeAnchor(-porchX, porchY, porchLength, 225f),
)

private fun formerRoundRopes(
    radius: Float,
    length: Float,
) = listOf(
    RopeAnchor(0f, -radius, length, -90f),
    RopeAnchor(radius, 0f, length, 0f),
    RopeAnchor(0f, radius, length, 90f),
    RopeAnchor(-radius, 0f, length, 180f),
)

/** The ropes of built-in tents before they got those of real ones: tents in older camps still have these. */
internal val formerRopeAnchors: Map<String, List<RopeAnchor>> =
    mapOf(
        "saxon_3x5" to formerPorchRopes(side = 1.5f, porchX = 0.75f, porchY = -2.7f, length = 2.5f, porchLength = 1.8f),
        "saxon_4x6" to formerPorchRopes(side = 1.5f, porchX = 1f, porchY = -3.5f, length = 3f, porchLength = 2f),
        "oval_6x4" to
            listOf(
                RopeAnchor(-3f, 0f, 1.5f, 180f),
                RopeAnchor(3f, 0f, 1.5f, 0f),
                RopeAnchor(0f, -2f, 1.5f, -90f),
                RopeAnchor(0f, 2f, 1.5f, 90f),
            ),
        "round_4" to formerRoundRopes(radius = 2f, length = 1.5f),
        "round_3x3" to formerRoundRopes(radius = 1.5f, length = 1.3f),
        "round_5" to formerRoundRopes(radius = 2.5f, length = 1.8f),
    )

fun defaultPresets(): List<TentPreset> =
    listOf(
        // ==========================================
        // SACHSENZELTE (Masten-Ankerpunkte innen, Seile verlängert)
        // ==========================================
        TentPreset(
            id = "saxon_2x4",
            name = "Sachsenzelt 2×4 mit Vordach",
            shape = TentShapeType.SAXON,
            widthMeters = 4f,
            heightMeters = 3f,
            polygonPoints = saxonOutline(ridgeHalf = 1.0f, halfDepth = 1.0f, halfLength = 2.0f, porchHalfWidth = 0.5f, porchDepth = 1.0f),
            ropeAnchors =
                listOf(
                    RopeAnchor(localX = -1.0f, localY = 0f, lengthMeters = 2.0f, outwardAngleDeg = 180f),
                    RopeAnchor(localX = 1.0f, localY = 0f, lengthMeters = 2.0f, outwardAngleDeg = 0f),
                    RopeAnchor(localX = 0.5f, localY = -2.0f, lengthMeters = 1.5f, outwardAngleDeg = -45f),
                    RopeAnchor(localX = -0.5f, localY = -2.0f, lengthMeters = 1.5f, outwardAngleDeg = 225f),
                ),
            defaultHeightRange = HeightRange(0f, 2.0f),
            defaultSafetyMarginMeters = 0.5f,
        ),
        TentPreset(
            id = "saxon_3x5",
            name = "Sachsenzelt 3×5 mit Vordach",
            shape = TentShapeType.SAXON,
            widthMeters = 5f,
            heightMeters = 4.2f,
            polygonPoints = saxonOutline(ridgeHalf = 1.0f, halfDepth = 1.5f, halfLength = 2.5f, porchHalfWidth = 0.75f, porchDepth = 1.2f),
            ropeAnchors =
                listOf(
                    RopeAnchor(localX = -1.0f, localY = 0f, lengthMeters = 2.5f, outwardAngleDeg = 180f),
                    RopeAnchor(localX = 1.0f, localY = 0f, lengthMeters = 2.5f, outwardAngleDeg = 0f),
                    RopeAnchor(localX = 0.75f, localY = -2.7f, lengthMeters = 1.8f, outwardAngleDeg = -45f),
                    RopeAnchor(localX = -0.75f, localY = -2.7f, lengthMeters = 1.8f, outwardAngleDeg = 225f),
                ),
            defaultHeightRange = HeightRange(0f, 2.2f),
            defaultSafetyMarginMeters = 0.6f,
        ),
        TentPreset(
            id = "saxon_4x6",
            name = "Sachsenzelt 4×6 mit Vordach",
            shape = TentShapeType.SAXON,
            widthMeters = 6f,
            heightMeters = 5.5f,
            polygonPoints = saxonOutline(ridgeHalf = 1.0f, halfDepth = 2.0f, halfLength = 3.0f, porchHalfWidth = 1.0f, porchDepth = 1.5f),
            ropeAnchors =
                listOf(
                    RopeAnchor(localX = -1.0f, localY = 0f, lengthMeters = 3.0f, outwardAngleDeg = 180f),
                    RopeAnchor(localX = 1.0f, localY = 0f, lengthMeters = 3.0f, outwardAngleDeg = 0f),
                    RopeAnchor(localX = 1.0f, localY = -3.5f, lengthMeters = 2.0f, outwardAngleDeg = -45f),
                    RopeAnchor(localX = -1.0f, localY = -3.5f, lengthMeters = 2.0f, outwardAngleDeg = 225f),
                ),
            defaultHeightRange = HeightRange(0f, 2.5f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        // ==========================================
        // SACHSENZELTE (GESCHLOSSEN - OHNE VORDACH)
        // ==========================================
        // 1. Sachsen 2x4 Geschlossen (Reine Grundfläche ca. 2x4m)
        TentPreset(
            id = "saxon_2x4_closed",
            name = "Sachsenzelt 2×4 ohne Vordach",
            shape = TentShapeType.SAXON,
            widthMeters = 4.0f,
            heightMeters = 2.0f,
            polygonPoints = saxonOutline(ridgeHalf = 1.0f, halfDepth = 1.0f, halfLength = 2.0f),
            ropeAnchors =
                listOf(
                    RopeAnchor(-1.0f, 1.0f, 1.5f, 90f),
                    RopeAnchor(1.0f, 1.0f, 1.5f, 90f),
                    RopeAnchor(1.0f, -1.0f, 1.5f, -90f),
                    RopeAnchor(-1.0f, -1.0f, 1.5f, -90f),
                ),
            defaultHeightRange = HeightRange(0f, 2.0f),
            defaultSafetyMarginMeters = 0.5f,
        ),
        // 2. Sachsen 3x5 Geschlossen (Reine Grundfläche ca. 3x5m)
        TentPreset(
            id = "saxon_3x5_closed",
            name = "Sachsenzelt 3×5 ohne Vordach",
            shape = TentShapeType.SAXON,
            widthMeters = 5.0f,
            heightMeters = 3.0f,
            polygonPoints = saxonOutline(ridgeHalf = 1.0f, halfDepth = 1.5f, halfLength = 2.5f),
            ropeAnchors =
                listOf(
                    RopeAnchor(-1.0f, 0f, 2.5f, 180f),
                    RopeAnchor(1.0f, 0f, 2.5f, 0f),
                ),
            defaultHeightRange = HeightRange(0f, 2.2f),
            defaultSafetyMarginMeters = 0.6f,
        ),
        // 3. Sachsen 4x6 Geschlossen (Reine Grundfläche ca. 4x6m)
        TentPreset(
            id = "saxon_4x6_closed",
            name = "Sachsenzelt 4×6 ohne Vordach",
            shape = TentShapeType.SAXON,
            widthMeters = 6.0f,
            heightMeters = 4.0f,
            polygonPoints = saxonOutline(ridgeHalf = 1.5f, halfDepth = 2.0f, halfLength = 3.0f),
            ropeAnchors =
                listOf(
                    RopeAnchor(-1.5f, 0f, 3.0f, 180f),
                    RopeAnchor(1.5f, 0f, 3.0f, 0f),
                ),
            defaultHeightRange = HeightRange(0f, 2.5f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        TentPreset(
            id = "saxon_niord_6",
            name = "Sachsenzelt 2,5×6 mit Vordach",
            shape = TentShapeType.SAXON,
            widthMeters = 6f,
            heightMeters = 4f,
            polygonPoints = saxonOutline(ridgeHalf = 1.5f, halfDepth = 1.25f, halfLength = 3.0f, porchHalfWidth = 0.75f, porchDepth = 1.5f),
            ropeAnchors =
                listOf(
                    RopeAnchor(localX = -1.5f, localY = 0f, lengthMeters = 3.0f, outwardAngleDeg = 180f),
                    RopeAnchor(localX = 1.5f, localY = 0f, lengthMeters = 3.0f, outwardAngleDeg = 0f),
                    RopeAnchor(localX = 0.75f, localY = -2.75f, lengthMeters = 2.0f, outwardAngleDeg = -45f),
                    RopeAnchor(localX = -0.75f, localY = -2.75f, lengthMeters = 2.0f, outwardAngleDeg = 225f),
                ),
            defaultSafetyMarginMeters = 0.8f,
            defaultHeightRange = HeightRange(0f, 2.2f),
        ),
        // ==========================================
        // KEILZELTE (A-FRAME) - RECHTECKIGE FORM
        // ==========================================
        TentPreset(
            id = "a_tent_2x3_basic",
            name = "Keilzelt 2×3",
            shape = TentShapeType.A_FRAME,
            widthMeters = 2.0f,
            heightMeters = 3.0f,
            ropeAnchors =
                listOf(
                    RopeAnchor(localX = 0f, localY = -1.5f, lengthMeters = 1.8f, outwardAngleDeg = -90f),
                    RopeAnchor(localX = 0f, localY = 1.5f, lengthMeters = 1.8f, outwardAngleDeg = 90f),
                ),
            defaultHeightRange = HeightRange(0f, 1.8f),
            defaultSafetyMarginMeters = 0.3f,
        ),
        TentPreset(
            id = "a_tent_2_5x3_full",
            name = "Keilzelt 2,5×3",
            shape = TentShapeType.A_FRAME,
            widthMeters = 2.5f,
            heightMeters = 3.0f,
            ropeAnchors =
                listOf(
                    RopeAnchor(localX = 0f, localY = -1.5f, lengthMeters = 2.0f, outwardAngleDeg = -90f),
                    RopeAnchor(localX = 0f, localY = 1.5f, lengthMeters = 2.0f, outwardAngleDeg = 90f),
                    RopeAnchor(localX = -1.25f, localY = 0f, lengthMeters = 0.6f, outwardAngleDeg = 180f),
                    RopeAnchor(localX = 1.25f, localY = 0f, lengthMeters = 0.6f, outwardAngleDeg = 0f),
                ),
            defaultHeightRange = HeightRange(0f, 2.0f),
            defaultSafetyMarginMeters = 0.5f,
        ),
        TentPreset(
            id = "a_tent_3x4_frame",
            name = "Keilzelt 3×4",
            shape = TentShapeType.A_FRAME,
            widthMeters = 3.0f,
            heightMeters = 4.0f,
            ropeAnchors = emptyList(),
            defaultHeightRange = HeightRange(0f, 2.3f),
            defaultSafetyMarginMeters = 0.2f,
        ),
        TentPreset(
            id = "a_tent_4x5_pro",
            name = "Keilzelt 4×5",
            shape = TentShapeType.A_FRAME,
            widthMeters = 4.0f,
            heightMeters = 5.0f,
            ropeAnchors =
                listOf(
                    RopeAnchor(localX = 0f, localY = -2.5f, lengthMeters = 2.5f, outwardAngleDeg = -75f),
                    RopeAnchor(localX = 0f, localY = -2.5f, lengthMeters = 2.5f, outwardAngleDeg = -105f),
                    RopeAnchor(localX = 0f, localY = 2.5f, lengthMeters = 2.5f, outwardAngleDeg = 75f),
                    RopeAnchor(localX = 0f, localY = 2.5f, lengthMeters = 2.5f, outwardAngleDeg = 105f),
                ),
            defaultHeightRange = HeightRange(0f, 2.5f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        // ==========================================
        // RITTERZELTE RUND & OVAL (Kapseln)
        // ==========================================
        TentPreset(
            id = "oval_6x4",
            name = "Ritterzelt oval 4×6",
            shape = TentShapeType.CAPSULE,
            widthMeters = 6f,
            heightMeters = 4f,
            ropeAnchors = wallRopes(6f, 4f, count = 18, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 2.3f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        TentPreset(
            id = "round_4",
            name = "Ritterzelt rund 4 m",
            shape = TentShapeType.CIRCLE,
            widthMeters = 4f,
            heightMeters = 4f,
            ropeAnchors = wallRopes(4f, 4f, count = 12, length = 1.5f),
            defaultHeightRange = HeightRange(0f, 2.6f),
            defaultSafetyMarginMeters = 0.6f,
        ),
        TentPreset(
            id = "round_3x3",
            name = "Ritterzelt rund 3 m",
            shape = TentShapeType.CIRCLE,
            widthMeters = 3f,
            heightMeters = 3f,
            ropeAnchors = wallRopes(3f, 3f, count = 10, length = 1.3f),
            defaultHeightRange = HeightRange(0f, 2.3f),
            defaultSafetyMarginMeters = 0.6f,
        ),
        TentPreset(
            id = "round_5",
            name = "Ritterzelt rund 5 m",
            shape = TentShapeType.CIRCLE,
            widthMeters = 5f,
            heightMeters = 5f,
            ropeAnchors = wallRopes(5f, 5f, count = 16, length = 1.8f),
            defaultHeightRange = HeightRange(0f, 3.5f),
            defaultSafetyMarginMeters = 0.8f,
        ),
        // ==========================================
        // SONNENSEGEL - 6 METER KLASSE
        // ==========================================
        TentPreset(
            id = "sun_sail_6x6_flat",
            name = "Sonnensegel 6×6 flach",
            shape = TentShapeType.POLYGON,
            widthMeters = 6f,
            heightMeters = 6f,
            polygonPoints = listOf(Vec2(-3f, -3f), Vec2(3f, -3f), Vec2(3f, 3f), Vec2(-3f, 3f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(-3f, -3f, 2.5f, 210f),
                    RopeAnchor(-3f, -3f, 2.5f, 240f),
                    RopeAnchor(3f, -3f, 2.5f, 300f),
                    RopeAnchor(3f, -3f, 2.5f, 330f),
                    RopeAnchor(3f, 3f, 2.5f, 30f),
                    RopeAnchor(3f, 3f, 2.5f, 60f),
                    RopeAnchor(-3f, 3f, 2.5f, 120f),
                    RopeAnchor(-3f, 3f, 2.5f, 150f),
                    RopeAnchor(0f, -3f, 2.0f, 255f),
                    RopeAnchor(0f, -3f, 2.0f, 285f),
                    RopeAnchor(3f, 0f, 2.0f, 345f),
                    RopeAnchor(3f, 0f, 2.0f, 15f),
                    RopeAnchor(0f, 3f, 2.0f, 75f),
                    RopeAnchor(0f, 3f, 2.0f, 105f),
                    RopeAnchor(-3f, 0f, 2.0f, 165f),
                    RopeAnchor(-3f, 0f, 2.0f, 195f),
                ),
            defaultHeightRange = HeightRange(2.0f, 3.0f),
        ),
        TentPreset(
            id = "sun_sail_6x6_diamond",
            name = "Sonnensegel 6×6 als Raute",
            shape = TentShapeType.POLYGON,
            widthMeters = 8.5f,
            heightMeters = 8.5f,
            polygonPoints = listOf(Vec2(0f, -4.25f), Vec2(4.25f, 0f), Vec2(0f, 4.25f), Vec2(-4.25f, 0f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(0f, -4.25f, 2.0f, 255f),
                    RopeAnchor(0f, -4.25f, 2.0f, 285f),
                    RopeAnchor(4.25f, 0f, 2.0f, 345f),
                    RopeAnchor(4.25f, 0f, 2.0f, 15f),
                    RopeAnchor(0f, 4.25f, 2.0f, 75f),
                    RopeAnchor(0f, 4.25f, 2.0f, 105f),
                    RopeAnchor(-4.25f, 0f, 2.0f, 165f),
                    RopeAnchor(-4.25f, 0f, 2.0f, 195f),
                    RopeAnchor(2.12f, -2.12f, 1.5f, 300f),
                    RopeAnchor(2.12f, -2.12f, 1.5f, 330f),
                    RopeAnchor(2.12f, 2.12f, 1.5f, 30f),
                    RopeAnchor(2.12f, 2.12f, 1.5f, 60f),
                    RopeAnchor(-2.12f, 2.12f, 1.5f, 120f),
                    RopeAnchor(-2.12f, 2.12f, 1.5f, 150f),
                    RopeAnchor(-2.12f, -2.12f, 1.5f, 210f),
                    RopeAnchor(-2.12f, -2.12f, 1.5f, 240f),
                ),
            defaultHeightRange = HeightRange(0.5f, 3.5f),
        ),
        TentPreset(
            id = "sun_sail_6x2_flat",
            name = "Sonnensegel 2×6 flach",
            shape = TentShapeType.POLYGON,
            widthMeters = 6f,
            heightMeters = 2f,
            polygonPoints = listOf(Vec2(-3f, -1f), Vec2(3f, -1f), Vec2(3f, 1f), Vec2(-3f, 1f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(-3f, -1f, 1.5f, 210f),
                    RopeAnchor(-3f, -1f, 1.5f, 240f),
                    RopeAnchor(3f, -1f, 1.5f, 300f),
                    RopeAnchor(3f, -1f, 1.5f, 330f),
                    RopeAnchor(3f, 1f, 1.5f, 30f),
                    RopeAnchor(3f, 1f, 1.5f, 60f),
                    RopeAnchor(-3f, 1f, 1.5f, 120f),
                    RopeAnchor(-3f, 1f, 1.5f, 150f),
                    RopeAnchor(0f, -1f, 1.5f, 255f),
                    RopeAnchor(0f, -1f, 1.5f, 285f),
                    RopeAnchor(0f, 1f, 1.5f, 75f),
                    RopeAnchor(0f, 1f, 1.5f, 105f),
                ),
            defaultHeightRange = HeightRange(2.0f, 2.4f),
        ),
        TentPreset(
            id = "sun_sail_6x2_folded",
            name = "Sonnensegel 2×6 geklappt",
            shape = TentShapeType.POLYGON,
            widthMeters = 4f,
            heightMeters = 2f,
            polygonPoints = listOf(Vec2(-2f, -1f), Vec2(2f, -1f), Vec2(2f, 1f), Vec2(-2f, 1f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(-2f, -1f, 1.2f, 210f),
                    RopeAnchor(-2f, -1f, 1.2f, 240f),
                    RopeAnchor(2f, -1f, 1.2f, 300f),
                    RopeAnchor(2f, -1f, 1.2f, 330f),
                    RopeAnchor(2f, 1f, 1.2f, 30f),
                    RopeAnchor(2f, 1f, 1.2f, 60f),
                    RopeAnchor(-2f, 1f, 1.2f, 120f),
                    RopeAnchor(-2f, 1f, 1.2f, 150f),
                    RopeAnchor(0f, -1f, 1.2f, 255f),
                    RopeAnchor(0f, -1f, 1.2f, 285f),
                    RopeAnchor(0f, 1f, 1.2f, 75f),
                    RopeAnchor(0f, 1f, 1.2f, 105f),
                ),
            defaultHeightRange = HeightRange(1.0f, 2.2f),
        ),
        // ==========================================
        // SONNENSEGEL - 5 METER KLASSE
        // ==========================================
        TentPreset(
            id = "sun_sail_5x5_flat",
            name = "Sonnensegel 5×5 flach",
            shape = TentShapeType.POLYGON,
            widthMeters = 5f,
            heightMeters = 5f,
            polygonPoints = listOf(Vec2(-2.5f, -2.5f), Vec2(2.5f, -2.5f), Vec2(2.5f, 2.5f), Vec2(-2.5f, 2.5f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(-2.5f, -2.5f, 2.0f, 210f),
                    RopeAnchor(-2.5f, -2.5f, 2.0f, 240f),
                    RopeAnchor(2.5f, -2.5f, 2.0f, 300f),
                    RopeAnchor(2.5f, -2.5f, 2.0f, 330f),
                    RopeAnchor(2.5f, 2.5f, 2.0f, 30f),
                    RopeAnchor(2.5f, 2.5f, 2.0f, 60f),
                    RopeAnchor(-2.5f, 2.5f, 2.0f, 120f),
                    RopeAnchor(-2.5f, 2.5f, 2.0f, 150f),
                    RopeAnchor(0f, -2.5f, 1.5f, 255f),
                    RopeAnchor(0f, -2.5f, 1.5f, 285f),
                    RopeAnchor(2.5f, 0f, 1.5f, 345f),
                    RopeAnchor(2.5f, 0f, 1.5f, 15f),
                    RopeAnchor(0f, 2.5f, 1.5f, 75f),
                    RopeAnchor(0f, 2.5f, 1.5f, 105f),
                    RopeAnchor(-2.5f, 0f, 1.5f, 165f),
                    RopeAnchor(-2.5f, 0f, 1.5f, 195f),
                ),
            defaultHeightRange = HeightRange(2.0f, 2.5f),
        ),
        TentPreset(
            id = "sun_sail_5x5_diamond",
            name = "Sonnensegel 5×5 als Raute",
            shape = TentShapeType.POLYGON,
            widthMeters = 7.1f,
            heightMeters = 7.1f,
            polygonPoints = listOf(Vec2(0f, -3.55f), Vec2(3.55f, 0f), Vec2(0f, 3.55f), Vec2(-3.55f, 0f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(0f, -3.55f, 1.5f, 255f),
                    RopeAnchor(0f, -3.55f, 1.5f, 285f),
                    RopeAnchor(3.55f, 0f, 1.5f, 345f),
                    RopeAnchor(3.55f, 0f, 1.5f, 15f),
                    RopeAnchor(0f, 3.55f, 1.5f, 75f),
                    RopeAnchor(0f, 3.55f, 1.5f, 105f),
                    RopeAnchor(-3.55f, 0f, 1.5f, 165f),
                    RopeAnchor(-3.55f, 0f, 1.5f, 195f),
                    RopeAnchor(1.77f, -1.77f, 1.5f, 300f),
                    RopeAnchor(1.77f, -1.77f, 1.5f, 330f),
                    RopeAnchor(1.77f, 1.77f, 1.5f, 30f),
                    RopeAnchor(1.77f, 1.77f, 1.5f, 60f),
                    RopeAnchor(-1.77f, 1.77f, 1.5f, 120f),
                    RopeAnchor(-1.77f, 1.77f, 1.5f, 150f),
                    RopeAnchor(-1.77f, -1.77f, 1.5f, 210f),
                    RopeAnchor(-1.77f, -1.77f, 1.5f, 240f),
                ),
            defaultHeightRange = HeightRange(0.5f, 3.2f),
        ),
        TentPreset(
            id = "sun_sail_5x3_flat",
            name = "Sonnensegel 3×5 flach",
            shape = TentShapeType.POLYGON,
            widthMeters = 5f,
            heightMeters = 3f,
            polygonPoints = listOf(Vec2(-2.5f, -1.5f), Vec2(2.5f, -1.5f), Vec2(2.5f, 1.5f), Vec2(-2.5f, 1.5f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(-2.5f, -1.5f, 1.8f, 210f),
                    RopeAnchor(-2.5f, -1.5f, 1.8f, 240f),
                    RopeAnchor(2.5f, -1.5f, 1.8f, 300f),
                    RopeAnchor(2.5f, -1.5f, 1.8f, 330f),
                    RopeAnchor(2.5f, 1.5f, 1.8f, 30f),
                    RopeAnchor(2.5f, 1.5f, 1.8f, 60f),
                    RopeAnchor(-2.5f, 1.5f, 1.8f, 120f),
                    RopeAnchor(-2.5f, 1.5f, 1.8f, 150f),
                    RopeAnchor(0f, -1.5f, 1.5f, 255f),
                    RopeAnchor(0f, -1.5f, 1.5f, 285f),
                    RopeAnchor(0f, 1.5f, 1.5f, 75f),
                    RopeAnchor(0f, 1.5f, 1.5f, 105f),
                ),
            defaultHeightRange = HeightRange(1.9f, 2.3f),
        ),
        // ==========================================
        // SONNENSEGEL - 4 METER KLASSE
        // ==========================================
        TentPreset(
            id = "sun_sail_4x6",
            name = "Sonnensegel 4×6 flach",
            shape = TentShapeType.POLYGON,
            widthMeters = 6f,
            heightMeters = 4f,
            polygonPoints = listOf(Vec2(-3f, -2f), Vec2(3f, -2f), Vec2(3f, 2f), Vec2(-3f, 2f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(-3f, -2f, 2.0f, 210f),
                    RopeAnchor(-3f, -2f, 2.0f, 240f),
                    RopeAnchor(3f, -2f, 2.0f, 300f),
                    RopeAnchor(3f, -2f, 2.0f, 330f),
                    RopeAnchor(3f, 2f, 2.0f, 30f),
                    RopeAnchor(3f, 2f, 2.0f, 60f),
                    RopeAnchor(-3f, 2f, 2.0f, 120f),
                    RopeAnchor(-3f, 2f, 2.0f, 150f),
                    RopeAnchor(0f, -2f, 1.5f, 255f),
                    RopeAnchor(0f, -2f, 1.5f, 285f),
                    RopeAnchor(0f, 2f, 1.5f, 75f),
                    RopeAnchor(0f, 2f, 1.5f, 105f),
                ),
            defaultHeightRange = HeightRange(1.9f, 3.4f),
        ),
        TentPreset(
            id = "sun_sail_4x4_flat",
            name = "Sonnensegel 4×4 flach",
            shape = TentShapeType.POLYGON,
            widthMeters = 4f,
            heightMeters = 4f,
            polygonPoints = listOf(Vec2(-2f, -2f), Vec2(2f, -2f), Vec2(2f, 2f), Vec2(-2f, 2f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(-2f, -2f, 1.8f, 210f),
                    RopeAnchor(-2f, -2f, 1.8f, 240f),
                    RopeAnchor(2f, -2f, 1.8f, 300f),
                    RopeAnchor(2f, -2f, 1.8f, 330f),
                    RopeAnchor(2f, 2f, 1.8f, 30f),
                    RopeAnchor(2f, 2f, 1.8f, 60f),
                    RopeAnchor(-2f, 2f, 1.8f, 120f),
                    RopeAnchor(-2f, 2f, 1.8f, 150f),
                ),
            defaultHeightRange = HeightRange(1.9f, 2.3f),
        ),
        TentPreset(
            id = "sun_sail_4x4_diamond",
            name = "Sonnensegel 4×4 als Raute",
            shape = TentShapeType.POLYGON,
            widthMeters = 5.6f,
            heightMeters = 5.6f,
            polygonPoints = listOf(Vec2(0f, -2.8f), Vec2(2.8f, 0f), Vec2(0f, 2.8f), Vec2(-2.8f, 0f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(0f, -2.8f, 1.5f, 255f),
                    RopeAnchor(0f, -2.8f, 1.5f, 285f),
                    RopeAnchor(2.8f, 0f, 1.5f, 345f),
                    RopeAnchor(2.8f, 0f, 1.5f, 15f),
                    RopeAnchor(0f, 2.8f, 1.5f, 75f),
                    RopeAnchor(0f, 2.8f, 1.5f, 105f),
                    RopeAnchor(-2.8f, 0f, 1.5f, 165f),
                    RopeAnchor(-2.8f, 0f, 1.5f, 195f),
                ),
            defaultHeightRange = HeightRange(0.5f, 3.0f),
        ),
        // ==========================================
        // SONNENSEGEL - 3 METER KLASSE
        // ==========================================
        TentPreset(
            id = "sun_sail_3x3_flat",
            name = "Sonnensegel 3×3 flach",
            shape = TentShapeType.POLYGON,
            widthMeters = 3f,
            heightMeters = 3f,
            polygonPoints = listOf(Vec2(-1.5f, -1.5f), Vec2(1.5f, -1.5f), Vec2(1.5f, 1.5f), Vec2(-1.5f, 1.5f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(-1.5f, -1.5f, 1.5f, 210f),
                    RopeAnchor(-1.5f, -1.5f, 1.5f, 240f),
                    RopeAnchor(1.5f, -1.5f, 1.5f, 300f),
                    RopeAnchor(1.5f, -1.5f, 1.5f, 330f),
                    RopeAnchor(1.5f, 1.5f, 1.5f, 30f),
                    RopeAnchor(1.5f, 1.5f, 1.5f, 60f),
                    RopeAnchor(-1.5f, 1.5f, 1.5f, 120f),
                    RopeAnchor(-1.5f, 1.5f, 1.5f, 150f),
                ),
            defaultHeightRange = HeightRange(1.8f, 2.1f),
        ),
        TentPreset(
            id = "sun_sail_3x3_diamond",
            name = "Sonnensegel 3×3 als Raute",
            shape = TentShapeType.POLYGON,
            widthMeters = 4.2f,
            heightMeters = 4.2f,
            polygonPoints = listOf(Vec2(0f, -2.1f), Vec2(2.1f, 0f), Vec2(0f, 2.1f), Vec2(-2.1f, 0f)),
            ropeAnchors =
                listOf(
                    RopeAnchor(0f, -2.1f, 1.2f, 255f),
                    RopeAnchor(0f, -2.1f, 1.2f, 285f),
                    RopeAnchor(2.1f, 0f, 1.2f, 345f),
                    RopeAnchor(2.1f, 0f, 1.2f, 15f),
                    RopeAnchor(0f, 2.1f, 1.2f, 75f),
                    RopeAnchor(0f, 2.1f, 1.2f, 105f),
                    RopeAnchor(-2.1f, 0f, 1.2f, 165f),
                    RopeAnchor(-2.1f, 0f, 1.2f, 195f),
                ),
            defaultHeightRange = HeightRange(0.5f, 2.5f),
        ),
        TentPreset(
            id = "sun_sail_3x3_lean_to",
            name = "Sonnensegel 3×3 als Schrägdach",
            shape = TentShapeType.POLYGON,
            widthMeters = 3f,
            heightMeters = 2.5f,
            polygonPoints = listOf(Vec2(-1.5f, -1.25f), Vec2(1.5f, -1.25f), Vec2(1.5f, 1.25f), Vec2(-1.5f, 1.25f)),
            ropeAnchors =
                listOf(
                    // Vorne aufgestellt (V-Abspannung für die Masten)
                    RopeAnchor(-1.5f, -1.25f, 1.5f, 210f),
                    RopeAnchor(-1.5f, -1.25f, 1.5f, 240f),
                    RopeAnchor(1.5f, -1.25f, 1.5f, 300f),
                    RopeAnchor(1.5f, -1.25f, 1.5f, 330f),
                    // Hinten direkt am Boden angenagelt (Einzelhering pro Ecke reicht)
                    RopeAnchor(1.5f, 1.25f, 0.2f, 45f),
                    RopeAnchor(-1.5f, 1.25f, 0.2f, 135f),
                ),
            defaultHeightRange = HeightRange(0f, 2.0f),
        ),
    ).plus(medievalTents() + marketTents()).map { preset ->
        if (preset.polygonPoints.isNotEmpty()) {
            preset
        } else {
            val generated =
                GeometryHelper.generatePoints(
                    shape = preset.shape,
                    widthMeters = preset.widthMeters,
                    depthMeters = preset.heightMeters,
                )
            if (generated.isEmpty()) preset else preset.copy(polygonPoints = generated)
        }
    }
