package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.AppSettings
import de.voculupo.historicalcamplayout.Contact
import de.voculupo.historicalcamplayout.Notice
import de.voculupo.historicalcamplayout.ProjectStorage
import kotlinx.coroutines.flow.update

/** Who applies for a market with the open camp, and the sheet they send. */
class Applicant internal constructor(
    private val session: CampSession,
    private val storage: ProjectStorage,
) {
    /** The people belong to the camp; the [contact] is the same for all of them. */
    fun keep(
        people: Int?,
        contact: Contact,
    ) {
        if (people != session.state.value.project.people) session.mutateProject { copy(people = people) }
        if (contact == session.state.value.contact) return
        session.state.update { it.copy(contact = contact) }
        storage.changeSettings { copy(contact = contact) }
    }

    fun exportPdf(
        fileName: String,
        pdf: ByteArray,
    ) = storage.exportPdf(fileName, pdf, ::exportFailed)

    fun sharePdf(
        fileName: String,
        pdf: ByteArray,
    ) = storage.sharePdf(fileName, pdf, ::exportFailed)

    private fun exportFailed() = session.state.tell(Notice.EXPORT_FAILED)
}

/** Not worth a message when it fails: the choice still holds until the app closes. */
internal fun ProjectStorage.changeSettings(change: AppSettings.() -> AppSettings) {
    runCatching { saveSettings((loadSettings() ?: AppSettings()).change()) }
}
