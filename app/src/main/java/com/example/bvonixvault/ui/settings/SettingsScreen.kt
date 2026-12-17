package com.example.bvonixvault.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.os.Build
import androidx.compose.runtime.LaunchedEffect
import com.example.bvonixvault.core.security.BiometricStatus
import com.example.bvonixvault.ui.components.BiometricFailure
import com.example.bvonixvault.ui.components.rememberBiometricPrompter
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.ThemeMode
import com.example.bvonixvault.ui.components.ChipRow
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.SettingRow
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.ToggleRow
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDestructiveButton
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultTextButton
import com.example.bvonixvault.ui.components.VaultDivider
import com.example.bvonixvault.ui.components.VaultFilterChip
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultTextField
import com.example.bvonixvault.ui.components.formatSize

class SettingsActions(
    val onOpenSecurity: () -> Unit,
    val onOpenStorage: () -> Unit,
    val onOpenBackup: () -> Unit,
    val onOpenImportExport: () -> Unit,
    val onOpenSecurityInfo: () -> Unit,
    val onOpenPrivacyInfo: () -> Unit,
)

@Composable
fun SettingsScreen(
    actions: SettingsActions,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val version = remember(context) {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
    Page(title = "Settings") {
        SectionHeader("Protection")
        VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            SettingRow(
                title = "Security",
                subtitle = "Auto-lock, clipboard, screenshots",
                leading = VaultIcons.ShieldCheck,
                onClick = actions.onOpenSecurity,
            )
            VaultDivider()
            SettingRow(
                title = "Storage",
                subtitle = "What's stored on this device",
                leading = VaultIcons.Storage,
                onClick = actions.onOpenStorage,
            )
        }
        SectionHeader("Appearance")
        VaultCard {
            ChipRow {
                ThemeMode.entries.forEach { mode ->
                    VaultFilterChip(
                        label = when (mode) {
                            ThemeMode.System -> "System"
                            ThemeMode.Light -> "Light"
                            ThemeMode.Dark -> "Dark"
                        },
                        selected = themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                    )
                }
            }
        }
        SectionHeader("Your data")
        VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            SettingRow(
                title = "Backup & Restore",
                subtitle = "Encrypted backup files you control",
                leading = VaultIcons.CloudUpload,
                onClick = actions.onOpenBackup,
            )
            VaultDivider()
            SettingRow(
                title = "Import / Export",
                subtitle = "Readable files or part of your vault",
                leading = VaultIcons.Swap,
                onClick = actions.onOpenImportExport,
            )
        }
        SectionHeader("About")
        VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            SettingRow(
                title = "How your data is protected",
                leading = VaultIcons.Shield,
                onClick = actions.onOpenSecurityInfo,
            )
            VaultDivider()
            SettingRow(
                title = "Privacy overview",
                leading = VaultIcons.Lock,
                onClick = actions.onOpenPrivacyInfo,
            )
        }
        if (version.isNotEmpty()) {
            Text(
                "Secure Vault $version \u00b7 Your data. Your device. Your control.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun autoLockLabel(minutes: Int): String = when {
    minutes < 0 -> "Never"
    minutes == 0 -> "Immediately"
    minutes == 1 -> "After 1 minute"
    else -> "After $minutes minutes"
}

private val autoLockChoices = listOf(0, 1, 5, 15, 30, -1)

@Composable
fun SecuritySettingsScreen(
    onBack: () -> Unit,
    onOpenSecurityInfo: () -> Unit,
    onOpenAppLock: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val allowCapture by viewModel.allowScreenCapture.collectAsStateWithLifecycle()
    val autoLock by viewModel.autoLockMinutes.collectAsStateWithLifecycle()
    val clearClipboard by viewModel.clearClipboard.collectAsStateWithLifecycle()
    val clearing by viewModel.clearing.collectAsStateWithLifecycle()
    var pickingAutoLock by rememberSaveable { mutableStateOf(false) }
    var confirmErase by rememberSaveable { mutableStateOf(false) }
    var deleteEarlier by rememberSaveable { mutableStateOf<Int?>(null) }
    var askRecoveryPassword by rememberSaveable { mutableStateOf(false) }
    var confirmDisableFingerprint by rememberSaveable { mutableStateOf(false) }
    val fingerprint by viewModel.fingerprint.collectAsStateWithLifecycle()
    val lockedAppCount = viewModel.lockedApps.collectAsStateWithLifecycle().value.size
    val prompter = rememberBiometricPrompter()
    LaunchedEffect(Unit) { viewModel.refreshFingerprint() }
    val hasRecoveryKey by viewModel.hasRecoveryKey.collectAsStateWithLifecycle()
    val recovery by viewModel.recovery.collectAsStateWithLifecycle()
    val passwordChange by viewModel.passwordChange.collectAsStateWithLifecycle()

    Page(
        title = "Security",
        onBack = onBack,
        toast = fingerprint.message ?: passwordChange.message,
        onToastDismiss = {
            viewModel.clearFingerprintMessage()
            viewModel.clearPasswordChangeMessage()
        },
    ) {
        SectionHeader("Always on")
        VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            AlwaysOnRow(
                title = "Vault encryption",
                subtitle = "Records, notes and documents are stored with AES-256-GCM.",
            )
            VaultDivider()
            AlwaysOnRow(
                title = "Backup encryption",
                subtitle = "Every backup is locked with its own passphrase.",
            )
            VaultDivider()
            AlwaysOnRow(
                title = "Master password",
                subtitle = "Required to open the vault. It can't be reset for you. A recovery key can stand in for it.",
            )
            VaultDivider()
            AlwaysOnRow(
                title = "Offline by default",
                subtitle = "No account is required. Internet is used only if you opt in to Google Drive backups.",
            )
        }

        SectionHeader("Optional protections")
        VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            SettingRow(
                title = "Auto-lock",
                subtitle = autoLockLabel(autoLock),
                leading = VaultIcons.Clock,
                onClick = { pickingAutoLock = true },
            )
            VaultDivider()
            SettingRow(
                title = "Fingerprint unlock",
                subtitle = when {
                    fingerprint.enabled && fingerprint.status == BiometricStatus.Available ->
                        "On. Opens the vault with your fingerprint. Your password still works. Adding a new fingerprint to the phone switches this off."
                    fingerprint.enabled ->
                        "On, but this phone can't check a fingerprint right now. Your password still works."
                    else -> when (fingerprint.status) {
                        BiometricStatus.Available -> "Off. Unlock with your fingerprint instead of typing the password."
                        BiometricStatus.NeedsNewerAndroid -> "Needs Android 11 or newer."
                        BiometricStatus.NoHardware -> "This phone has no fingerprint sensor the app can use for this."
                        BiometricStatus.NotEnrolled -> "Add a fingerprint in your phone's settings first, then come back."
                        BiometricStatus.TemporarilyUnavailable -> "The sensor isn't available right now. Try again later."
                    }
                },
                leading = VaultIcons.Fingerprint,
                trailing = {
                    StatusChip(
                        text = if (fingerprint.enabled) "On" else "Off",
                        tone = if (fingerprint.enabled) Tone.Success else Tone.Neutral,
                    )
                },
                onClick = if (fingerprint.enabled) {
                    { confirmDisableFingerprint = true }
                } else if (fingerprint.status == BiometricStatus.Available) {
                    { viewModel.askFingerprintPassword(true) }
                } else {
                    null
                },
            )
            VaultDivider()
            SettingRow(
                title = "Lock other apps",
                subtitle = if (lockedAppCount > 0) {
                    "$lockedAppCount locked. Each one asks for your fingerprint, phone lock or master password."
                } else {
                    "Ask for your fingerprint, phone lock or master password before apps like your gallery open."
                },
                leading = VaultIcons.Lock,
                onClick = onOpenAppLock,
            )
            VaultDivider()
            SettingRow(
                title = "Recovery key",
                subtitle = if (hasRecoveryKey) {
                    "Made. It lets you set a new master password if you forget it. Making a new one replaces it."
                } else {
                    "Not made yet. Without one, a forgotten password can't be recovered."
                },
                leading = VaultIcons.Shield,
                trailing = {
                    StatusChip(
                        text = if (hasRecoveryKey) "On" else "Off",
                        tone = if (hasRecoveryKey) Tone.Success else Tone.Neutral,
                    )
                },
                onClick = { askRecoveryPassword = true },
            )
            VaultDivider()
            ToggleRow(
                title = "Clear copied values",
                subtitle = "Copied passwords are removed from the clipboard after 30 seconds, while the app is running.",
                checked = clearClipboard,
                onCheckedChange = viewModel::setClearClipboard,
            )
            VaultDivider()
            ToggleRow(
                title = "Block screenshots",
                subtitle = "Hides the app in the recent-apps list and stops screenshots and screen recording.",
                checked = !allowCapture,
                onCheckedChange = { viewModel.setAllowScreenCapture(!it) },
            )
        }

        SectionHeader("Master password")
        VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            SettingRow(
                title = "Change master password",
                subtitle = "Updates the password that unlocks this vault. Your data is not erased.",
                leading = VaultIcons.Key,
                onClick = { viewModel.askChangePassword(true) },
            )
        }

        SettingRow(
            title = "How your data is protected",
            leading = VaultIcons.Info,
            onClick = onOpenSecurityInfo,
        )

        val earlierVaults by viewModel.earlierVaults.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { viewModel.refreshEarlier() }
        if (earlierVaults.isNotEmpty()) {
            SectionHeader("Earlier vaults")
            VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                earlierVaults.forEachIndexed { index, vault ->
                    if (index > 0) VaultDivider()
                    val date = java.text.DateFormat.getDateInstance().format(java.util.Date(vault.atMillis))
                    SettingRow(
                        title = "Set aside on $date",
                        subtitle = if (viewModel.isDeletable(vault)) {
                            "${formatSize(vault.bytes)}, still encrypted. It opens if you type its password on the lock screen."
                        } else {
                            "${formatSize(vault.bytes)}, still encrypted. It can be deleted a week after it was set aside, so a mistake can be undone."
                        },
                        trailing = {
                            if (viewModel.isDeletable(vault)) {
                                VaultTextButton(text = "Delete", onClick = { deleteEarlier = vault.slot })
                            }
                        },
                    )
                }
            }
        }

        SectionHeader("Danger zone")
        InfoBanner(
            tone = Tone.Danger,
            title = "Clear all vault data",
            text = "Deletes every record, note, document and your master password from this device. " +
                "Backups you saved elsewhere are not touched.",
            icon = VaultIcons.Warning,
        )
        VaultDestructiveButton(
            text = "Clear all vault data",
            onClick = { confirmErase = true },
            enabled = !clearing,
        )
    }

    if (pickingAutoLock) {
        VaultDialog(
            title = "Auto-lock",
            onDismiss = { pickingAutoLock = false },
            confirmLabel = "Done",
            dismissLabel = null,
            onConfirm = { pickingAutoLock = false },
        ) {
            DialogText("Lock the vault when you've been away from the app for:")
            autoLockChoices.forEach { minutes ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = autoLock == minutes,
                            onClick = { viewModel.setAutoLockMinutes(minutes) },
                            role = Role.RadioButton,
                        )
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = autoLock == minutes, onClick = null)
                    Text(autoLockLabel(minutes), style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (autoLock < 0) {
                Text(
                    "With auto-lock off, the vault stays open until you tap Lock now or the app is closed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
    if (fingerprint.askPassword) {
        FingerprintPasswordDialog(
            busy = fingerprint.busy,
            error = fingerprint.error,
            onConfirm = { password ->
                viewModel.beginFingerprint(password) { cipher ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        prompter.authenticate(
                            cipher = cipher,
                            title = "Turn on fingerprint unlock",
                            subtitle = "Touch the sensor to confirm",
                            negativeLabel = "Cancel",
                            onSuccess = viewModel::finishFingerprint,
                            onFailure = { failure ->
                                viewModel.abandonFingerprint(failure == BiometricFailure.Cancelled)
                            },
                        )
                    } else {
                        viewModel.abandonFingerprint(cancelled = false)
                    }
                }
            },
            onDismiss = { viewModel.askFingerprintPassword(false) },
        )
    }
    if (confirmDisableFingerprint) {
        VaultDialog(
            title = "Turn off fingerprint unlock?",
            onDismiss = { confirmDisableFingerprint = false },
            confirmLabel = "Turn off",
            onConfirm = {
                confirmDisableFingerprint = false
                viewModel.disableFingerprint()
            },
        ) {
            DialogText("You will use your master password to open the vault. You can turn this on again here.")
        }
    }
    recovery.code?.let { code ->
        RecoveryCodeDialog(
            code = code,
            onDone = {
                askRecoveryPassword = false
                viewModel.finishRecovery()
            },
        )
    }
    if (passwordChange.visible) {
        ChangePasswordDialog(
            busy = passwordChange.busy,
            error = passwordChange.error,
            onConfirm = viewModel::changeMasterPassword,
            onDismiss = { viewModel.askChangePassword(false) },
        )
    }
    if (askRecoveryPassword && recovery.code == null) {
        RecoveryPasswordDialog(
            replacing = hasRecoveryKey,
            busy = recovery.busy,
            error = recovery.error,
            onConfirm = viewModel::makeRecoveryKey,
            onDismiss = {
                askRecoveryPassword = false
                viewModel.finishRecovery()
            },
        )
    }
    deleteEarlier?.let { slot ->
        VaultDialog(
            title = "Delete this earlier vault?",
            onDismiss = { deleteEarlier = null },
            confirmLabel = "Delete it",
            destructive = true,
            onConfirm = {
                deleteEarlier = null
                viewModel.deleteEarlier(slot)
            },
        ) {
            DialogText(
                "Its records, notes, photos and documents are deleted from this phone. " +
                    "Nothing can open it afterwards, not even its old password.",
            )
        }
    }
    if (confirmErase) {
        EraseDialog(
            onDismiss = { confirmErase = false },
            onConfirm = {
                confirmErase = false
                viewModel.clearAll()
            },
        )
    }
}

@Composable
private fun AlwaysOnRow(title: String, subtitle: String) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        trailing = { StatusChip(text = "On", tone = Tone.Success) },
    )
}

