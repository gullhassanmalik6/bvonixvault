package com.example.bvonixvault.ui.gate

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.domain.model.ThemeMode
import com.example.bvonixvault.ui.components.LogoTile
import com.example.bvonixvault.ui.components.ScreenColumn
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultTextButton
import com.example.bvonixvault.ui.theme.Navy900
import com.example.bvonixvault.ui.theme.SecureVaultTheme
import com.example.bvonixvault.ui.theme.Teal700
import com.example.bvonixvault.ui.theme.vault

private data class BenefitPill(val icon: ImageVector, val text: String)

private val benefitPills = listOf(
    BenefitPill(VaultIcons.Lock, "AES-256-GCM encryption, Argon2id key"),
    // Copy fix (2026-12-18): launch-ready's "No internet. No accounts, no ads" is
    // no longer true on main — the app holds the INTERNET permission for the
    // optional, user-started Google Drive backup. The vault itself is fully
    // local and works offline, and there are no ads, so the pill says exactly
    // that. Kept short so it does not clip (Figma fix).
    BenefitPill(VaultIcons.Globe, "Works offline. No ads"),
    BenefitPill(VaultIcons.Fingerprint, "Fingerprint unlock and a recovery key"),
)

private val PillTile = Color(0xFFE3F3F0)

/** The welcome screen is always dark, like the splash and unlock screens (Figma 01). */
@Composable
fun OnboardingScreen(
    onGetStarted: () -> Unit,
    onRestore: () -> Unit = {},
    onLearnAboutSecurity: () -> Unit = {},
    onPrivacyOverview: () -> Unit = {},
) {
    SecureVaultTheme(themeMode = ThemeMode.Dark) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(MaterialTheme.vault.hero, MaterialTheme.vault.heroGradientEnd),
                    ),
                )
                .safeDrawingPadding(),
        ) {
            // Decorative circles, as in the Figma welcome screen.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 70.dp, y = (-50).dp)
                    .size(190.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.vault.heroAccent.copy(alpha = 0.10f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-60).dp, y = 70.dp)
                    .size(170.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.vault.heroAccent.copy(alpha = 0.08f)),
            )
            ScreenColumn {
                Spacer(Modifier.height(40.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LogoTile(
                        size = 88.dp,
                        container = Color.White.copy(alpha = 0.10f),
                        tint = MaterialTheme.vault.heroAccent,
                    )
                }
                Text(
                    text = "Secure Vault",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.vault.onHero,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { heading() },
                )
                Text(
                    text = "Your passwords, notes, documents and photos \u2014 encrypted on this phone only.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.vault.onHeroVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                var pillsVisible by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { pillsVisible = true }
                AnimatedVisibility(
                    visible = pillsVisible,
                    enter = fadeIn(animationSpec = tween(450)) +
                        slideInVertically(animationSpec = tween(450)) { it / 8 },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        benefitPills.forEach { pill -> BenefitPillRow(pill) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                VaultPrimaryButton(text = "Get started", onClick = onGetStarted)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VaultTextButton(text = "Learn about security", onClick = onLearnAboutSecurity)
                    Text(
                        text = "\u00b7",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.vault.onHeroVariant,
                    )
                    VaultTextButton(text = "Privacy overview", onClick = onPrivacyOverview)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    VaultTextButton(text = "I already have a backup", onClick = onRestore)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun BenefitPillRow(pill: BenefitPill) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color.White,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PillTile),
                contentAlignment = Alignment.Center,
            ) {
                VaultIcon(pill.icon, tint = Teal700, size = 22.dp)
            }
            Text(
                text = pill.text,
                style = MaterialTheme.typography.titleSmall,
                color = Navy900,
            )
        }
    }
}
