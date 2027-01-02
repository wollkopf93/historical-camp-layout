package de.voculupo.historicalcamplayout

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.sync.CampCloud
import de.voculupo.historicalcamplayout.sync.CloudAccount
import de.voculupo.historicalcamplayout.sync.FakeCloud
import de.voculupo.historicalcamplayout.sync.FakeServer
import de.voculupo.historicalcamplayout.sync.GroupRole
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.camp_more
import lagerplaner.composeapp.generated.resources.sync_done
import lagerplaner.composeapp.generated.resources.sync_share
import lagerplaner.composeapp.generated.resources.sync_share_confirm
import lagerplaner.composeapp.generated.resources.sync_short
import org.jetbrains.compose.resources.getString

/** Made-up people for the screenshots; one of [households] for each tent, like "Julian,Mara,Finn*" with a star for children. */
internal fun PlannerProject.withHouseholds(households: List<String>): PlannerProject {
    val tents = CampPeople.tents(this, defaultPresets()).map { (_, asset, _) -> asset.id }
    val campers =
        households.zip(tents).flatMap { (household, tent) ->
            household.split(",").mapIndexed { i, name ->
                val plain = name.trim('*')
                Camper(plain.lowercase(), plain, tentId = tent, tentSince = i + 1, child = name != plain)
            }
        }
    return copy(campers = campers, people = null)
}

/** The grown-ups of the first two [households] in a group; the first of them leads it and holds the phone. */
internal fun sampleGroup(
    name: String,
    households: List<String>,
): CampCloud {
    val people =
        households
            .take(2)
            .flatMap { it.split(",") }
            .filterNot { '*' in it }
            .map { CloudAccount(it.lowercase(), it) }
    val server = FakeServer()
    val lead = FakeCloud(server, people.first())
    runBlocking {
        val code = lead.invite(lead.createGroup(name))
        people.drop(1).forEach { FakeCloud(server, it).join(code) }
        val group =
            server.data.value.groups
                .single()
        people.drop(1).dropLast(1).forEach { lead.setRole(group, it.id, GroupRole.PLANNER) }
    }
    return lead
}

/** Without a mouse, which would leave a row lit up in the picture. */
private fun SemanticsNodeInteraction.press() = performSemanticsAction(SemanticsActions.OnClick)

/** From the camp overview: shares the camps in May with the only group and opens it. */
@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.openSharedGroup(
    planner: PlannerViewModel,
    group: String,
    settle: () -> Unit,
) {
    val texts =
        runBlocking {
            listOf(Res.string.sync_share, Res.string.sync_share_confirm, Res.string.sync_done, Res.string.sync_short).map { getString(it) }
        }
    planner.uiState.value.camps.filter { it.startDate!! < LocalDate(2027, 6, 1) }.sortedBy { it.startDate }.forEach { camp ->
        onNodeWithContentDescription(runBlocking { getString(Res.string.camp_more, camp.name) }).press()
        settle()
        texts.dropLast(1).forEach {
            onNode(hasText(it) and hasClickAction()).press()
            settle()
        }
    }
    onNode(hasText(texts.last()) and hasClickAction()).press()
    settle()
    // A camp behind the dialog names the group as well.
    onNode(hasText(group) and hasClickAction()).performScrollTo().press()
}
