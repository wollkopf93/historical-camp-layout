package de.voculupo.historicalcamplayout

import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLockTest {
    private val folder = createTempDirectory("lock").toFile()

    @AfterTest
    fun cleanUp() {
        AppLock.release()
        folder.deleteRecursively()
    }

    @Test
    fun onlyOneWindowGetsTheCamps_untilItCloses() {
        assertTrue(AppLock.claim(folder))
        assertFalse(AppLock.claim(folder))
        AppLock.release()
        assertTrue(AppLock.claim(folder))
    }
}
