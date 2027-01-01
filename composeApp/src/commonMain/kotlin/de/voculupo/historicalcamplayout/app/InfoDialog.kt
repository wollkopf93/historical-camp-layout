package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.platform.appVersion
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_link
import lagerplaner.composeapp.generated.resources.ic_tent
import lagerplaner.composeapp.generated.resources.info_feedback
import lagerplaner.composeapp.generated.resources.info_feedback_hint
import lagerplaner.composeapp.generated.resources.info_from_source
import lagerplaner.composeapp.generated.resources.info_licenses
import lagerplaner.composeapp.generated.resources.info_licenses_text
import lagerplaner.composeapp.generated.resources.info_privacy
import lagerplaner.composeapp.generated.resources.info_privacy_url
import lagerplaner.composeapp.generated.resources.info_public_domain
import lagerplaner.composeapp.generated.resources.info_title
import lagerplaner.composeapp.generated.resources.info_version
import lagerplaner.composeapp.generated.resources.info_website
import lagerplaner.composeapp.generated.resources.info_website_url
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val FEEDBACK_URL = "https://github.com/wollkopf93/historical-camp-layout/issues/new"

/** Something the app is built with. [file] is its license in composeResources/files/licenses; without one it is in the public domain. */
internal class Component(
    val name: String,
    val license: String = "",
    val file: String? = null,
    /** Only the desktop app contains it. */
    val desktopOnly: Boolean = false,
)

private const val APACHE = "Apache License 2.0"
private const val APACHE_FILE = "Apache-2.0.txt"
private const val OFL = "SIL Open Font License 1.1"

/** To be kept in step with the dependencies in build.gradle.kts. */
internal val COMPONENTS =
    listOf(
        Component("Kotlin, kotlinx", APACHE, APACHE_FILE),
        Component("Compose Multiplatform", APACHE, APACHE_FILE),
        Component("Android Jetpack (AndroidX)", APACHE, APACHE_FILE),
        Component("Material Icons", APACHE, APACHE_FILE),
        Component("Koin, Stately", APACHE, APACHE_FILE),
        Component("JSpecify", APACHE, APACHE_FILE),
        Component("Firebase, Firebase Kotlin SDK, gRPC", APACHE, APACHE_FILE),
        Component("Skiko", APACHE, APACHE_FILE, desktopOnly = true),
        Component("Ktor", APACHE, APACHE_FILE, desktopOnly = true),
        Component("OkHttp, Okio", APACHE, APACHE_FILE, desktopOnly = true),
        Component("Skia", "BSD 3-Clause License", "BSD-Skia.txt", desktopOnly = true),
        Component("SLF4J", "MIT License", "MIT-SLF4J.txt", desktopOnly = true),
        Component("OpenJDK", "GPL 2.0 + Classpath Exception", "GPL-2.0-CE-OpenJDK.txt", desktopOnly = true),
        Component("SQLite"),
        Component("Fraunces", OFL, "OFL-Fraunces.txt"),
        Component("Inter", OFL, "OFL-Inter.txt"),
    )

/** Version, feedback, and the licenses of what the app is built with. */
@Composable
internal fun InfoDialog(
    desktop: Boolean,
    onDismiss: () -> Unit,
) {
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    val open = COMPONENTS.firstOrNull { it.name == openName }
    if (open?.file != null) {
        LicenseDialog(open, open.file, onDismiss = { openName = null })
        return
    }
    val uriHandler = LocalUriHandler.current

    // Fails when the system has no browser to open.
    fun visit(url: String) {
        runCatching { uriHandler.openUri(url) }
    }
    SheetDialog(Res.string.info_title, onDismiss) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(painterResource(Res.drawable.ic_tent), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Column {
                Text("Lagerplaner", style = MaterialTheme.typography.headlineSmall)
                Text(
                    appVersion()?.let { stringResource(Res.string.info_version, it) } ?: stringResource(Res.string.info_from_source),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val website = stringResource(Res.string.info_website_url)
        val privacy = stringResource(Res.string.info_privacy_url)
        Group {
            InfoRow(stringResource(Res.string.info_feedback), stringResource(Res.string.info_feedback_hint), Res.drawable.ic_link) {
                visit(FEEDBACK_URL)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(Res.string.info_website), icon = Res.drawable.ic_link) { visit(website) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(Res.string.info_privacy), icon = Res.drawable.ic_link) { visit(privacy) }
        }
        Text(
            stringResource(Res.string.info_licenses),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp),
        )
        Text(
            stringResource(Res.string.info_licenses_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Group {
            COMPONENTS.filter { desktop || !it.desktopOnly }.forEachIndexed { i, component ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (component.file == null) {
                    InfoRow(component.name, stringResource(Res.string.info_public_domain))
                } else {
                    InfoRow(component.name, component.license, Res.drawable.ic_chevron_right) { openName = component.name }
                }
            }
        }
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column { content() }
    }
}

@Composable
private fun InfoRow(
    title: String,
    text: String? = null,
    icon: DrawableResource? = null,
    onClick: () -> Unit = {},
) {
    Surface(onClick = onClick, enabled = icon != null, color = Color.Transparent) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (text != null) {
                    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (icon != null) {
                Icon(painterResource(icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LicenseDialog(
    component: Component,
    file: String,
    onDismiss: () -> Unit,
) {
    val text by produceState("", file) { value = unwrap(Res.readBytes("files/licenses/$file").decodeToString()) }
    SheetDialog(Res.string.info_licenses, onDismiss) {
        Text(component.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

/** A line of a license file that is at least this long was broken to fit 80 columns. */
private const val WRAPPED_FROM = 55

/** License files break their lines at 80 columns, which would leave every other line half empty on a phone. */
internal fun unwrap(text: String): String {
    val result = StringBuilder()
    var previous = ""
    text.lines().map { it.trim() }.forEach { line ->
        val goesOn = line.isNotEmpty() && previous.length >= WRAPPED_FROM && previous.any { it.isLetter() }
        if (result.isNotEmpty()) result.append(if (goesOn) ' ' else '\n')
        result.append(line)
        previous = line
    }
    return result.toString().trim()
}
