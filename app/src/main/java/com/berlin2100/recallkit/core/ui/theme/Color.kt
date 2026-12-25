package com.berlin2100.recallkit.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// RecallKit brand palette: violet, blue, and teal with soft neutral surfaces.
// Tonal pairs were checked for readable contrast in both light and dark modes.

// Light color scheme
internal val LightPrimary = Color(0xFF5B3FD6)
internal val LightOnPrimary = Color(0xFFFFFFFF)
internal val LightPrimaryContainer = Color(0xFFECE5FF)
internal val LightOnPrimaryContainer = Color(0xFF23145C)
internal val LightSecondary = Color(0xFF1763C6)
internal val LightOnSecondary = Color(0xFFFFFFFF)
internal val LightSecondaryContainer = Color(0xFFD9E8FF)
internal val LightOnSecondaryContainer = Color(0xFF0A2E5C)
internal val LightTertiary = Color(0xFF087A72)
internal val LightOnTertiary = Color(0xFFFFFFFF)
internal val LightTertiaryContainer = Color(0xFFC8F5EE)
internal val LightOnTertiaryContainer = Color(0xFF002B27)
internal val LightError = Color(0xFFB3261E)
internal val LightOnError = Color(0xFFFFFFFF)
internal val LightErrorContainer = Color(0xFFFFDAD6)
internal val LightOnErrorContainer = Color(0xFF410002)
internal val LightBackground = Color(0xFFF8F7FC)
internal val LightOnBackground = Color(0xFF1A1824)
internal val LightSurface = Color(0xFFFDFCFF)
internal val LightOnSurface = Color(0xFF1A1824)
internal val LightSurfaceVariant = Color(0xFFE9E5F3)
internal val LightOnSurfaceVariant = Color(0xFF48445A)
internal val LightOutline = Color(0xFF7C7891)
internal val LightOutlineVariant = Color(0xFFD3CEE2)
internal val LightSurfaceDim = Color(0xFFDCD8E8)
internal val LightSurfaceBright = Color(0xFFFDFCFF)
internal val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
internal val LightSurfaceContainerLow = Color(0xFFF6F3FB)
internal val LightSurfaceContainer = Color(0xFFF0EDF8)
internal val LightSurfaceContainerHigh = Color(0xFFEAE6F3)
internal val LightSurfaceContainerHighest = Color(0xFFE4E0EE)
internal val LightInverseSurface = Color(0xFF2F2C3A)
internal val LightInverseOnSurface = Color(0xFFF3EFF9)
internal val LightInversePrimary = Color(0xFFC7B5FF)

// Dark color scheme
internal val DarkPrimary = Color(0xFFC7B5FF)
internal val DarkOnPrimary = Color(0xFF331B87)
internal val DarkPrimaryContainer = Color(0xFF4A31B8)
internal val DarkOnPrimaryContainer = Color(0xFFE9DFFF)
internal val DarkSecondary = Color(0xFFA9C7FF)
internal val DarkOnSecondary = Color(0xFF00315F)
internal val DarkSecondaryContainer = Color(0xFF174E96)
internal val DarkOnSecondaryContainer = Color(0xFFD6E4FF)
internal val DarkTertiary = Color(0xFF7AD9CE)
internal val DarkOnTertiary = Color(0xFF003731)
internal val DarkTertiaryContainer = Color(0xFF0B5B54)
internal val DarkOnTertiaryContainer = Color(0xFFB6F2E9)
internal val DarkError = Color(0xFFFFB4AB)
internal val DarkOnError = Color(0xFF690005)
internal val DarkErrorContainer = Color(0xFF93000A)
internal val DarkOnErrorContainer = Color(0xFFFFDAD6)
internal val DarkBackground = Color(0xFF100E18)
internal val DarkOnBackground = Color(0xFFE8E4F1)
internal val DarkSurface = Color(0xFF1B1828)
internal val DarkOnSurface = Color(0xFFE8E4F1)
internal val DarkSurfaceVariant = Color(0xFF2C283A)
internal val DarkOnSurfaceVariant = Color(0xFFCBC5DB)
internal val DarkOutline = Color(0xFF958FA8)
internal val DarkOutlineVariant = Color(0xFF484358)
internal val DarkSurfaceDim = Color(0xFF100E18)
internal val DarkSurfaceBright = Color(0xFF3A3648)
internal val DarkSurfaceContainerLowest = Color(0xFF0C0A12)
internal val DarkSurfaceContainerLow = Color(0xFF171421)
internal val DarkSurfaceContainer = Color(0xFF1F1B2D)
internal val DarkSurfaceContainerHigh = Color(0xFF282437)
internal val DarkSurfaceContainerHighest = Color(0xFF332F43)
internal val DarkInverseSurface = Color(0xFFE8E4F1)
internal val DarkInverseOnSurface = Color(0xFF1B1828)
internal val DarkInversePrimary = Color(0xFF5B3FD6)

/** Colors used for the four review grades so each choice is visually distinct. */
@Immutable
data class RatingColorTokens(
    val container: Color,
    val content: Color,
    val accent: Color,
)

