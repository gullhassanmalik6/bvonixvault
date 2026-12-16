package com.example.bvonixvault.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand palette from the Secure Vault design system.
val Navy900 = Color(0xFF0B1A2F)
val Navy950 = Color(0xFF0A1220)
val Slate600 = Color(0xFF5B6B80)
val Mist50 = Color(0xFFF5F7FA)
val Teal700 = Color(0xFF0F766E)
val Emerald500 = Color(0xFF14B8A6)
val Mint400 = Color(0xFF2DD4BF)

/**
 * Roles that Material 3 does not define: success, warning, the navy hero
 * surface, and icon tiles. Colour is never the only signal for these roles.
 * Each one is paired with text or an icon at the call site.
 */
@Immutable
class VaultColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val hero: Color,
    val onHero: Color,
    val onHeroVariant: Color,
    val heroAccent: Color,
    val heroGradientEnd: Color,
    val iconTile: Color,
    val onIconTile: Color,
    val divider: Color,
)

val LightVaultColors = VaultColors(
    success = Color(0xFF15803D),
    successContainer = Color(0xFFDCFCE7),
    onSuccessContainer = Color(0xFF14532D),
    warning = Color(0xFFB45309),
    warningContainer = Color(0xFFFEF3E2),
    onWarningContainer = Color(0xFF7A3B05),
    hero = Navy900,
    onHero = Color(0xFFFFFFFF),
    onHeroVariant = Color(0xFFB8C4D6),
    heroAccent = Mint400,
    heroGradientEnd = Teal700,
    iconTile = Color(0xFFE3F3F0),
    onIconTile = Teal700,
    divider = Color(0xFFE3E8EF),
)

val DarkVaultColors = VaultColors(
    success = Color(0xFF4ADE80),
    successContainer = Color(0xFF12301F),
    onSuccessContainer = Color(0xFFBBF7D0),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF33270F),
    onWarningContainer = Color(0xFFFDE68A),
    hero = Color(0xFF16263D),
    onHero = Color(0xFFE8EDF4),
    onHeroVariant = Color(0xFFB8C4D6),
    heroAccent = Mint400,
    heroGradientEnd = Color(0xFF0B3B39),
    iconTile = Color(0xFF12302F),
    onIconTile = Mint400,
    divider = Color(0xFF223049),
)

val LocalVaultColors = staticCompositionLocalOf { LightVaultColors }

val MaterialTheme.vault: VaultColors
    @Composable
    @ReadOnlyComposable
    get() = LocalVaultColors.current