@Composable
private fun EraseDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    VaultDialog(
        title = "Clear all vault data?",
        onDismiss = onDismiss,
        confirmLabel = "Delete everything",
        destructive = true,
        confirmEnabled = typed.trim() == "ERASE",
        onConfirm = onConfirm,
    ) {
        DialogText(
            "Every record, note and document on this device will be deleted, and so will your master password. " +
                "This can't be undone. Type ERASE to confirm.",
        )
        VaultTextField(
            value = typed,
            onValueChange = { typed = it },
            label = "Type ERASE",
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
fun StorageSettingsScreen(
    onBack: () -> Unit,
    onOpenSecurity: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshStorage() }

    Page(title = "Storage", onBack = onBack) {
        VaultCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Stored on this device",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                StatusChip(text = "Default", tone = Tone.Success)
            }
            Text(
                "${formatSize(storage.usage.totalBytes)} used by Secure Vault",
                style = MaterialTheme.typography.headlineSmall,
            )
            UsageBar(storage.usage.dataBytes, storage.usage.documentBytes)
            LegendRow("Records and notes", formatSize(storage.usage.dataBytes), primary = true)
            LegendRow("Documents", formatSize(storage.usage.documentBytes), primary = false)
        }
        SectionHeader("Where files go")
        VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            SettingRow(
                title = "Vault",
                subtitle = "Private app storage. Other apps can't read it, and Android backup is off.",
            )
            VaultDivider()
            SettingRow(
                title = "Backups and exports",
                subtitle = "You pick a folder each time you save one.",
            )
        }
        VaultCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Google Drive",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                StatusChip(text = "Optional")
            }
            Text(
                "Optional encrypted backups. Connect from Backup & Restore. Only ciphertext is uploaded.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionHeader("Maintenance")
        VaultCard {
            SettingRow(
                title = "Verify vault integrity",
                subtitle = when (storage.integrityOk) {
                    true -> "The vault file opened and passed its checks."
                    false -> "The vault file could not be read. Restore from a backup if this continues."
                    null -> if (storage.checking) "Checking\u2026" else "Decrypts the vault file and checks it hasn't been altered."
                },
                leading = VaultIcons.ShieldCheck,
                onClick = if (storage.checking) null else viewModel::verifyIntegrity,
            )
        }
        SettingRow(
            title = "Clear all vault data",
            subtitle = "In Security settings",
            leading = VaultIcons.Trash,
            onClick = onOpenSecurity,
        )
    }
}

@Composable
private fun UsageBar(dataBytes: Long, documentBytes: Long) {
    val total = dataBytes + documentBytes
    val shape = RoundedCornerShape(6.dp)
    if (total <= 0L) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        return
    }
    val dataWeight = (dataBytes / total.toFloat()).coerceIn(0.02f, 0.98f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(shape),
    ) {
        Box(
            modifier = Modifier
                .weight(dataWeight)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary),
        )
        Box(
            modifier = Modifier
                .weight(1f - dataWeight)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.tertiary),
        )
    }
}

@Composable
private fun LegendRow(label: String, value: String, primary: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary),
        )
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
