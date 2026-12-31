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

private val MatchaJadeColorScheme = darkColorScheme(
    primary = JadePrimary,
    onPrimary = Color(0xFF022B1B),
    primaryContainer = Color(0xFF0A4732),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = JadeSecondary,
    onSecondary = Color(0xFF032D2B),
    secondaryContainer = Color(0xFF104945),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = JadeTertiary,
    onTertiary = Color(0xFF332100),
    background = JadeBg,
    onBackground = DarkOnSurface,
    surface = JadeSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = JadeSurfaceElevated,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = JadeSurface,
    surfaceContainer = JadeSurfaceElevated,
    surfaceContainerHigh = JadeSurfaceHighest,
    outline = Color(0xFF28483D),
    outlineVariant = Color(0xFF1A3229),
    error = StudioErrorDark
)

private val WarmTerracottaColorScheme = darkColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color(0xFF331D00),
    primaryContainer = Color(0xFF573307),
    onPrimaryContainer = Color(0xFFFEF3C7),
    secondary = TerracottaSecondary,
    onSecondary = Color(0xFF3D0612),
    secondaryContainer = Color(0xFF61192A),
    onSecondaryContainer = Color(0xFFFFE4E6),
    tertiary = TerracottaTertiary,
    onTertiary = Color(0xFF042437),
    background = TerracottaBg,
    onBackground = DarkOnSurface,
    surface = TerracottaSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = TerracottaSurfaceElevated,
    onSurfaceVariant = Color(0xFFCBB8AE),
    surfaceContainerLow = TerracottaSurface,
    surfaceContainer = TerracottaSurfaceElevated,
    surfaceContainerHigh = TerracottaSurfaceHighest,
    outline = Color(0xFF533A2E),
    outlineVariant = Color(0xFF35241C),
    error = StudioErrorDark
)

private val NordicVioletColorScheme = darkColorScheme(
    primary = VioletPrimary,
    onPrimary = Color(0xFF1D0D4A),
    primaryContainer = Color(0xFF3E247A),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = VioletSecondary,
    onSecondary = Color(0xFF3F0724),
    secondaryContainer = Color(0xFF671943),
    onSecondaryContainer = Color(0xFFFCE7F3),
    tertiary = VioletTertiary,
    onTertiary = Color(0xFF042437),
    background = VioletBg,
    onBackground = DarkOnSurface,
    surface = VioletSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = VioletSurfaceElevated,
    onSurfaceVariant = Color(0xFFB3ABC9),
    surfaceContainerLow = VioletSurface,
    surfaceContainer = VioletSurfaceElevated,
    surfaceContainerHigh = VioletSurfaceHighest,
    outline = Color(0xFF423663),
    outlineVariant = Color(0xFF2B2242),
    error = StudioErrorDark
)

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
    val subtitle: String
)

fun themePreviewSpec(choice: AppThemeChoice): ThemePreviewSpec = when (choice) {
    AppThemeChoice.CARBON_BLUE -> ThemePreviewSpec(
        bg = MidnightCyanBg,
        card = MidnightCyanSurfaceElevated,
        primary = MidnightCyanPrimary,
        secondary = MidnightCyanSecondary,
        text = DarkOnSurface,
        subtitle = "Gelap Navy & Sian"
    )
    AppThemeChoice.EMERALD_CYBERPUNK -> ThemePreviewSpec(
        bg = JadeBg,
        card = JadeSurfaceElevated,
        primary = JadePrimary,
        secondary = JadeSecondary,
        text = DarkOnSurface,
        subtitle = "Gelap Hijau Botani"
    )
    AppThemeChoice.SUNSET_AMBER -> ThemePreviewSpec(
        bg = TerracottaBg,
        card = TerracottaSurfaceElevated,
        primary = TerracottaPrimary,
        secondary = TerracottaSecondary,
        text = DarkOnSurface,
        subtitle = "Hangat Emas & Koral"
    )
    AppThemeChoice.ROYAL_PURPLE -> ThemePreviewSpec(
        bg = VioletBg,
        card = VioletSurfaceElevated,
        primary = VioletPrimary,
        secondary = VioletSecondary,
        text = DarkOnSurface,
        subtitle = "Obsidian Lavender"
    )
    AppThemeChoice.MINIMAL_LIGHT -> ThemePreviewSpec(
        bg = LightBackground,
        card = LightSurface,
        primary = LightSapphirePrimary,
        secondary = LightTealSecondary,
        text = LightOnSurface,
        subtitle = "Terang Bersih"
    )
}

@Composable
fun FotoPressTheme(
    themeChoice: AppThemeChoice = AppThemeChoice.CARBON_BLUE,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeChoice) {
        AppThemeChoice.CARBON_BLUE -> MidnightCyanColorScheme
        AppThemeChoice.EMERALD_CYBERPUNK -> MatchaJadeColorScheme
        AppThemeChoice.SUNSET_AMBER -> WarmTerracottaColorScheme
        AppThemeChoice.ROYAL_PURPLE -> NordicVioletColorScheme
        AppThemeChoice.MINIMAL_LIGHT -> DaylightPaperColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
