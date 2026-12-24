package de.voculupo.historicalcamplayout.features.planner.canvas

import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SceneryTest {
    private val parcel = Parcel(30f, 22f)

    @Test
    fun aCampKeepsItsSurroundings() = assertEquals(sceneryFor("camp", parcel), sceneryFor("camp", parcel))

    @Test
    fun everyCampLooksDifferent() = assertEquals(200, (1..200).map { sceneryFor("camp-$it", parcel) }.toSet().size)

    @Test
    fun theNameOfACampDecidesOnTheCastle() {
        listOf(
            "Burgfest 2027",
            "Schloßhof",
            "Ritterturnier Burg Satzvey",
            "Castle Fair",
            "Medieval market at Bodiam Castle",
            "Fort Days",
        ).forEach {
            assertEquals(listOf(SceneryKind.Castle), landmarksFor(it), it)
        }
        listOf("Fest auf der Burgruine", "Camp at the castle ruins", "The Ruined Castle").forEach {
            assertEquals(listOf(SceneryKind.Ruin), landmarksFor(it), it)
        }

        fun share(
            kind: SceneryKind,
            name: String,
        ) = landmarksFor(name).let { all -> all.count { it == kind } / all.size.toFloat() }
        listOf("Ronneburg", "Ronneburger Markt", "Mittelaltermarkt Hamburg", "Newcastle Fair").forEach {
            assertTrue(share(SceneryKind.Castle, it) in 0.5f..0.9f, it)
        }
        listOf("Ritterturnier", "Jousting Weekend", "Knights' Tournament").forEach { assertTrue(share(SceneryKind.Tourney, it) > 0.5f, it) }
        listOf("Lager am Bodensee", "Lakeside Camp").forEach { assertTrue(share(SceneryKind.Pond, it) > 0.5f, it) }
        listOf("Markt im Stadtpark", "Dorffest", "City Park Market", "Village Fair").forEach {
            // Less likely, but there are castles in parks and towns too.
            assertTrue(share(SceneryKind.Castle, it) in 0.1f..<share(SceneryKind.Castle, "Lager 1"), it)
        }
        // Nothing to go by: left to chance.
        listOf("", "Lager 1", "Bürgerfest", "Burger & Met", "Summer camp", "Medieval Fair").forEach {
            assertTrue(landmarksFor(it).toSet().size > 3, it)
        }
        (1..50).forEach { seed ->
            assertTrue(sceneryFor("$seed", parcel, landmarksFor("Burgfest")).items.any { it.kind == SceneryKind.Castle })
        }
    }

    @Test
    fun theMarketIsWhereTheVisitorsComeFrom() =
        VisitorSide.entries.forEach { side ->
            val markets =
                (1..50).map {
                    sceneryFor("$it", parcel, visitorSide = side).items.filter { item ->
                        item.kind == SceneryKind.Stall
                    }
                }
            // A castle right across the road leaves no room for one.
            assertTrue(markets.count { it.isNotEmpty() } > 35, "hardly any market at $side")
            markets.forEach { stalls ->
                stalls.forEach { (_, at) ->
                    val isThere =
                        when (side) {
                            VisitorSide.TOP -> at.y < 0f
                            VisitorSide.RIGHT -> at.x > parcel.widthMeters
                            VisitorSide.BOTTOM -> at.y > parcel.heightMeters
                            VisitorSide.LEFT -> at.x < 0f
                        }
                    assertTrue(isThere, "a stall at $at, but the visitors come from $side")
                }
            }
        }

    @Test
    fun nothingStandsOnTheSite() =
        (1..100).forEach { seed ->
            listOf(parcel, Parcel(4f, 4f), Parcel(120f, 60f)).forEach { site ->
                sceneryFor("$seed", site).items.forEach { item ->
                    val clear =
                        maxOf(-item.at.x, item.at.x - site.widthMeters, -item.at.y, item.at.y - site.heightMeters)
                    assertTrue(clear > 0f, "$item stands on $site")
                }
            }
        }

    @Test
    fun outerWallsKeepOffTheSite() =
        (1..100).forEach { seed ->
            listOf(parcel, Parcel(4f, 4f), Parcel(120f, 60f)).forEach { site ->
                val walls = sceneryFor("$seed", site).outworks ?: return@forEach
                val corners = listOf(0f, 0.25f, 0.5f, 0.75f, 1f).flatMap { x -> listOf(0f, 0.5f, 1f).map { y -> x to y } }
                corners.forEach { (x, y) ->
                    val at = Vec2(site.widthMeters * x, site.heightMeters * y)
                    assertTrue(walls.distanceTo(at) > 3f, "a wall runs through $site for $seed")
                }
            }
        }

    @Test
    fun everyRoadThroughAnOuterWallHasAGate() {
        val withRoads = (1..100).mapNotNull { sceneryFor("$it", parcel).outworks }.filter { it.gates.isNotEmpty() }
        assertTrue(withRoads.isNotEmpty())
        (1..100).map { sceneryFor("$it", parcel) }.forEach { scenery ->
            val walls = scenery.outworks?.walls.orEmpty()
            val gates = scenery.outworks?.gates.orEmpty()
            scenery.roads.flatten().filter { it.y !in -20f..42f || it.x !in -20f..50f }.forEach { p ->
                val blocked =
                    walls.any { wall ->
                        GeometryEngine.distance(wall.first, p) < 0.5f ||
                            GeometryEngine.distance(wall.second, p) < 0.5f
                    }
                assertTrue(!blocked || gates.any { GeometryEngine.distance(it.at, p) < 12f }, "a road ends at a wall")
            }
        }
    }
}
