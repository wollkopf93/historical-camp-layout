package de.voculupo.historicalcamplayout

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

internal object SafeFiles {
    /**
     * Writes [text] to a temp file and atomically moves it over [file], so a crash mid-write never
     * leaves a half-written project. The previous version is kept as `<name>.bak`.
     * Synchronized because autosave (background) and manual save (UI thread) can overlap.
     */
    @Synchronized
    fun write(
        file: File,
        text: String,
    ) {
        val dir = file.absoluteFile.parentFile.also { it.mkdirs() }
        val tmp = File(dir, "${file.name}.tmp")
        tmp.writeText(text)
        if (file.exists()) {
            Files.move(file.toPath(), backupOf(file).toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /**
     * Reads and parses [file], falling back to its backup. A file that exists but can't be parsed is
     * moved aside as `<name>.corrupt-<timestamp>` instead of being silently overwritten by the next save.
     */
    fun <T> read(
        file: File,
        parse: (String) -> T,
    ): T? {
        if (file.exists()) {
            runCatching { parse(file.readText()) }.getOrNull()?.let { return it }
            val corrupt = File(file.absoluteFile.parentFile, "${file.name}.corrupt-${System.currentTimeMillis()}")
            runCatching { Files.move(file.toPath(), corrupt.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        }
        val backup = backupOf(file)
        if (!backup.exists()) return null
        return runCatching { parse(backup.readText()) }.getOrNull()
    }

    @Synchronized
    fun delete(file: File) {
        file.delete()
        backupOf(file).delete()
    }

    private fun backupOf(file: File) = File(file.absoluteFile.parentFile, "${file.name}.bak")
}

/**
 * One file per camp in [dir]. [legacy] is the single project of earlier versions: it is copied in once and left
 * where it is; the marker file keeps it from coming back after the user deletes that camp.
 */
internal class CampFiles(
    private val dir: File,
    private val legacy: File,
) {
    fun load(): List<PlannerProject> {
        val marker = File(legacy.absoluteFile.parentFile, "${legacy.name}.migrated")
        if (!marker.exists()) {
            // Always the same id: a copy that only half worked must not become a second camp on the next start.
            val id = UUID.nameUUIDFromBytes(legacy.name.toByteArray()).toString()
            SafeFiles.read(legacy) { PlannerJson.json.decodeFromString<PlannerProject>(it) }?.copy(id = id)?.let { camp ->
                // A full disk must not keep the app from opening the plan; the next start tries again.
                runCatching {
                    if (!File(dir, "$id.json").exists()) save(camp)
                    marker.createNewFile()
                }.onFailure { return listOf(camp) }
            }
        }
        // A camp whose file was lost mid-write is still there as its backup.
        val names =
            dir
                .list()
                .orEmpty()
                .map { it.removeSuffix(".bak") }
                .filter { it.endsWith(".json") }
                .distinct()
        return names.mapNotNull { name ->
            SafeFiles
                .read(File(dir, name)) { PlannerJson.json.decodeFromString<PlannerProject>(it) }
                ?.copy(id = name.removeSuffix(".json"))
        }
    }

    fun save(project: PlannerProject) = SafeFiles.write(File(dir, "${project.id}.json"), PlannerJson.json.encodeToString(project))

    fun delete(id: String) = SafeFiles.delete(File(dir, "$id.json"))
}
