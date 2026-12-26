package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.fraunces_semibold
import lagerplaner.composeapp.generated.resources.inter_medium
import lagerplaner.composeapp.generated.resources.inter_regular
import lagerplaner.composeapp.generated.resources.inter_semibold
import org.jetbrains.compose.resources.Font

// "Feldbuch": moss-charcoal surfaces told apart by tone instead of borders. Ochre is kept for the
// main action and the selection, sage for toggles and sliders, teal for the visitor edge.
internal val FeldbuchDarkColorScheme =
    darkColorScheme(
        primary = Color(0xFFE3A93B),
        onPrimary = Color(0xFF1B1405),
        primaryContainer = Color(0xFF3B2E12),
        onPrimaryContainer = Color(0xFFF6D9A0),
        secondary = Color(0xFF8FB26B),
        onSecondary = Color(0xFF10200A),
        secondaryContainer = Color(0xFF3B4A2F),
        onSecondaryContainer = Color(0xFFE3EED6),
        tertiary = Color(0xFF4FB3BF),
        onTertiary = Color(0xFF06242A),
        tertiaryContainer = Color(0xFF1E4148),
        onTertiaryContainer = Color(0xFFCDEFF3),
        background = Color(0xFF171A15),
        onBackground = Color(0xFFEFEBDD),
        surface = Color(0xFF171A15),
        onSurface = Color(0xFFEFEBDD),
        surfaceVariant = Color(0xFF2A2F26),
        onSurfaceVariant = Color(0xFFBAB7A4),
        surfaceContainerLowest = Color(0xFF121410),
        surfaceContainerLow = Color(0xFF1C1F1A),
        surfaceContainer = Color(0xFF1F231D),
        surfaceContainerHigh = Color(0xFF272C23),
        surfaceContainerHighest = Color(0xFF2E3429),
        inverseSurface = Color(0xFFEFEBDD),
        inverseOnSurface = Color(0xFF1F231D),
        inversePrimary = Color(0xFF8A5A00),
        outline = Color(0xFF6F7461),
        outlineVariant = Color(0xFF343A2F),
        error = Color(0xFFE87A6A),
        onError = Color(0xFF2A0F0B),
        errorContainer = Color(0xFF3A2420),
        onErrorContainer = Color(0xFFFFDAD4),
    )

// Same roles on warm paper; accents darkened so text on them and on the paper stays readable.
internal val FeldbuchLightColorScheme =
    lightColorScheme(
        primary = Color(0xFF8A5A00),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF6D7A0),
        onPrimaryContainer = Color(0xFF2A1A00),
        secondary = Color(0xFF4C6B32),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD6E6C2),
        onSecondaryContainer = Color(0xFF13200A),
        tertiary = Color(0xFF00687A),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFB8EAF2),
        onTertiaryContainer = Color(0xFF001F26),
        background = Color(0xFFF4F1E8),
        onBackground = Color(0xFF1F231D),
        surface = Color(0xFFF4F1E8),
        onSurface = Color(0xFF1F231D),
        surfaceVariant = Color(0xFFE6E2D4),
        onSurfaceVariant = Color(0xFF4F5244),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFBF8F0),
        surfaceContainer = Color(0xFFF7F4EB),
        surfaceContainerHigh = Color(0xFFEFEBDF),
        surfaceContainerHighest = Color(0xFFE8E3D4),
        inverseSurface = Color(0xFF2E3429),
        inverseOnSurface = Color(0xFFEFEBDD),
        inversePrimary = Color(0xFFE3A93B),
        outline = Color(0xFF7A7D6C),
        outlineVariant = Color(0xFFD5D1C2),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
    )

// Round everywhere: buttons and chips are already pills in Material 3, containers get large radii.
internal val FeldbuchShapes =
    Shapes(
        extraSmall = RoundedCornerShape(14.dp),
        small = RoundedCornerShape(18.dp),
        medium = RoundedCornerShape(24.dp),
        large = RoundedCornerShape(28.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )

@Composable
internal fun interFontFamily(): FontFamily =
    FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal),
        Font(Res.font.inter_medium, FontWeight.Medium),
        Font(Res.font.inter_semibold, FontWeight.SemiBold),
    )

/** Fraunces for headings, Inter for everything else (both SIL OFL, licences in files/licenses). */
@Composable
internal fun feldbuchTypography(): Typography {
    val display = FontFamily(Font(Res.font.fraunces_semibold, FontWeight.SemiBold))
    val body = interFontFamily()
    val base = Typography()

    fun TextStyle.body() = copy(fontFamily = body)

    fun TextStyle.display() = copy(fontFamily = display, fontWeight = FontWeight.SemiBold)
    return base.copy(
        displayLarge = base.displayLarge.display(),
        displayMedium = base.displayMedium.display(),
        displaySmall = base.displaySmall.display(),
        headlineLarge = base.headlineLarge.display(),
        headlineMedium = base.headlineMedium.display(),
        headlineSmall = base.headlineSmall.display(),
        titleLarge = base.titleLarge.display(),
        titleMedium = base.titleMedium.display(),
        titleSmall = base.titleSmall.body(),
        bodyLarge = base.bodyLarge.body(),
        bodyMedium = base.bodyMedium.body(),
        bodySmall = base.bodySmall.body(),
        labelLarge = base.labelLarge.body(),
        labelMedium = base.labelMedium.body(),
        labelSmall = base.labelSmall.body(),
    )
}

/** Sliders and switches in sage: ochre is reserved for main actions and the selection. */
@Composable
internal fun appSliderColors(): SliderColors =
    SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.secondary,
        activeTrackColor = MaterialTheme.colorScheme.secondary,
        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )

@Composable
internal fun appSwitchColors(): SwitchColors =
    SwitchDefaults.colors(
        checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
        checkedTrackColor = MaterialTheme.colorScheme.secondary,
    )
