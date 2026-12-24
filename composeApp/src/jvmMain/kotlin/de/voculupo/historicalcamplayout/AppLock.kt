package de.voculupo.historicalcamplayout

import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE

/**
 * Keeps a second window off the same camps: each one saves whole camps from its own memory, so they would overwrite
 * each other. The system frees the lock when the app ends, even after a crash.
 */
internal object AppLock {
    // Held here because a collected channel would give the lock up.
    private var held: FileLock? = null

    /** False when another window has [folder] open. A folder that can't be locked must not keep the app from starting. */
    fun claim(folder: File): Boolean =
        try {
            folder.mkdirs()
            val channel = FileChannel.open(File(folder, "lagerplaner.lock").toPath(), CREATE, WRITE)
            val lock = channel.tryLock()
            if (lock == null) channel.close() else held = lock
            lock != null
        } catch (_: OverlappingFileLockException) {
            false
        } catch (_: IOException) {
            true
        }

    fun release() {
        held?.channel()?.close()
        held = null
    }
}
