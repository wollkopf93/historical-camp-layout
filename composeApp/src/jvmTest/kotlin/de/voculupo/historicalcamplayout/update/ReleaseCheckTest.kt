package de.voculupo.historicalcamplayout.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReleaseCheckTest {
    private fun answer(
        tag: String,
        vararg files: String,
        digest: String? = "\"sha256:00\"",
    ) = """{"tag_name":"$tag","html_url":"https://example.org/$tag","draft":false,"assets":[""" +
        files.joinToString { """{"name":"$it","size":5,"digest":$digest,"browser_download_url":"https://example.org/$it"}""" } + "]}"

    private val files =
        arrayOf(
            "Lagerplaner-1.0.4.apk",
            "Lagerplaner-1.0.4.aab",
            "Lagerplaner-1.0.4.msi",
            "Lagerplaner-1.0.4-macos-arm64.dmg",
            "Lagerplaner-1.0.4-macos-x64.dmg",
            "lagerplaner_1.0.4_amd64.deb",
        )

    @Test
    fun everySystemGetsItsOwnInstaller() {
        val names =
            DesktopSystem.entries.associateWith {
                ReleaseCheck.findUpdate(answer("v1.0.4", *files), "1.0.3", it)?.installer?.name
            }
        assertEquals(
            mapOf(
                DesktopSystem.WINDOWS to "Lagerplaner-1.0.4.msi",
                DesktopSystem.MAC_ARM to "Lagerplaner-1.0.4-macos-arm64.dmg",
                DesktopSystem.MAC_INTEL to "Lagerplaner-1.0.4-macos-x64.dmg",
                DesktopSystem.LINUX to "lagerplaner_1.0.4_amd64.deb",
            ),
            names,
        )
    }

    @Test
    fun noUpdate_whenCurrentOrInstallerMissingOrWithoutChecksum() {
        assertNull(ReleaseCheck.findUpdate(answer("v1.0.4", *files), "1.0.4", DesktopSystem.WINDOWS))
        assertNull(ReleaseCheck.findUpdate(answer("v1.0.4", files[2]), "1.0.3", DesktopSystem.LINUX))
        assertNull(ReleaseCheck.findUpdate(answer("v1.0.4", *files, digest = "null"), "1.0.3", DesktopSystem.WINDOWS))
    }

    @Test
    fun newsAreInTheLanguageOfTheApp() {
        val body =
            """
            ### Deutsch

            - Neue Zelte.
            - Ein langer Eintrag,
              der weitergeht.

            ### English

            - New tents.


            **Full Changelog**: https://example.org/compare
            """.trimIndent().replace("\n", "\r\n")
        assertEquals(listOf("Neue Zelte.", "Ein langer Eintrag, der weitergeht."), ReleaseCheck.news(body, "Deutsch"))
        assertEquals(listOf("New tents."), ReleaseCheck.news(body, "English"))
        // Up to 1.0.8 a release had only the link.
        assertEquals(emptyList(), ReleaseCheck.news("**Full Changelog**: https://example.org/compare", "Deutsch"))
    }

    /** The app has to find what the release takes from this file. */
    @Test
    fun theChangelogHasTheHeadingsTheAppLooksFor() {
        val next =
            java.io
                .File("../CHANGELOG.md")
                .readText()
                .substringAfter("\n## Next")
        listOf("Deutsch", "English").forEach { assertTrue("\n### $it\n" in next.lines().joinToString("\n"), it) }
    }

    @Test
    fun versionsAreComparedAsNumbers() {
        assertTrue(ReleaseCheck.isNewer("1.0.10", "1.0.9"))
        assertTrue(ReleaseCheck.isNewer("1.1", "1.0.9"))
        assertFalse(ReleaseCheck.isNewer("1.0", "1.0.0"))
        assertFalse(ReleaseCheck.isNewer("1.0.9", "1.0.10"))
        assertFalse(ReleaseCheck.isNewer("2.0.0-beta", "1.0.0"))
    }

    @Test
    fun systemsWithoutAnInstallerGetNoUpdates() {
        assertEquals(DesktopSystem.WINDOWS, DesktopSystem.of("Windows 11", "amd64"))
        assertEquals(DesktopSystem.MAC_ARM, DesktopSystem.of("Mac OS X", "aarch64"))
        assertEquals(DesktopSystem.MAC_INTEL, DesktopSystem.of("Mac OS X", "x86_64"))
        assertEquals(DesktopSystem.LINUX, DesktopSystem.of("Linux", "amd64"))
        assertNull(DesktopSystem.of("Linux", "aarch64"))
        assertNull(DesktopSystem.of("FreeBSD", "amd64"))
    }
}
