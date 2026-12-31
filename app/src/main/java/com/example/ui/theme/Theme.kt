package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.AppThemeChoice

// 1. Daylight Paper (Terang Bersih & Kontras)
private val DaylightPaperColorScheme = lightColorScheme(
    primary = LightSapphirePrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = LightTealSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = LightIndigoTertiary,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = LightSurfaceHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = StudioErrorLight
)

// 2. Warm Linen (Terang Hangat, Lembut di Mata, Tanpa Silau)
private val WarmLinenColorScheme = lightColorScheme(
    primary = LinenPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF78350F),
    secondary = LinenSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE4E6),
    onSecondaryContainer = Color(0xFF881337),
    tertiary = LinenTertiary,
    onTertiary = Color.White,
    background = LinenBackground,
    onBackground = LinenOnSurface,
    surface = LinenSurface,
    onSurface = LinenOnSurface,
    surfaceVariant = LinenSurfaceElevated,
    onSurfaceVariant = LinenOnSurfaceVariant,
    surfaceContainerLow = LinenSurface,
    surfaceContainer = LinenSurfaceElevated,
    surfaceContainerHigh = LinenSurfaceHighest,
    outline = LinenOutline,
    outlineVariant = LinenOutlineVariant,
    error = StudioErrorLight
)

// 3. Sage Pastel (Terang Hijau Botani Sejuk)
private val SagePastelColorScheme = lightColorScheme(
    primary = SagePrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = SageSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = SageTertiary,
    onTertiary = Color.White,
    background = SageBackground,
    onBackground = SageOnSurface,
    surface = SageSurface,
    onSurface = SageOnSurface,
    surfaceVariant = SageSurfaceElevated,
    onSurfaceVariant = SageOnSurfaceVariant,
    surfaceContainerLow = SageSurface,
    surfaceContainer = SageSurfaceElevated,
    surfaceContainerHigh = SageSurfaceHighest,
    outline = SageOutline,
    outlineVariant = SageOutlineVariant,
    error = StudioErrorLight
)

// 4. Midnight Cyan (Gelap Studio #0D1627)
private val MidnightCyanColorScheme = darkColorScheme(
    primary = MidnightCyanPrimary,
    onPrimary = Color(0xFF042437),
    primaryContainer = Color(0xFF10375C),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = MidnightCyanSecondary,
    onSecondary = Color(0xFF022C2A),
    secondaryContainer = Color(0xFF0E4544),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = MidnightCyanTertiary,
    onTertiary = Color(0xFF11143B),
    background = MidnightCyanBg,
    onBackground = DarkOnSurface,
    surface = MidnightCyanSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = MidnightCyanSurfaceElevated,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = MidnightCyanSurface,
    surfaceContainer = MidnightCyanSurfaceElevated,
    surfaceContainerHigh = MidnightCyanSurfaceHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = StudioErrorDark
)

// 5. Obsidian Slate (Gelap Elegan Charcoal Violet)
private val ObsidianSlateColorScheme = darkColorScheme(
    primary = ObsidianPrimary,
    onPrimary = Color(0xFF1D0D4A),
    primaryContainer = Color(0xFF382563),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = ObsidianSecondary,
    onSecondary = Color(0xFF3F0724),
    secondaryContainer = Color(0xFF671943),
    onSecondaryContainer = Color(0xFFFCE7F3),
    tertiary = ObsidianTertiary,
    onTertiary = Color(0xFF042437),
    background = ObsidianBg,
    onBackground = DarkOnSurface,
    surface = ObsidianSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = Color(0xFFA5ABC0),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = Color(0xFF393E52),
    outlineVariant = Color(0xFF242736),
    error = StudioErrorDark
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

data class ThemePreviewSpec(
    val bg: Color,
    val card: Color,
    val primary: Color,
    val secondary: Color,
    val text: Color,
    val subtitle: String,
    val isDark: Boolean
)

fun themePreviewSpec(choice: AppThemeChoice): ThemePreviewSpec = when (choice) {
    AppThemeChoice.MINIMAL_LIGHT -> ThemePreviewSpec(
        bg = LightBackground,
        card = LightSurface,
        primary = LightSapphirePrimary,
        secondary = LightTealSecondary,
        text = LightOnSurface,
        subtitle = "Terang • Safir & Putih Bersih",
        isDark = false
    )
    AppThemeChoice.SUNSET_AMBER -> ThemePreviewSpec(
        bg = LinenBackground,
        card = LinenSurface,
        primary = LinenPrimary,
        secondary = LinenSecondary,
        text = LinenOnSurface,
        subtitle = "Terang • Hangat & Lembut di Mata",
        isDark = false
    )
    AppThemeChoice.EMERALD_CYBERPUNK -> ThemePreviewSpec(
        bg = SageBackground,
        card = SageSurface,
        primary = SagePrimary,
        secondary = SageSecondary,
        text = SageOnSurface,
        subtitle = "Terang • Hijau Botani Sejuk",
        isDark = false
    )
    AppThemeChoice.CARBON_BLUE -> ThemePreviewSpec(
        bg = MidnightCyanBg,
        card = MidnightCyanSurfaceElevated,
        primary = MidnightCyanPrimary,
        secondary = MidnightCyanSecondary,
        text = DarkOnSurface,
        subtitle = "Gelap • Studio Navy & Sian",
        isDark = true
    )
    AppThemeChoice.ROYAL_PURPLE -> ThemePreviewSpec(
        bg = ObsidianBg,
        card = ObsidianSurfaceElevated,
        primary = ObsidianPrimary,
        secondary = ObsidianSecondary,
        text = DarkOnSurface,
        subtitle = "Gelap • Charcoal & Lavender",
        isDark = true
    )
}

@Composable
fun FotoPressTheme(
    themeChoice: AppThemeChoice = AppThemeChoice.MINIMAL_LIGHT,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeChoice) {
        AppThemeChoice.MINIMAL_LIGHT -> DaylightPaperColorScheme
        AppThemeChoice.SUNSET_AMBER -> WarmLinenColorScheme
        AppThemeChoice.EMERALD_CYBERPUNK -> SagePastelColorScheme
        AppThemeChoice.CARBON_BLUE -> MidnightCyanColorScheme
        AppThemeChoice.ROYAL_PURPLE -> ObsidianSlateColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
