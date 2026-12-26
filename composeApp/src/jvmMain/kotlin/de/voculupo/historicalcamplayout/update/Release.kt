package de.voculupo.historicalcamplayout.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

/** The parts of GitHub's "latest release" answer the updater needs. */
@Serializable
internal data class Release(
    @SerialName("tag_name") val tag: String,
    @SerialName("html_url") val page: String,
    val assets: List<ReleaseAsset> = emptyList(),
    /** Markdown; what is new comes from CHANGELOG.md, see .github/scripts/changelog.py. */
    val body: String? = null,
)

@Serializable
internal data class ReleaseAsset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
    val size: Long,
    /** `sha256:<hex>`, computed by GitHub on upload. */
    val digest: String? = null,
)

/** A newer version with an installer for this computer. */
internal data class Update(
    val version: String,
    val page: String,
    val installer: ReleaseAsset,
    /** What is new, one entry per change, in the language of the app. Empty when the release does not say. */
    val news: List<String> = emptyList(),
)

/** The installers a release has, see .github/workflows/release.yml and desktop-installers.yml. */
internal enum class DesktopSystem(
    val installerSuffix: String,
) {
    WINDOWS(".msi"),
    MAC_ARM("-macos-arm64.dmg"),
    MAC_INTEL("-macos-x64.dmg"),
    LINUX("_amd64.deb"),
    ;

    companion object {
        fun of(
            osName: String,
            osArch: String,
        ): DesktopSystem? {
            val os = osName.lowercase()
            val arm = osArch == "aarch64" || osArch == "arm64"
            return when {
                os.startsWith("windows") -> WINDOWS
                os.startsWith("mac") -> if (arm) MAC_ARM else MAC_INTEL
                os.startsWith("linux") && !arm -> LINUX
                else -> null
            }
        }
    }
}

internal object ReleaseCheck {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The update in GitHub's [answer], or null when [currentVersion] is up to date. A release also counts only once
     * its installer for [system] is there: the macOS and Linux files are added a while after the release appears.
     */
    fun findUpdate(
        answer: String,
        currentVersion: String,
        system: DesktopSystem,
    ): Update? {
        val release = json.decodeFromString<Release>(answer)
        val version = release.tag.removePrefix("v")
        if (!isNewer(version, currentVersion)) return null
        // Without a checksum a damaged download could not be told from a good one.
        val installer = release.assets.firstOrNull { it.name.endsWith(system.installerSuffix) && it.digest != null }
        return installer?.let { Update(version, release.page, it, news(release.body.orEmpty())) }
    }

    /** The list below "### Deutsch" or "### English" in the [body] of a release. */
    fun news(
        body: String,
        // Like the texts of the app: German for every language but English.
        language: String = if (Locale.getDefault().language == "en") "English" else "Deutsch",
    ): List<String> {
        val news = mutableListOf<String>()
        body
            .lines()
            .map { it.trim() }
            .dropWhile { it != "### $language" }
            .drop(1)
            .takeWhile { !it.startsWith("#") && !it.startsWith("**Full Changelog**") }
            .forEach { line ->
                when {
                    line.startsWith("- ") -> news += line.drop(2)

                    // A long entry goes on in the next line.
                    line.isNotEmpty() && news.isNotEmpty() -> news += news.removeLast() + " " + line
                }
            }
        return news
    }

    /** Compares versions like 1.0.10 number by number; anything that is not such a version is never newer. */
    fun isNewer(
        candidate: String,
        current: String,
    ): Boolean {
        val new = numbers(candidate) ?: return false
        val old = numbers(current) ?: return false
        for (i in 0 until maxOf(new.size, old.size)) {
            val difference = new.getOrElse(i) { 0 }.compareTo(old.getOrElse(i) { 0 })
            if (difference != 0) return difference > 0
        }
        return false
    }

    private fun numbers(version: String): List<Int>? = version.split(".").map { it.toIntOrNull() ?: return null }
}
