package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.decrypted
import de.voculupo.historicalcamplayout.encrypted
import de.voculupo.historicalcamplayout.features.planner.state.changeSettings
import de.voculupo.historicalcamplayout.secureRandomBytes
import de.voculupo.historicalcamplayout.sha256
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlin.io.encoding.Base64

private const val KEY_BYTES = 16

/** 32 letters and digits, without those that look alike. */
private const val LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
private const val BITS = 5

/** What a device without the key shows instead of a name. */
internal const val LOCKED_NAME = "•••"
private const val LOCKED = "\"$LOCKED_NAME\""
private const val NAME = "name"

/** In front of what is sealed; a plain value is JSON and never starts like this. */
private const val SEALED = "~1"

/** What the names of a group's people are sealed with. The server only ever gets the [id]. */
internal class NameKey(
    private val bytes: ByteArray,
) {
    /** Says which key it is, and nothing about the key itself. */
    val id: String = ("Lagerplaner names".encodeToByteArray() + bytes).sha256().take(8).toHex()

    /** To pass on, also by typing it. */
    val text: String
        get() {
            val bits = bytes.toList().joinToString("") { it.toUByte().toString(2).padStart(8, '0') }
            return bits
                .chunked(BITS)
                .joinToString("") { LETTERS[it.padEnd(BITS, '0').toInt(2)].toString() }
                .chunked(5)
                .joinToString("-")
        }

    fun seal(
        value: String,
        partId: String,
    ): String = "$SEALED.$id.${Base64.encode(value.encodeToByteArray().encrypted(bytes, partId.encodeToByteArray()))}"

    /** Null when it was sealed with another key or for another part. */
    fun open(
        sealed: String,
        partId: String,
    ): String? =
        runCatching { Base64.decode(sealed.substringAfterLast('.')) }
            .getOrNull()
            ?.decrypted(bytes, partId.encodeToByteArray())
            ?.decodeToString()

    companion object {
        fun random() = NameKey(secureRandomBytes(KEY_BYTES))

        fun parse(text: String): NameKey? {
            val bits =
                text.uppercase().filter { it in LETTERS }.toList().joinToString(
                    "",
                ) { LETTERS.indexOf(it).toString(2).padStart(BITS, '0') }
            if (bits.length != (KEY_BYTES * 8 + BITS - 1) / BITS * BITS) return null
            return NameKey(
                bits
                    .chunked(8)
                    .take(KEY_BYTES)
                    .map { it.toInt(2).toByte() }
                    .toByteArray(),
            )
        }

        private fun List<Byte>.toHex() = joinToString("") { it.toUByte().toString(16).padStart(2, '0') }
    }
}

/**
 * The keys this device knows. They stay on it; people pass them on themselves. A group keeps its key when somebody is
 * taken out: what protects later names from them is that the server gives them nothing any more.
 */
internal class Keyring(
    private val storage: ProjectStorage,
) {
    private val _keys =
        MutableStateFlow(
            storage
                .loadSettings()
                ?.nameKeys
                .orEmpty()
                .mapNotNull(NameKey::parse)
                .associateBy { it.id },
        )
    val keys: StateFlow<Map<String, NameKey>> = _keys.asStateFlow()

    fun add(key: NameKey) {
        if (key.id in _keys.value) return
        storage.changeSettings { copy(nameKeys = nameKeys + key.text) }
        // Without the key nobody could ever read what it sealed.
        if (key.text !in storage.loadSettings()?.nameKeys.orEmpty()) throw CloudException(CloudProblem.OTHER)
        _keys.value += key.id to key
    }
}

private fun isPerson(partId: String) = partId.startsWith(PERSON)

/** What a device without the key may send: nobody new, and no names. */
internal fun List<PartChange>.withoutNames(): List<PartChange> =
    mapNotNull { change ->
        when {
            !isPerson(change.id) -> change
            change is PartChange.Add -> null
            change is PartChange.Change -> (change.fields - NAME).ifEmpty { null }?.let { change.copy(fields = it) }
            else -> change
        }
    }

internal fun PlannerProject.hasLockedNames() = campers.any { it.name == LOCKED_NAME }

/** Seals the names of the people on their way to the server, and opens them on their way back. */
internal class SealedCloud(
    private val cloud: CampCloud,
    private val keyring: Keyring,
) : CampCloud by cloud {
    /** The key each group uses now. */
    private val keyIds = mutableMapOf<String, String?>()

    override fun groups(): Flow<List<CloudGroup>> = cloud.groups().onEach { groups -> groups.forEach { keyIds[it.id] = it.keyId } }

    fun keyOf(groupId: String): NameKey? = keyIds[groupId]?.let { keyring.keys.value[it] }

    private fun seal(
        groupId: String,
        partId: String,
        part: Part,
    ): Part {
        val name = part[NAME]?.takeIf { isPerson(partId) } ?: return part
        val key = keyOf(groupId) ?: throw CloudException(CloudProblem.LOCKED)
        return part + (NAME to key.seal(name, partId))
    }

    private fun open(
        parts: CampParts,
        keys: Map<String, NameKey>,
    ): CampParts =
        parts.mapValues { (id, part) ->
            val name = part[NAME]
            if (!isPerson(id) || name == null || !name.startsWith(SEALED)) return@mapValues part
            part + (NAME to (keys[name.split('.').getOrNull(1)]?.open(name, id) ?: LOCKED))
        }

    override suspend fun setKey(
        groupId: String,
        keyId: String,
        instead: String?,
    ) {
        cloud.setKey(groupId, keyId, instead)
        keyIds[groupId] = keyId
    }

    override suspend fun addCamp(
        camp: CloudCamp,
        parts: CampParts,
    ) = cloud.addCamp(camp, parts.mapValues { (id, part) -> seal(camp.groupId, id, part) })

    override fun watch(camp: CloudCamp): Flow<CampParts> = combine(cloud.watch(camp), keyring.keys, ::open).distinctUntilChanged()

    override suspend fun fetch(camp: CloudCamp): CampParts = open(cloud.fetch(camp), keyring.keys.value)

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
