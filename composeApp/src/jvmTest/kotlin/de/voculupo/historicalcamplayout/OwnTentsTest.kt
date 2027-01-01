package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tents that belong to somebody: they come with their owners, stay at home with them or are lent. */
class OwnTentsTest {
    private val storage = InMemoryStorage()
    private val julian = CrewMember("j", "Julian")
    private val mara = CrewMember("m", "Mara")
    private val finn = CrewMember("f", "Finn", child = true)
    private val hannes = CrewMember("h", "Hannes")
    private val family = OwnTent("own-1", "saxon_4x6", owners = listOf(julian, mara, finn))
    private val single = OwnTent("own-2", "round_4", owners = listOf(hannes), color = ClothColor.BLUE)

    private fun camp(id: String) =
        PlannerProject(id = id, name = id, startDate = LocalDate(2027, 5, 6), endDate = LocalDate(2027, 5, 9), parcel = Parcel(30f, 25f))

    private fun device(vararg camps: PlannerProject = arrayOf(camp("may"), camp("june"))): PlannerViewModel {
        storage.settings = AppSettings(crew = listOf(julian, mara, finn, hannes), tents = listOf(family, single))
        camps.forEach(storage::saveProject)
        return PlannerViewModel(storage).apply { this.camps.open(camps.first().id) }
    }

    private val PlannerViewModel.project get() = uiState.value.project

    private fun PlannerViewModel.tentOf(id: String) = project.campers.first { it.id == id }.tentId

    private fun PlannerViewModel.standing(tent: OwnTent) = OwnTents.standing(project, tent.id)

    @Test
    fun whoComesBringsTheirTent_andOneUndoTakesBothBack() {
        val vm = device()
        vm.campers.come(listOf(hannes))
        val asset = assertNotNull(vm.standing(single))
        assertEquals(asset.id, vm.tentOf("h"))
        assertEquals(ClothColor.BLUE, asset.color)
        vm.undo()
        assertTrue(vm.project.assets.isEmpty())
        assertTrue(vm.project.campers.isEmpty())
    }

    @Test
    fun aFamilySharesOneTent_calledAfterTheGrownUps() {
        val vm = device()
        vm.campers.come(family.owners)
        val asset = vm.project.assets.single()
        assertEquals(listOf(asset.id), listOf("j", "m", "f").map { vm.tentOf(it) }.distinct())
        assertEquals(mapOf(asset.id to listOf("Julian", "Mara")), CampPeople.ownerNames(vm.project, defaultPresets()))
        assertEquals(3 to 1, CampPeople.headCount(vm.project) to CampPeople.children(vm.project))
    }

    @Test
    fun tentsArePitchedWithoutTouchingEachOther() {
        val vm = device()
        vm.campers.inviteCrew()
        assertEquals(2, vm.project.assets.size)
        assertTrue(
            vm.uiState.value.warnings
                .isEmpty(),
            vm.uiState.value.warnings
                .toString(),
        )
    }

    @Test
    fun onlyTheLastOwnerWhoStaysAtHomeLeavesATentBehind() {
        val vm = device()
        vm.campers.come(family.owners)
        assertTrue(OwnTents.leftBy(vm.project, "j").isEmpty())
        vm.campers.leave("j")
        vm.campers.leave("f")
        assertEquals(listOf(vm.standing(family)), OwnTents.leftBy(vm.project, "m"))
        vm.campers.leave("m", takingTents = true)
        assertNull(vm.standing(family))
    }

    @Test
    fun aLentTentStaysAndKeepsItsName() {
        val vm = device()
        vm.campers.come(listOf(hannes, julian))
        val tent = vm.standing(single)!!
        vm.campers.setTent("j", tent.id)
        vm.campers.leave("h")
        assertTrue(OwnTents.isLent(vm.project, vm.standing(single)!!))
        assertEquals(listOf("Hannes"), CampPeople.ownerNames(vm.project, defaultPresets())[tent.id])
        assertEquals(listOf("Julian"), CampPeople.sleepers(vm.project, tent.id).map { it.name })
    }

    @Test
    fun theTentFirst_withOrWithoutItsOwner() {
        val vm = device()
        vm.campers.putUp(single.id)
        assertTrue(OwnTents.isLent(vm.project, vm.standing(single)!!))
        vm.camps.open("june")
        val id = vm.campers.putUp(single.id, withOwners = true)
        assertEquals(id, vm.tentOf("h"))
        assertEquals(id, vm.campers.putUp(single.id), "there is only one of it")
        assertEquals(1, vm.project.assets.size)
    }

    @Test
    fun aTentThatMovesBetweenPeopleKeepsItsName() {
        val vm = device()
        vm.campers.come(family.owners)
        val tent = vm.tentOf("j")!!
        vm.campers.setTent("j", null)
        vm.campers.setTent("j", tent)
        assertEquals(listOf("Julian", "Mara"), CampPeople.ownerNames(vm.project, defaultPresets())[tent])
    }

