package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = CobaltIndigo,
    onPrimary = Color.White,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = DeepCobalt,
    secondary = SageEmerald,
    onSecondary = Color.White,
    secondaryContainer = SageContainer,
    onSecondaryContainer = DeepSage,
    tertiary = TerracottaAmber,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = DeepAmber,
    background = PaperBackground,
    onBackground = DeepInk,
    surface = AlabasterSurface,
    onSurface = DeepInk,
    surfaceVariant = SoftSandVariant,
    onSurfaceVariant = SlateMuted,
    outline = WarmBorder,
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = PeriwinkleLight,
    onPrimary = Color(0xFF0A1642),
    primaryContainer = PeriwinkleContainer,
    onPrimaryContainer = CobaltContainer,
    secondary = MintLight,
    onSecondary = Color(0xFF04291E),
    secondaryContainer = MintContainer,
    onSecondaryContainer = SageContainer,
    tertiary = GlowAmber,
    onTertiary = Color(0xFF331603),
    tertiaryContainer = GlowAmberContainer,
    onTertiaryContainer = AmberContainer,
    background = MidnightBackground,
    onBackground = IvoryInk,
    surface = CharcoalSurface,
    onSurface = IvoryInk,
    surfaceVariant = GraphiteVariant,
    onSurfaceVariant = SilverMuted,
    outline = DarkBorder,
    error = Color(0xFFFF8990),
    onError = Color(0xFF4F070E),
    errorContainer = Color(0xFF6B141D)
)

val StudyPulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun StudyPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudyPulseTypography,
        shapes = StudyPulseShapes,
        content = content
    )
}
