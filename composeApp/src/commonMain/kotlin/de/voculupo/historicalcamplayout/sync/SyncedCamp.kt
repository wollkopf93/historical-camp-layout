package de.voculupo.historicalcamplayout.sync

/**
 * Ties a camp on this device to one of a group. [base] is what the server had when this device last heard of it:
 * whatever the camp has beyond that is the user's own change and still has to be sent, also after a restart.
 */
data class SyncedCamp(
    val campId: String,
    val groupId: String,
    val cloudId: String,
    val role: GroupRole,
    /** The [CloudCamp.rev] that [base] is from, or one of the two below. */
    val rev: Long,
    val base: Map<String, Map<String, String>>,
) {
    companion object {
        /** Shared from here and not yet seen in the group's list. */
        const val NEW = -2L

        /** [base] may be older than what the group has. */
        const val OUTDATED = -1L
    }
}