    @Test
    fun aNewNameReachesEveryCampAndTheNextOne() {
        val vm = device()
        vm.campers.come(family.owners)
        vm.camps.open("june")
        vm.campers.come(family.owners)
        vm.setSelectedLabel("x")
        vm.setSelection(setOf(vm.standing(family)!!.id))
        vm.setSelectedLabel("Familie Weber")
        vm.campers.keepLooks(vm.standing(family)!!.id)
        vm.campers.changeMember("m", "Marie", child = false)
        assertEquals(
            "Familie Weber",
            storage.camps
                .getValue("may")
                .assets
                .single()
                .label,
        )
        val kept = storage.settings!!.tents.first { it.id == family.id }
        assertEquals("Familie Weber" to listOf("Julian", "Marie"), kept.name to kept.ownerNames)
    }

    @Test
    fun whoWasTakenOutOfTheirTentStaysOut_whenItChanges() {
        val vm = device()
        vm.campers.come(listOf(hannes))
        val tent = vm.tentOf("h")!!
        vm.campers.leaveTent("h", tent)
        vm.campers.setPlaces(tent, 2)
        vm.campers.keepLooks(tent)
        assertNull(vm.tentOf("h"))
        assertEquals(
            2,
            storage.settings!!
                .tents
                .first { it.id == single.id }
                .sleeps,
        )
    }

    @Test
    fun aTentOnThePlanBecomesOneOfTheGroups() {
        val plain = PlacedAsset("t1", "round_4", position = Vec2(8f, 8f))
        val vm = device(camp("may").copy(assets = listOf(plain), campers = listOf(Camper("j", "Julian"))))
        vm.campers.saveTent(vm.campers.newTent("round_4").copy(owners = listOf(julian)), assetId = "t1")
        assertEquals("t1", vm.tentOf("j"))
        assertEquals(3, storage.settings!!.tents.size)
        val own =
            vm.project.assets
                .single()
                .own!!
        vm.campers.removeTent(own.id)
        assertNull(
            vm.project.assets
                .single()
                .own,
        )
        assertEquals(2, storage.settings!!.tents.size)
    }

    @Test
    fun theAutoSetupPitchesThemAndKeepsThem() {
        val vm = device()
        vm.campers.come(listOf(hannes))
        val request =
            AutoSetupRequest(
                parcel = Parcel(30f, 25f),
                tentPresetIds = listOf("saxon_4x6", "round_4"),
                sailPresetIds = emptyList(),
                visitorSide = VisitorSide.BOTTOM,
            )
        vm.autoSetup(request)
        assertEquals(vm.standing(single)!!.id, vm.tentOf("h"))
        // Somebody whose tent was not there yet gets the one of their type.
        val fresh = vm.project.copy(assets = vm.project.assets.map { it.copy(own = null) }, campers = listOf(Camper("j", "Julian")))
        val claimed = OwnTents.claimed(fresh, listOf(family), defaultPresets().associateBy { it.id })
        assertEquals(OwnTents.standing(claimed, family.id)!!.id, claimed.campers.single().tentId)
    }

    @Test
    fun filesWithoutNamesDoNotSayWhoseTheTentsAre() {
        val vm = device()
        vm.campers.saveTent(family.copy(name = "Familie Weber"))
        vm.campers.come(family.owners)
        vm.camps.exportFile()
        assertFalse("Weber" in storage.exported || "Julian" in storage.exported)
        storage.importFrom(storage)
        vm.camps.importFile()
        assertEquals(
            "Familie Weber" to family.id,
            vm.project.assets
                .single()
                .let { it.label to it.own?.id },
        )
        vm.camps.exportSetup(withNames = false)
        assertFalse("Weber" in storage.exported || "Julian" in storage.exported || "Hannes" in storage.exported)
        vm.camps.exportSetup()
        val other = InMemoryStorage()
        other.importFrom(storage)
        val there = PlannerViewModel(other)
        there.camps.importFile()
        assertEquals(
            setOf(family.id, single.id),
            there.uiState.value.ownTents
                .map { it.id }
                .toSet(),
        )
        assertEquals(
            listOf(finn),
            there.uiState.value.crew
                .filter { it.child },
        )
    }

    @Test
    fun somebodyNewIsPutOnTheListsOfPlannedCamps() {
        val vm = device()
        vm.campers.addMember("Ida", child = true, campIds = setOf("may", "june"))
        vm.camps.saveOpen()
        listOf("may", "june").forEach { id ->
            val ida =
                storage.camps
                    .getValue(id)
                    .campers
                    .single()
            assertEquals(listOf("Ida", null, true, false), listOf(ida.name, ida.nights, ida.child, ida.guest))
        }
    }

    @Test
    fun outOfTheGroupMeansGuestEverywhere() {
        val vm = device()
        vm.campers.come(listOf(hannes))
        vm.camps.open("june")
        vm.campers.come(listOf(hannes))
        vm.campers.setGuest("h", true)
        assertTrue(
            storage.camps
                .getValue("may")
                .campers
                .single()
                .guest,
        )
        assertTrue(
            vm.project.campers
                .single()
                .guest,
        )
        assertTrue(
            vm.uiState.value.crew
                .none { it.id == "h" },
        )
    }
}
