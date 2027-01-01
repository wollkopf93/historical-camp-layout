package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The fixed group and the guests over several camps, and what happens to them when camps and plans change. */
class CampersTest {
    private val storage = InMemoryStorage()

    private fun camp(
        id: String,
        month: Int,
    ) = PlannerProject(
        id = id,
        name = id,
        startDate = LocalDate(2027, month, 6),
        endDate = LocalDate(2027, month, 9),
        assets = listOf(PlacedAsset("t1", "round_4", position = Vec2(5f, 5f)), PlacedAsset("t2", "saxon_3x5", position = Vec2(12f, 5f))),
    )

    private fun device(vararg camps: PlannerProject = arrayOf(camp("may", 5), camp("june", 6))): PlannerViewModel {
        camps.forEach(storage::saveProject)
        return PlannerViewModel(storage).apply { this.camps.open(camps.first().id) }
    }

    private val PlannerViewModel.state get() = uiState.value
    private val PlannerViewModel.people get() = state.project.campers

    private fun PlannerViewModel.person(name: String) = people.first { it.name == name }

    private fun PlannerViewModel.saved(id: String) = also { it.camps.saveOpen() }.let { storage.camps.getValue(id) }

    @Test
    fun aNewCampHasTheGroupButNoGuests() {
        val vm = device()
        vm.campers.addMember("Julian")
        vm.campers.addGuest("Ole")
        vm.camps.saveDetails(PlannerProject(id = "", name = "July"))
        assertEquals(listOf("Julian"), vm.people.map { it.name })
        assertNull(vm.people.single().nights)
    }

    @Test
    fun theGroupSurvivesARestart() {
        device().campers.addMember("Julian")
        assertEquals(listOf("Julian"), PlannerViewModel(storage).state.crew.map { it.name })
    }

    @Test
    fun anEmptyOrTakenNameIsNotAdded() {
        val vm = device()
        assertTrue(vm.campers.addMember(" Julian "))
        assertFalse(vm.campers.addMember("julian"))
        assertFalse(vm.campers.addMember("  "))
        assertNull(vm.campers.addGuest(" "))
        assertEquals(1, vm.state.crew.size)
    }

    @Test
    fun everybodyNewComesForAllNights() {
        val vm = device()
        vm.campers.add("Ole", guest = true)
        vm.campers.add("Julian", guest = false)
        assertEquals(listOf(listOf(0, 1, 2), listOf(0, 1, 2)), vm.people.map { CampPeople.nightsOf(it, vm.state.project) })
        assertEquals(listOf(true, false), vm.people.map { it.guest })
    }

    @Test
    fun aGuestOfAnEarlierCampIsTheSamePerson_andCanJoinTheGroup() {
        val vm = device()
        val ole = vm.campers.addGuest("Ole")!!
        vm.camps.open("june")
        assertEquals(ole, vm.campers.addGuest("ole"))
        vm.campers.admit(ole, "Ole")
        assertEquals(listOf(CrewMember(ole, "Ole")), vm.state.crew)
        assertFalse(
            vm
                .saved("may")
                .campers
                .single()
                .guest,
        )
        assertFalse(vm.person("Ole").guest)
        vm.campers.dismiss(ole)
        assertTrue(vm.state.crew.isEmpty())
        assertTrue(
            vm
                .saved("may")
                .campers
                .single()
                .guest,
        )
    }

    @Test
    fun aNewNameReachesTheGroupAndAllCamps() {
        val vm = device()
        val id = vm.campers.add("Jule", guest = false)!!
        vm.camps.open("june")
        vm.campers.setNights(id, setOf(1))
        "Julian".indices.forEach { vm.campers.renameLive(id, "Julian".take(it + 1)) }
        vm.campers.finishRename(id, "Jule")
        assertEquals(
            "Julian",
            vm.state.crew
                .single()
                .name,
        )
        assertEquals(
            listOf("Julian", "Julian"),
            listOf("may", "june").map {
                vm
                    .saved(it)
                    .campers
                    .single()
                    .name
            },
        )
        vm.campers.renameLive(id, " ")
        vm.campers.finishRename(id, "Julian")
        assertEquals("Julian", vm.person("Julian").name)
    }

