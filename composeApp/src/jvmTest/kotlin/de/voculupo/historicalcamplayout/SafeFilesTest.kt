package de.voculupo.historicalcamplayout

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class SafeFilesTest {
    @Test
    fun damagedFile_loadsTheBackupAndIsKeptAside() {
        val dir = Files.createTempDirectory("safefiles").toFile()
        try {
            val file = dir.resolve("project.json")
            SafeFiles.write(file, "1")
            SafeFiles.write(file, "2")
            assertEquals(2, SafeFiles.read(file) { it.toInt() })

            file.writeText("damaged")
            assertEquals(1, SafeFiles.read(file) { it.toInt() })
            assertEquals("damaged", dir.listFiles()!!.single { ".corrupt-" in it.name }.readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}
