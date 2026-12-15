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
    primary = Mint400,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF123C3B),
    onPrimaryContainer = Color(0xFF99F6E4),
    secondary = Color(0xFF9AA9BD),
    onSecondary = Navy950,
    background = Navy950,
    onBackground = Color(0xFFE8EDF4),
    surface = Color(0xFF111C2E),
    onSurface = Color(0xFFE8EDF4),
    surfaceVariant = Color(0xFF1A2740),
    onSurfaceVariant = Color(0xFF9AA9BD),
    surfaceContainerLowest = Color(0xFF0D1626),
    surfaceContainerLow = Color(0xFF101A2B),
    surfaceContainer = Color(0xFF111C2E),
    surfaceContainerHigh = Color(0xFF16233A),
    surfaceContainerHighest = Color(0xFF1A2740),
    outline = Color(0xFF6B7C95),
    outlineVariant = Color(0xFF223049),
    error = Color(0xFFF97066),
    onError = Color(0xFF410E0B),
    errorContainer = Color(0xFF3D1612),
    onErrorContainer = Color(0xFFFDA29B),
    scrim = Color(0xFF000000),
)

private val LightColors = lightColorScheme(
    primary = Teal700,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3F3F0),
    onPrimaryContainer = Color(0xFF0B4F49),
    secondary = Slate600,
    onSecondary = Color(0xFFFFFFFF),
    background = Mist50,
    onBackground = Navy900,
    surface = Color(0xFFFFFFFF),
    onSurface = Navy900,
    surfaceVariant = Color(0xFFEEF2F6),
    onSurfaceVariant = Slate600,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F4F8),
    surfaceContainerHighest = Color(0xFFEEF2F6),
    outline = Color(0xFF8493A6),
    outlineVariant = Color(0xFFE3E8EF),
    error = Color(0xFFB42318),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A1A12),
    scrim = Navy900,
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
