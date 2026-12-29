package com.example.bvonixvault.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.bvonixvault.domain.model.ThemeMode

private val DarkColors = darkColorScheme(
    primary = Apricot,
    tertiary = Color(0xFFFFD195),
    onTertiary = Espresso,
    onPrimary = Color(0xFF391800),
    primaryContainer = Color(0xFF632C09),
    onPrimaryContainer = Color(0xFFFFDABD),
    secondaryContainer = Color(0xFF653715),
    onSecondaryContainer = Color(0xFFFFE6CC),
    secondary = Color(0xFFD9C4B6),
    onSecondary = Espresso,
    background = Espresso,
    onBackground = Color(0xFFFFF4EC),
    surface = Color(0xFF251E19),
    onSurface = Color(0xFFFFF4EC),
    surfaceVariant = Color(0xFF382C24),
    onSurfaceVariant = Color(0xFFD9C4B6),
    surfaceContainerLowest = Color(0xFF16100D),
    surfaceContainerLow = Color(0xFF201914),
    surfaceContainer = Color(0xFF251E19),
    surfaceContainerHigh = Color(0xFF312620),
    surfaceContainerHighest = Color(0xFF382C24),
    outline = Color(0xFFA98D79),
    outlineVariant = Color(0xFF514036),
    error = Color(0xFFF97066),
    onError = Color(0xFF410E0B),
    errorContainer = Color(0xFF3D1612),
    onErrorContainer = Color(0xFFFDA29B),
    scrim = Color(0xFF000000),
)

private val LightColors = lightColorScheme(
    primary = Ember,
    tertiary = Color(0xFF815321),
    onTertiary = Color.White,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE7CF),
    onPrimaryContainer = Color(0xFF763000),
    secondaryContainer = Color(0xFFFFE6CC),
    onSecondaryContainer = Color(0xFF602908),
    secondary = Cocoa,
    onSecondary = Color(0xFFFFFFFF),
    background = Cream,
    onBackground = Ink,
    surface = Color(0xFFFFFFFF),
    onSurface = Ink,
    surfaceVariant = Color(0xFFF9EEE6),
    onSurfaceVariant = Cocoa,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF5EC),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFCEFE3),
    surfaceContainerHighest = Color(0xFFF9EEE6),
    outline = Color(0xFF977965),
    outlineVariant = Color(0xFFF2DFCF),
    error = Color(0xFFB42318),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A1A12),
    scrim = Ink,
)

@Composable
fun SecureVaultTheme(
    themeMode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
        ThemeMode.System -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(
        LocalVaultColors provides if (dark) DarkVaultColors else LightVaultColors,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = VaultTypography,
            shapes = VaultShapes,
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                content = content,
            )
        }
    }
}
