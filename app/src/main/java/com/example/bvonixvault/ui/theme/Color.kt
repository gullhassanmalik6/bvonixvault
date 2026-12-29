package com.example.bvonixvault.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand palette from the Bvonix Vault design system.
val Ink = Color(0xFF201915)
val Espresso = Color(0xFF191410)
val Cocoa = Color(0xFF675549)
val Cream = Color(0xFFFFF8F2)
val Ember = Color(0xFFBA4400)
val Citrus = Color(0xFFD34E00)
val Tangerine = Color(0xFFFF850D)
val Apricot = Color(0xFFFFB475)

/**
 * Roles that Material 3 does not define: success, warning, the highlighted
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
    hero = Color(0xFFFFF1DF),
    onHero = Ink,
    onHeroVariant = Cocoa,
    heroAccent = Ember,
    heroGradientEnd = Color(0xFFFFD1A5),
    iconTile = Color(0xFFFFE7CF),
    onIconTile = Citrus,
    divider = Color(0xFFF2DFCF),
)

val DarkVaultColors = VaultColors(
    success = Color(0xFF4ADE80),
    successContainer = Color(0xFF12301F),
    onSuccessContainer = Color(0xFFBBF7D0),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF33270F),
    onWarningContainer = Color(0xFFFDE68A),
    hero = Color(0xFF392418),
    onHero = Color(0xFFFFF4EC),
    onHeroVariant = Color(0xFFE1C9B6),
    heroAccent = Apricot,
    heroGradientEnd = Color(0xFF593015),
    iconTile = Color(0xFF512E15),
    onIconTile = Apricot,
    divider = Color(0xFF514036),
)

val LocalVaultColors = staticCompositionLocalOf { LightVaultColors }

val MaterialTheme.vault: VaultColors
    @Composable
    @ReadOnlyComposable
    get() = LocalVaultColors.current
