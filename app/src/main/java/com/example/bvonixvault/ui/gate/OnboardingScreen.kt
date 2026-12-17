package com.example.bvonixvault.ui.gate

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.ui.components.LogoTile
import com.example.bvonixvault.ui.components.ScreenColumn
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.VaultTextButton
import com.example.bvonixvault.ui.theme.vault

private data class Benefit(val title: String, val body: String)

private val benefits = listOf(
    Benefit("Under your control", "Nothing leaves your device unless you choose to export it."),
    Benefit("Encrypted by default", "Records are locked with a key that only your master password can open."),
    Benefit("No account required", "No sign-up and no email. Internet is optional, only for Google Drive backups you start."),
    Benefit("Optional backup", "Save an encrypted backup file whenever you want, and keep it where you choose."),
    Benefit("Local-first", "The vault works fully offline."),
)

@Composable
fun OnboardingScreen(
    onGetStarted: () -> Unit,
    onRestore: () -> Unit = {},
    onLearnAboutSecurity: () -> Unit = {},
    onPrivacyOverview: () -> Unit = {},
) {
    ScreenColumn(modifier = Modifier.safeDrawingPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LogoTile(size = 32.dp, container = MaterialTheme.colorScheme.onBackground, tint = MaterialTheme.colorScheme.background)
            Text(
                text = "  Secure Vault",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(MaterialTheme.shapes.large)
                .background(
                    Brush.linearGradient(
                        listOf(MaterialTheme.vault.hero, MaterialTheme.vault.heroGradientEnd),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VaultIcon(VaultIcons.ShieldCheck, tint = MaterialTheme.vault.heroAccent, size = 64.dp)
                VaultIcon(VaultIcons.Phone, tint = MaterialTheme.vault.onHero, size = 64.dp)
            }
        }
        Text(
            text = "Your data stays yours.",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        Text(
            text = "Secure Vault encrypts your private information and keeps it on this device.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        var benefitsVisible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { benefitsVisible = true }
        AnimatedVisibility(
            visible = benefitsVisible,
            enter = fadeIn(animationSpec = tween(450)) +
                slideInVertically(animationSpec = tween(450)) { it / 8 },
        ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            benefits.forEach { benefit ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        VaultIcon(VaultIcons.Check, tint = MaterialTheme.colorScheme.onPrimary, size = 16.dp)
                    }
                    Column {
                        Text(benefit.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            benefit.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        }
        Spacer(Modifier.height(4.dp))
        VaultPrimaryButton(text = "Get started", onClick = onGetStarted)
        VaultSecondaryButton(
            text = "I already have a backup",
            onClick = onRestore,
            icon = VaultIcons.CloudUpload,
        )
        VaultSecondaryButton(
            text = "Learn about security",
            onClick = onLearnAboutSecurity,
            icon = VaultIcons.Info,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            VaultTextButton(text = "Privacy overview", onClick = onPrivacyOverview)
        }
        Spacer(Modifier.height(16.dp))
    }
}
