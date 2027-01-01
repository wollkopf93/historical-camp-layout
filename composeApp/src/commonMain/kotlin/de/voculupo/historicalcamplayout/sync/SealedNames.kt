package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.decrypted
import de.voculupo.historicalcamplayout.encrypted
import de.voculupo.historicalcamplayout.secureRandomBytes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.io.encoding.Base64

private const val KEY_BYTES = 16
private const val NAME = "name"

/** In front of what is sealed; a plain value is JSON and never starts like this. */
private const val SEALED = "~2."

/** The fields with names in them, and what stands there when they can't be opened. */
private val NAMES_OF_PERSON = mapOf(NAME to "\"?\"")

/** Whose tent it is, and "Familie Weber". */
private val NAMES_OF_TENT = mapOf("own" to "null", "label" to "\"\"")

private val NAMES_OF_OWN_TENT = mapOf("owners" to "[]", NAME to "\"\"")

private fun namesIn(partId: String): Map<String, String> =
    when {
        partId.startsWith(PERSON) || partId.startsWith(MEMBER) -> NAMES_OF_PERSON
        partId.startsWith(OWN_TENT) -> NAMES_OF_OWN_TENT
        partId.startsWith(TENT) -> NAMES_OF_TENT
        else -> emptyMap()
    }

/** Names that couldn't be opened are missing; what this device knew last is better than none. */
internal fun CampParts.withNamesFrom(known: CampParts): CampParts =
    mapValues { (id, part) -> namesIn(id).mapValues { (field, unknown) -> known[id]?.get(field) ?: unknown } + part }

/**
 * Seals the names of the people and tents on their way to the server, and opens them on their way back. Whoever looks at the camps
 * in the server's database sees no names by accident. It doesn't keep them from somebody who runs the server and wants
 * to know: the key of each group is there as well, for all its members ([CampCloud.nameKey]).
 */
internal class SealedCloud(
    private val cloud: CampCloud,
) : CampCloud by cloud {
    private val keys = mutableMapOf<String, ByteArray>()

    private suspend fun keyOf(groupId: String): ByteArray =
        keys.getOrPut(groupId) { Base64.decode(cloud.nameKey(groupId, Base64.encode(secureRandomBytes(KEY_BYTES)))) }

    private suspend fun seal(
        groupId: String,
        partId: String,
        part: Part,
    ): Part {
        val names = namesIn(partId)
        return part.mapValues { (field, value) ->
            if (field !in names || value == names[field]) return@mapValues value
            SEALED + Base64.encode(value.encodeToByteArray().encrypted(keyOf(groupId), boundTo(partId, field)))
        }
    }

    private suspend fun open(
        groupId: String,
        parts: CampParts,
    ): CampParts =
        parts.mapValues { (id, part) ->
            val sealed = part.filter { (field, value) -> field in namesIn(id) && value.startsWith("~") }
            sealed.entries.fold(part) { opened, (field, value) ->
                val bytes = runCatching { Base64.decode(value.removePrefix(SEALED)) }.getOrNull()
                val name = bytes?.decrypted(keyOf(groupId), boundTo(id, field))?.decodeToString()
                if (name == null) opened - field else opened + (field to name)
            }
        }

    /** A sealed value opens only where it was put. */
    private fun boundTo(
        partId: String,
        field: String,
    ) = (if (field == NAME) partId else "$partId/$field").encodeToByteArray()

    override suspend fun addCamp(
        camp: CloudCamp,
        parts: CampParts,
    ) = cloud.addCamp(camp, parts.mapValues { (id, part) -> seal(camp.groupId, id, part) })

    override fun watch(camp: CloudCamp): Flow<CampParts> = cloud.watch(camp).map { open(camp.groupId, it) }

    override suspend fun fetch(camp: CloudCamp): CampParts = open(camp.groupId, cloud.fetch(camp))

    override suspend fun push(
        camp: CloudCamp,
        changes: List<PartChange>,
    ) = cloud.push(
        camp,
        changes.map {
            when (it) {
                is PartChange.Add -> it.copy(part = seal(camp.groupId, it.id, it.part))
                is PartChange.Change -> it.copy(fields = seal(camp.groupId, it.id, it.fields))
                is PartChange.Remove -> it
            }
        },
    )
}
