package com.example.bvonixvault.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.domain.model.BackupEntry
import com.example.bvonixvault.domain.model.DefaultCategories
import com.example.bvonixvault.domain.model.ThemeMode
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.ui.backup.StatusCard
import com.example.bvonixvault.ui.components.EmptyState
import com.example.bvonixvault.ui.components.LogoTile
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.SettingRow
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDivider
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.VaultTextButton
import com.example.bvonixvault.ui.components.vaultBackdrop
import com.example.bvonixvault.ui.gate.OnboardingScreen
import com.example.bvonixvault.ui.gate.SplashScreen
import com.example.bvonixvault.ui.home.HomeActions
import com.example.bvonixvault.ui.home.HomeContent
import com.example.bvonixvault.ui.home.HomeHeader
import com.example.bvonixvault.ui.home.HomeUiState
import com.example.bvonixvault.ui.home.PinnedItem
import com.example.bvonixvault.ui.theme.SecureVaultTheme
import com.example.bvonixvault.ui.theme.vault
import com.example.bvonixvault.ui.vault.VaultActions
import com.example.bvonixvault.ui.vault.VaultContent

/**
 * Android Studio Compose Previews for the main Bvonix Vault screens.
 *
 * Open this file, then use the Split / Design view to see the UI next to the code.
 * Screens that need Hilt ViewModels are shown as layout previews with sample content
 * that matches the real screens.
 */
private const val PHONE = "spec:width=360dp,height=800dp,dpi=440"

@Preview(name = "Splash · Dark", showBackground = true, device = PHONE)
@Composable
private fun SplashPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Dark) {
        SplashScreen()
    }
}

@Preview(name = "Welcome · Dark", showBackground = true, device = PHONE)
@Composable
private fun WelcomePreview() {
    // The welcome screen forces its own dark theme (Figma 01), so there is
    // only one variant to preview.
    OnboardingScreen(onGetStarted = {}, onRestore = {})
}

@Preview(name = "Unlock · Dark", showBackground = true, device = PHONE)
@Composable
private fun UnlockPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Dark) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            LogoTile(
                size = 72.dp,
                container = Color.White.copy(alpha = 0.10f),
                tint = MaterialTheme.vault.heroAccent,
            )
            Text("Welcome back", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Your vault is locked and encrypted.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VaultCard {
                Text("Master password", style = MaterialTheme.typography.labelLarge)
                Text("••••••••••••", style = MaterialTheme.typography.bodyLarge)
            }
            VaultPrimaryButton(text = "Unlock", onClick = {})
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.White.copy(alpha = 0.10f),
                contentColor = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VaultIcon(VaultIcons.Fingerprint, tint = MaterialTheme.vault.heroAccent, size = 24.dp)
                    Spacer(Modifier.size(10.dp))
                    Text("Unlock with fingerprint", style = MaterialTheme.typography.labelLarge)
                }
            }
            VaultTextButton(text = "Forgot password?", onClick = {})
            Spacer(Modifier.height(16.dp))
            Text(
                "AES-256-GCM · Argon2id · Works fully offline",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "Home · Light", showBackground = true, device = PHONE)
@Composable
private fun HomeLightPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Light) {
        HomeLayoutPreview()
    }
}

@Preview(name = "Home · Dark", showBackground = true, device = PHONE)
@Composable
private fun HomeDarkPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Dark) {
        HomeLayoutPreview()
    }
}

@Composable
internal fun HomeLayoutPreview() {
    val actions = HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    com.example.bvonixvault.ui.components.ScreenColumn(Modifier.vaultBackdrop()) {
        HomeHeader(actions.onLock)
        HomeContent(HomeUiState(loading = false, selfTestPassed = true, recordCount = 40,
            documentCount = 8, categoryCount = 7, storageBytes = 1288490188L,
            lastBackup = sampleBackup(), pinned = listOf(
                PinnedItem("1", "Travel notes", "Private Notes", "notelock", true),
                PinnedItem("2", "Reading list", "Private Notes", "notelock", true),
                PinnedItem("3", "Project ideas", "Private Notes", "notelock", true),
            )), actions)
    }
}

private fun sampleBackup() = BackupEntry("sample", System.currentTimeMillis(), "Local", "sample", 4120000, true)

@Preview(name = "My Vault · Light", showBackground = true, device = PHONE)
@Composable
private fun VaultLightPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Light) {
        VaultLayoutPreview()
    }
}

@Preview(name = "My Vault · Dark", showBackground = true, device = PHONE)
@Composable
private fun VaultDarkPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Dark) {
        VaultLayoutPreview()
    }
}

@Composable
internal fun VaultLayoutPreview() {
    val sample = VaultSnapshot.Empty.copy(categories = DefaultCategories.all)
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().vaultBackdrop()) {
        VaultContent(VaultDataState.Ready(sample), VaultActions({}, {}, {}, {}, {}, {}, {}, {}, {}), {})
    }
}

