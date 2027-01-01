package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.Camper
import de.voculupo.historicalcamplayout.ClothColor
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.defaultPresets
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CampPartsTest {
    private val own = defaultPresets().first().copy(id = "custom_1", name = "Eigenes", userModified = true)
    private val presets = defaultPresets() + own
    private val camp =
        PlannerProject(
            id = "a",
            name = "Markt",
            startDate = LocalDate(2027, 5, 1),
            assets = listOf(tent("t1"), tent("t2"), tent("t3")),
            campers = listOf(Camper("p", "Erika")),
        )
    private val base = camp.toParts(presets)

    private fun tent(
        id: String,
        x: Float = 1f,
    ) = PlacedAsset(id, own.id, position = Vec2(x, 2f))

    private fun PlannerProject.change(
        id: String,
        change: PlacedAsset.() -> PlacedAsset,
    ) = copy(assets = assets.map { if (it.id == id) it.change() else it })

    /** What both see after [theirs] reached the group first and [mine] after it. */
    private fun merge(
        mine: PlannerProject,
        theirs: PlannerProject,
    ): PlannerProject {
        val remote = base.with(changesSince(base, theirs, presets))
        return remote.with(changesSince(base, mine, presets).onTopOf(remote).changes).toProject(camp)
    }

    @Test
    fun theCampComesBackAsItWas() = assertEquals(camp.copy(customPresets = listOf(own)), base.toProject(camp))

    @Test
    fun whatIsLeftOfARemovedPartIsLeftOut() {
        val removed = base.with(listOf(PartChange.Remove("tent:t1"), PartChange.Remove("person:p")))
        // A change that reached the server just after the removal.
        val leftovers = mapOf("tent:t1" to mapOf("label" to "\"Küche\""), "person:p" to mapOf("name" to "\"Erika\""))
        assertEquals(removed, (removed + leftovers).whole())
        assertEquals(base, base.whole())
    }

    @Test
    fun theZoomStaysOnTheDevice() = assertTrue(changesSince(base, camp.copy(pixelsPerMeter = 9f), presets).isEmpty())

    @Test
    fun peopleChangeOneByOne() {
        val erika = camp.campers.single()
        val merged =
            merge(
                camp.copy(campers = listOf(erika.copy(nights = setOf(0), moves = mapOf(0 to null)))),
                camp.copy(campers = listOf(erika.copy(tentId = "t1"), Camper("q", "Max", guest = true))),
            )
        val both = erika.copy(nights = setOf(0), moves = mapOf(0 to null), tentId = "t1")
        assertEquals(listOf(both, Camper("q", "Max", guest = true)), merged.campers)
    }

    @Test
    fun onlyTheChangedFieldIsSent() {
        val changes = changesSince(base, camp.change("t2") { copy(color = ClothColor.RED) }, presets)
        assertEquals(listOf<PartChange>(PartChange.Change("tent:t2", mapOf("color" to "\"RED\""))), changes)
    }

    @Test
    fun aValueThatGoesBackToItsDefaultIsAChange() {
        val red = camp.change("t1") { copy(color = ClothColor.RED) }.toParts(presets)
        assertEquals(1, changesSince(red, camp, presets).size)
        assertEquals(1, changesSince(base, camp.copy(startDate = null), presets).size)
    }

    @Test
    fun differentFieldsOfOneTentBothCount() {
        val merged = merge(camp.change("t1") { copy(position = Vec2(8f, 8f)) }, camp.change("t1") { copy(color = ClothColor.BLUE) })
        assertEquals(Vec2(8f, 8f) to ClothColor.BLUE, merged.assets.first().let { it.position to it.color })
    }

    @Test
    fun theSameFieldTakesTheLaterChange() {
        val merged = merge(camp.change("t1") { copy(color = ClothColor.RED) }, camp.change("t1") { copy(color = ClothColor.BLUE) })
        assertEquals(ClothColor.RED, merged.assets.first().color)
    }

    @Test
    fun aRemovalWinsOverAMove() {
        val moved = changesSince(base, camp.change("t1") { copy(position = Vec2(5f, 5f)) }, presets)
        val remote = base.with(changesSince(base, camp.copy(assets = camp.assets.drop(1)), presets))
        assertEquals(Rebased(emptyList(), lostToRemoval = true), moved.onTopOf(remote))
    }

    @Test
    fun tentsAddedOnBothSidesStayBothAndKeepTheirOrder() {
        val merged = merge(camp.copy(assets = camp.assets.drop(1) + tent("m")), camp.copy(assets = camp.assets + tent("o")))
        assertEquals(listOf("t2", "t3", "m", "o"), merged.assets.map { it.id })
    }

    @Test
    fun whatTheOtherSideAlreadyHasIsNotSentAgain() {
        val mine = camp.copy(assets = camp.assets.drop(1) + tent("m"), name = "Neu")
        val changes = changesSince(base, mine, presets)
        assertEquals(emptyList(), changes.onTopOf(base.with(changes)).changes)
        assertEquals(emptyList(), changesSince(base.with(changes), mine, presets))
    }

    @Test
    fun whatANewerVersionWroteIsLeftAlone() {
        val newer =
            base + ("tent:t1" to base.getValue("tent:t1") + ("smoke" to "3")) +
                ("tent:x" to mapOf("position" to "\"new\"")) + ("fence:1" to mapOf("a" to "1")) +
                (CAMP_PART to base.getValue(CAMP_PART) + ("spacing" to "7") + ("weather" to "1"))
        val seen = newer.toProject(camp)
        assertEquals(camp.assets, seen.assets)
        assertEquals("Markt", seen.name)
        assertEquals(emptyList(), changesSince(newer, seen, presets).filter { it.id != CAMP_PART })
    }

    @Test
    fun aSiteWithoutAreaIsMadeUsable() {
        val broken = base + (CAMP_PART to base.getValue(CAMP_PART) + ("parcel" to """{"widthMeters":0,"heightMeters":-3}"""))
        assertTrue(broken.toProject(camp).parcel.widthMeters > 0f)
    }
}
