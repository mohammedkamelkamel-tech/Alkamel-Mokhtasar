package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AlKamelDarkColorScheme = darkColorScheme(
    primary = VibrantPurplePrimary,
    onPrimary = DeepPurpleBackground,
    primaryContainer = PurplePrimaryContainer,
    onPrimaryContainer = OnPurplePrimaryContainer,
    secondary = PurpleCyanAccent,
    onSecondary = DeepPurpleBackground,
    secondaryContainer = PurpleCyanContainer,
    onSecondaryContainer = OnPurpleCyanContainer,
    tertiary = OrchidTertiary,
    onTertiary = DeepPurpleBackground,
    tertiaryContainer = OrchidTertiaryContainer,
    onTertiaryContainer = OnOrchidTertiaryContainer,
    background = DeepPurpleBackground,
    onBackground = PurpleTextPrimary,
    surface = DeepPurpleSurface,
    onSurface = PurpleTextPrimary,
    surfaceVariant = MediumPurpleCard,
    onSurfaceVariant = PurpleTextSecondary,
    surfaceContainerLowest = DeepPurpleBackground,
    surfaceContainerLow = DeepPurpleSurface,
    surfaceContainer = MediumPurpleCard,
    surfaceContainerHigh = MediumPurpleElevated,
    surfaceContainerHighest = PurplePrimaryContainer,
    outline = PurpleOutline,
    error = VaultError,
    onError = DeepPurpleBackground,
    errorContainer = VaultErrorContainer,
    onErrorContainer = OnVaultErrorContainer,
)

private val AlKamelLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightSurface,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightSecondary,
    onSecondary = LightSurface,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightTextPrimary,
    tertiary = MediumPurpleButton,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
)

val AlKamelShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AlKamelTheme(
    darkTheme: Boolean = true,
    followSystemTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val useDark = if (followSystemTheme) isSystemInDarkTheme() else darkTheme
    val colorScheme = if (useDark) AlKamelDarkColorScheme else AlKamelLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AlKamelTypography,
        shapes = AlKamelShapes,
        content = content,
    )
}