@Preview(name = "Photos & Videos · Empty", showBackground = true, device = PHONE)
@Composable
private fun MediaEmptyPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Light) {
        Page(title = "Photos & Videos", onBack = {}) {
            EmptyState(
                icon = VaultIcons.Image,
                title = "No photos or videos yet",
                body = "Open your gallery, choose as many as you like, and they are encrypted straight into the vault.",
            )
            VaultPrimaryButton(text = "Add photos", icon = VaultIcons.Image, onClick = {})
            VaultSecondaryButton(text = "Add videos", icon = VaultIcons.Video, onClick = {})
            VaultTextButton(text = "Use the Photo Picker instead (originals stay)", onClick = {})
        }
    }
}

@Preview(name = "Backup · Light", showBackground = true, device = PHONE)
@Composable
private fun BackupPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Light) {
        BackupLayoutPreview {}
    }
}

@Composable
internal fun BackupLayoutPreview(onAutomatic: (Boolean) -> Unit) {
    Page(title = "Backup & Restore", modifier = Modifier.vaultBackdrop()) {
        StatusCard(sampleBackup()) {
            VaultPrimaryButton(text = "Back up now to Drive", onClick = {})
        }
        SectionHeader("Google Drive")
        VaultCard {
            SettingRow("Connected", leading = VaultIcons.CloudUpload)
            com.example.bvonixvault.ui.backup.DriveControls(
                automatic = true, connected = true, busy = false,
                selection = "40 of 40 records · 8 of 8 files · 4 MB", onSelect = {}, onAutomatic = onAutomatic,
            )
        }
        SectionHeader("Local backup")
        VaultPrimaryButton(text = "Create encrypted file", onClick = {})
        VaultSecondaryButton(text = "Restore from a backup", onClick = {})
    }
}

@Preview(name = "Settings · Light", showBackground = true, device = PHONE)
@Composable
private fun SettingsLightPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Light) {
        SettingsLayoutPreview()
    }
}

@Preview(name = "Settings · Dark", showBackground = true, device = PHONE)
@Composable
private fun SettingsDarkPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Dark) {
        SettingsLayoutPreview()
    }
}

@Composable
private fun SettingsLayoutPreview() {
    Page(title = "Settings") {
        SectionHeader("Protection")
        VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            SettingRow(title = "Security", subtitle = "Auto-lock, clipboard, screenshots", leading = VaultIcons.ShieldCheck, onClick = {})
            VaultDivider()
            SettingRow(title = "Storage", subtitle = "What's stored on this device", leading = VaultIcons.Storage, onClick = {})
        }
        SectionHeader("Appearance")
        VaultCard {
            Text("System · Light · Dark", style = MaterialTheme.typography.bodyMedium)
        }
        SectionHeader("Your data")
        VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            SettingRow(title = "Backup & Restore", subtitle = "Encrypted backup files you control", leading = VaultIcons.CloudUpload, onClick = {})
            VaultDivider()
            SettingRow(title = "Import / Export", subtitle = "Readable files or part of your vault", leading = VaultIcons.Swap, onClick = {})
        }
        Text(
            "Bvonix Vault 1.0 · Your data. Your device. Your control.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(name = "Security · Light", showBackground = true, device = PHONE)
@Composable
private fun SecurityPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Light) {
        Page(title = "Security", onBack = {}) {
            SectionHeader("Always on")
            VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                SettingRow(title = "Vault encryption", subtitle = "AES-256-GCM", trailing = { StatusChip(text = "On", tone = Tone.Success) })
                VaultDivider()
                SettingRow(title = "Network use", subtitle = "Only for optional Google Drive backups", trailing = { StatusChip(text = "On", tone = Tone.Success) })
            }
            SectionHeader("Optional protections")
            VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                SettingRow(title = "Fingerprint unlock", subtitle = "Off. Unlock with your fingerprint.", leading = VaultIcons.Fingerprint, trailing = { StatusChip(text = "Off") })
                VaultDivider()
                SettingRow(title = "Lock other apps", subtitle = "Ask before gallery and other apps open", leading = VaultIcons.Lock)
                VaultDivider()
                SettingRow(title = "Recovery key", subtitle = "Not made yet", leading = VaultIcons.Shield, trailing = { StatusChip(text = "Off") })
            }
        }
    }
}

@Preview(name = "App lock cover", showBackground = true, device = PHONE)
@Composable
private fun AppLockCoverPreview() {
    SecureVaultTheme(themeMode = ThemeMode.Dark) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                VaultIcon(VaultIcons.Image, size = 36.dp)
            }
            Text("Gallery is locked", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Bvonix Vault is keeping this app closed until you prove it's you.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VaultPrimaryButton(text = "Unlock with fingerprint or phone lock", icon = VaultIcons.Fingerprint, onClick = {})
            VaultSecondaryButton(text = "Unlock with master password", onClick = {})
            VaultTextButton(text = "Go to home screen", onClick = {})
        }
    }
}
