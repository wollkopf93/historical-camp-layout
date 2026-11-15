package de.voculupo.historicalcamplayout.app

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Heraldic palette: madder red, woad blue and ochre gold on parchment; iron-gall ink for text.
internal val MedievalLightColorScheme =
    lightColorScheme(
        primary = Color(0xFF8C2F1E),
        onPrimary = Color(0xFFFFF8EC),
        primaryContainer = Color(0xFFF6DACB),
        onPrimaryContainer = Color(0xFF3A0E05),
        secondary = Color(0xFF2F4A6B),
        onSecondary = Color(0xFFF4F7FB),
        secondaryContainer = Color(0xFFD6E1EE),
        onSecondaryContainer = Color(0xFF0F1F33),
        tertiary = Color(0xFF8A6417),
        onTertiary = Color(0xFFFFF8EC),
        tertiaryContainer = Color(0xFFF3DFAE),
        onTertiaryContainer = Color(0xFF2C1E00),
        background = Color(0xFFF1E6CF),
        onBackground = Color(0xFF2B2117),
        surface = Color(0xFFF7EEDC),
        onSurface = Color(0xFF2B2117),
        surfaceVariant = Color(0xFFE8DABF),
        onSurfaceVariant = Color(0xFF4E4232),
        surfaceContainerLowest = Color(0xFFFFF9EE),
        surfaceContainerLow = Color(0xFFF8EEDB),
        surfaceContainer = Color(0xFFF2E6CE),
        surfaceContainerHigh = Color(0xFFECDFC4),
        surfaceContainerHighest = Color(0xFFE6D7BA),
        inverseSurface = Color(0xFF3B3026),
        inverseOnSurface = Color(0xFFF8EEDC),
        outline = Color(0xFF857560),
        outlineVariant = Color(0xFFD3C4A8),
        error = Color(0xFFA3281B),
        onError = Color(0xFFFFF5F3),
    )

// Candle-lit night: warm soot browns, same heraldic accents lifted for contrast.
internal val MedievalDarkColorScheme =
    darkColorScheme(
        primary = Color(0xFFF0A48F),
        onPrimary = Color(0xFF4F1408),
        primaryContainer = Color(0xFF6E2516),
        onPrimaryContainer = Color(0xFFFFDAD0),
        secondary = Color(0xFFA9C2E0),
        onSecondary = Color(0xFF13283F),
        secondaryContainer = Color(0xFF2C4260),
        onSecondaryContainer = Color(0xFFD5E3F5),
        tertiary = Color(0xFFE5C26B),
        onTertiary = Color(0xFF3E2E00),
        tertiaryContainer = Color(0xFF5A4300),
        onTertiaryContainer = Color(0xFFFFE08E),
        background = Color(0xFF1C1712),
        onBackground = Color(0xFFEDE1CC),
        surface = Color(0xFF1F1A14),
        onSurface = Color(0xFFEDE1CC),
        surfaceVariant = Color(0xFF4C4234),
        onSurfaceVariant = Color(0xFFD3C4A8),
        surfaceContainerLowest = Color(0xFF15110D),
        surfaceContainerLow = Color(0xFF241E17),
        surfaceContainer = Color(0xFF29221A),
        surfaceContainerHigh = Color(0xFF332B22),
        surfaceContainerHighest = Color(0xFF3E352B),
        inverseSurface = Color(0xFFEDE1CC),
        inverseOnSurface = Color(0xFF342B21),
        outline = Color(0xFF9C8D76),
        outlineVariant = Color(0xFF4C4234),
        error = Color(0xFFFFB4A8),
        onError = Color(0xFF690005),
    )