/**
 * Brand-specific tokens that complement the Material 3 color scheme.
 * Read them through [RecallTheme.colors] inside composables.
 */
@Immutable
data class RecallKitExtendedColors(
    val screenGradientTop: Color,
    val screenGradientBottom: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val onGradient: Color,
    val onGradientMuted: Color,
    val progressStart: Color,
    val progressMiddle: Color,
    val progressEnd: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val purpleContainer: Color,
    val onPurpleContainer: Color,
    val blueContainer: Color,
    val onBlueContainer: Color,
    val tealContainer: Color,
    val onTealContainer: Color,
    val amberContainer: Color,
    val onAmberContainer: Color,
    val roseContainer: Color,
    val onRoseContainer: Color,
    val success: Color,
    val ratingAgain: RatingColorTokens,
    val ratingHard: RatingColorTokens,
    val ratingGood: RatingColorTokens,
    val ratingEasy: RatingColorTokens,
)

internal val LightExtendedColors = RecallKitExtendedColors(
    screenGradientTop = Color(0xFFFAF9FF),
    screenGradientBottom = Color(0xFFEEECFA),
    gradientStart = Color(0xFF5B3FD6),
    gradientEnd = Color(0xFF1763C6),
    onGradient = Color(0xFFFFFFFF),
    onGradientMuted = Color(0xFFF2EFFF),
    progressStart = Color(0xFF5B3FD6),
    progressMiddle = Color(0xFF1763C6),
    progressEnd = Color(0xFF0C8A80),
    cardSurface = Color(0xFFFDFCFF),
    cardBorder = Color(0xFFE4DFF1),
    purpleContainer = Color(0xFFECE4FF),
    onPurpleContainer = Color(0xFF4B2BB8),
    blueContainer = Color(0xFFDEEAFF),
    onBlueContainer = Color(0xFF0F4C9C),
    tealContainer = Color(0xFFD7F5EF),
    onTealContainer = Color(0xFF065E57),
    amberContainer = Color(0xFFFFF0D2),
    onAmberContainer = Color(0xFF7A4B00),
    roseContainer = Color(0xFFFFE4E7),
    onRoseContainer = Color(0xFF8E1425),
    success = Color(0xFF0B7D63),
    ratingAgain = RatingColorTokens(
        container = Color(0xFFFFE4E7),
        content = Color(0xFF8E1425),
        accent = Color(0xFFD62F4B),
    ),
    ratingHard = RatingColorTokens(
        container = Color(0xFFFFF0D6),
        content = Color(0xFF744700),
        accent = Color(0xFFC57A00),
    ),
    ratingGood = RatingColorTokens(
        container = Color(0xFFE0EAFF),
        content = Color(0xFF14418F),
        accent = Color(0xFF2563EB),
    ),
    ratingEasy = RatingColorTokens(
        container = Color(0xFFD7F5EC),
        content = Color(0xFF075E4F),
        accent = Color(0xFF0E9384),
    ),
)

internal val DarkExtendedColors = RecallKitExtendedColors(
    screenGradientTop = Color(0xFF100E18),
    screenGradientBottom = Color(0xFF18142B),
    gradientStart = Color(0xFF4A31B8),
    gradientEnd = Color(0xFF1C4B96),
    onGradient = Color(0xFFFFFFFF),
    onGradientMuted = Color(0xFFE3DEFF),
    progressStart = Color(0xFF9B87FF),
    progressMiddle = Color(0xFF5EA0FF),
    progressEnd = Color(0xFF43C7BB),
    cardSurface = Color(0xFF1B1828),
    cardBorder = Color(0xFF302B44),
    purpleContainer = Color(0xFF40258F),
    onPurpleContainer = Color(0xFFDCCBFF),
    blueContainer = Color(0xFF1B2F5C),
    onBlueContainer = Color(0xFFBBD1FF),
    tealContainer = Color(0xFF123D38),
    onTealContainer = Color(0xFF8FE8DB),
    amberContainer = Color(0xFF453214),
    onAmberContainer = Color(0xFFFFD38A),
    roseContainer = Color(0xFF471E26),
    onRoseContainer = Color(0xFFFFB3BE),
    success = Color(0xFF6BD8B8),
    ratingAgain = RatingColorTokens(
        container = Color(0xFF471E26),
        content = Color(0xFFFFB3BE),
        accent = Color(0xFFFF7A8C),
    ),
    ratingHard = RatingColorTokens(
        container = Color(0xFF453214),
        content = Color(0xFFFFD38A),
        accent = Color(0xFFFFB84D),
    ),
    ratingGood = RatingColorTokens(
        container = Color(0xFF1B2F5C),
        content = Color(0xFFBBD1FF),
        accent = Color(0xFF7FA8FF),
    ),
    ratingEasy = RatingColorTokens(
        container = Color(0xFF103D37),
        content = Color(0xFFA3EBDD),
        accent = Color(0xFF5BD6C4),
    ),
)
