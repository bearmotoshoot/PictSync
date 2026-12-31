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

private val CarbonBlueColorScheme = darkColorScheme(
    primary = ElectricBlueBright,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = ElectricCyan,
    onSecondary = Color(0xFF00363D),
    secondaryContainer = Color(0xFF0E4C56),
    onSecondaryContainer = Color(0xFFA5F3FC),
    tertiary = ElectricIndigo,
    onTertiary = Color(0xFFFFFFFF),
    background = CarbonBackground,
    onBackground = CarbonOnSurface,
    surface = CarbonSurface,
    onSurface = CarbonOnSurface,
    surfaceVariant = CarbonSurfaceElevated,
    onSurfaceVariant = CarbonOnSurfaceVariant,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = CarbonSurfaceElevated,
    surfaceContainerHigh = CarbonSurfaceHighest,
    outline = CarbonOutline,
    outlineVariant = CarbonOutlineVariant,
    error = StudioErrorDark
)

private val EmeraldCyberColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color(0xFF003822),
    primaryContainer = Color(0xFF054F35),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = EmeraldSecondary,
    onSecondary = Color(0xFF003822),
    secondaryContainer = Color(0xFF0E4C36),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = Color(0xFF059669),
    onTertiary = Color(0xFFFFFFFF),
    background = CyberBackground,
    onBackground = CarbonOnSurface,
    surface = CyberSurface,
    onSurface = CarbonOnSurface,
    surfaceVariant = CyberSurfaceElevated,
    onSurfaceVariant = CarbonOnSurfaceVariant,
    surfaceContainerLow = CyberSurface,
    surfaceContainer = CyberSurfaceElevated,
    surfaceContainerHigh = CyberSurfaceHighest,
    outline = CarbonOutline,
    outlineVariant = CarbonOutlineVariant,
    error = StudioErrorDark
)

private val SunsetAmberColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = Color(0xFF381C00),
    primaryContainer = Color(0xFF5E3000),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = AmberSecondary,
    onSecondary = Color(0xFF380000),
    secondaryContainer = Color(0xFF631414),
    onSecondaryContainer = Color(0xFFFECACA),
    tertiary = Color(0xFFD97706),
    onTertiary = Color(0xFFFFFFFF),
    background = SunsetBackground,
    onBackground = CarbonOnSurface,
    surface = SunsetSurface,
    onSurface = CarbonOnSurface,
    surfaceVariant = SunsetSurfaceElevated,
    onSurfaceVariant = CarbonOnSurfaceVariant,
    surfaceContainerLow = SunsetSurface,
    surfaceContainer = SunsetSurfaceElevated,
    surfaceContainerHigh = SunsetSurfaceHighest,
    outline = CarbonOutline,
    outlineVariant = CarbonOutlineVariant,
    error = StudioErrorDark
)

private val RoyalPurpleColorScheme = darkColorScheme(
    primary = PurplePrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF4C1D95),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = PurpleSecondary,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF831843),
    onSecondaryContainer = Color(0xFFFCE7F3),
    tertiary = Color(0xFF6D28D9),
    onTertiary = Color(0xFFFFFFFF),
    background = PurpleBackground,
    onBackground = CarbonOnSurface,
    surface = PurpleSurface,
    onSurface = CarbonOnSurface,
    surfaceVariant = PurpleSurfaceElevated,
    onSurfaceVariant = CarbonOnSurfaceVariant,
    surfaceContainerLow = PurpleSurface,
    surfaceContainer = PurpleSurfaceElevated,
    surfaceContainerHigh = PurpleSurfaceHighest,
    outline = CarbonOutline,
    outlineVariant = CarbonOutlineVariant,
    error = StudioErrorDark
)

private val LightColorScheme = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0D9488),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = ElectricIndigo,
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

@Composable
fun FotoPressTheme(
    themeChoice: AppThemeChoice = AppThemeChoice.CARBON_BLUE,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeChoice) {
        AppThemeChoice.CARBON_BLUE -> CarbonBlueColorScheme
        AppThemeChoice.EMERALD_CYBERPUNK -> EmeraldCyberColorScheme
        AppThemeChoice.SUNSET_AMBER -> SunsetAmberColorScheme
        AppThemeChoice.ROYAL_PURPLE -> RoyalPurpleColorScheme
        AppThemeChoice.MINIMAL_LIGHT -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