    @Test
    fun aTentForAllNights_andAnotherForOne() {
        val vm = device()
        val id = vm.campers.addGuest("Ole")!!
        vm.campers.setTent(id, "t1")
        vm.campers.setTent(id, 1, "t2")

        fun tents() = (0..2).map { vm.person("Ole").tentOn(it) }
        assertEquals(listOf("t1", "t2", "t1"), tents())
        vm.campers.leaveTent(id, "t1")
        assertEquals(listOf(null, "t2", null), tents())
        vm.campers.moveInto(id, "t1")
        assertEquals(listOf("t1", "t2", "t1"), tents())
        vm.campers.setTent(id, "t2")
        assertEquals(listOf("t2", "t2", "t2"), tents())
        vm.campers.setTent(id, null)
        assertEquals(listOf(null, null, null), tents())
        vm.campers.setTent(id, 0, "t1")
        assertEquals(listOf("t1", null, null), tents())
        vm.campers.setTent(id, 1, "t2")
        assertEquals(listOf("t1", "t2", null), tents())
    }

    @Test
    fun nightsAreTickedOneByOne_andUndoBringsThemBack() {
        val vm = device()
        val id = vm.campers.addGuest("Ole")!!
        vm.campers.toggleNight(id, 1)
        assertEquals(setOf(0, 2), vm.person("Ole").nights)
        vm.campers.toggleNight(id, 1)
        assertNull(vm.person("Ole").nights)
        vm.undo()
        assertEquals(setOf(0, 2), vm.person("Ole").nights)
    }

    @Test
    fun theYearTableChangesAnyCamp_alsoOneAGuestWasNotAt() {
        val vm = device()
        vm.campers.addMember("Julian")
        val julian =
            vm.state.crew
                .single()
                .id
        val ole = vm.campers.addGuest("Ole")!!
        vm.campers.setNightsAt("june", julian, setOf(0, 1, 2))
        vm.campers.setNightsAt("june", ole, setOf(1))
        val june = vm.saved("june").campers.associateBy { it.name }
        assertNull(june.getValue("Julian").nights)
        assertEquals(setOf(1), june.getValue("Ole").nights)
        assertTrue(june.getValue("Ole").guest)
        vm.campers.setNightsAt("may", ole, emptySet())
        assertFalse(vm.person("Ole").comes)
    }

    @Test
    fun aCopyForNextYearTakesTheGroupInItsTents_butNoGuests() {
        val vm = device()
        val julian = vm.campers.add("Julian", guest = false)!!
        vm.campers.setTent(julian, "t1")
        vm.campers.setNights(julian, setOf(0))
        vm.campers.addGuest("Ole")
        vm.camps.saveOpen()
        vm.camps.duplicate("may", "again")
        val copy = storage.camps.values.first { it.name == "may again" }
        assertEquals(listOf("Julian" to "t1"), copy.campers.map { it.name to it.tentId })
        assertNull(copy.campers.single().nights)
    }

    /** The tents get new places and maybe new ids; whoever slept in one still does. */
    @Test
    fun theAutoSetupKeepsPeopleInTheirTents() {
        val vm = device()
        val julian = vm.campers.addGuest("Julian")!!
        vm.campers.setTent(julian, "t2")
        vm.autoSetup(
            AutoSetupRequest(
                parcel = Parcel(25f, 20f),
                tentPresetIds = listOf("round_4", "saxon_3x5"),
                sailPresetIds = emptyList(),
                visitorSide = VisitorSide.BOTTOM,
            ),
        )
        val home =
            vm.state.project.assets
                .single { it.id == vm.person("Julian").tentId }
        assertEquals("saxon_3x5", home.presetId)
    }

    @Test
    fun filesCarryNamesOnlyWhenAsked() {
        val vm = device()
        vm.campers.addGuest("Ole")
        vm.camps.exportFile()
        assertFalse("Ole" in storage.exported)
        vm.camps.exportFile(withNames = true)
        assertTrue("Ole" in storage.exported)
    }

    @Test
    fun aFileWithoutNames_leavesThePeopleWhoAreHere() {
        val vm = device()
        vm.campers.addGuest("Ole")
        vm.camps.exportFile()
        vm.placePresetAt("round_4", Vec2(18f, 12f))
        storage.importFrom(storage)
        vm.camps.importFile()
        vm.state.pendingImport?.let { vm.camps.resolveImport(replace = true, copySuffix = "2") }
        assertEquals(listOf("Ole"), vm.people.map { it.name })
    }
}
