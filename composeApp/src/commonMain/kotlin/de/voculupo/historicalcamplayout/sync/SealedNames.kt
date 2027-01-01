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

private const val UNKNOWN = "\"?\""

/** Names that couldn't be opened are missing; what this device knew last is better than none. */
internal fun CampParts.withNamesFrom(known: CampParts): CampParts =
    mapValues { (id, part) ->
        if (!id.startsWith(PERSON) || NAME in part) part else part + (NAME to (known[id]?.get(NAME) ?: UNKNOWN))
    }

/**
 * Seals the names of the people on their way to the server, and opens them on their way back. Whoever looks at the camps
 * in the server's database sees no names by accident. It doesn't keep them from somebody who runs the server and wants
 * to know: the key of each group is there as well, for all its members ([CampCloud.nameKey]).
 */
internal class SealedCloud(
    private val cloud: CampCloud,
) : CampCloud by cloud {
    private val keys = mutableMapOf<String, ByteArray>()

    private suspend fun keyOf(groupId: String): ByteArray =
        keys.getOrPut(groupId) { Base64.decode(cloud.nameKey(groupId, Base64.encode(secureRandomBytes(KEY_BYTES)))) }

    private fun hasName(
        partId: String,
        part: Part,
    ) = partId.startsWith(PERSON) && NAME in part

    private suspend fun seal(
        groupId: String,
        partId: String,
        part: Part,
    ): Part {
        if (!hasName(partId, part)) return part
        val sealed = part.getValue(NAME).encodeToByteArray().encrypted(keyOf(groupId), partId.encodeToByteArray())
        return part + (NAME to SEALED + Base64.encode(sealed))
    }

    private suspend fun open(
        groupId: String,
        parts: CampParts,
    ): CampParts =
        parts.mapValues { (id, part) ->
            if (!hasName(id, part) || !part.getValue(NAME).startsWith("~")) return@mapValues part
            val sealed = runCatching { Base64.decode(part.getValue(NAME).removePrefix(SEALED)) }.getOrNull()
            val name = sealed?.decrypted(keyOf(groupId), id.encodeToByteArray())?.decodeToString()
            if (name == null) part - NAME else part + (NAME to name)
        }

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
