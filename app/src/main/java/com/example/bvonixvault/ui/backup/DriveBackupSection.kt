package com.example.bvonixvault.ui.backup

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.data.drive.DriveBackupFile
import com.example.bvonixvault.data.drive.forDrive
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.IconTile
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.SettingRow
import com.example.bvonixvault.ui.components.ToggleRow
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultDivider
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.VaultTextButton
import com.example.bvonixvault.ui.components.formatSize
import com.example.bvonixvault.ui.vault.countLabel

/**
 * Optional Google Drive backups on the Backup screen. Encrypts on the phone first; only ciphertext
 * goes to Drive's app-data folder.
 */
@Composable
fun DriveBackupSection(
    snapshot: VaultSnapshot,
    onOpenRestore: () -> Unit,
    viewModel: DriveBackupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(options.verifiedAt) {
        if (options.verifiedAt > 0 && state.connected && !state.busy) {
            context.findActivity()?.let { viewModel.refresh(it) }
        }
    }
    val activity = context.findActivity()
    var askPassphrase by rememberSaveable { mutableStateOf(false) }
    var enabling by rememberSaveable { mutableStateOf(false) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<DriveBackupFile?>(null) }
    var showPermissionDialog by rememberSaveable { mutableStateOf(false) }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val host = activity
        if (host == null) {
            viewModel.dismissConsent()
            return@rememberLauncherForActivityResult
        }
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onConsentResult(host, result.data)
        } else {
            viewModel.dismissConsent(cancelledByUser = true)
        }
    }

    LaunchedEffect(state.pendingConsent) {
        val pending = state.pendingConsent ?: return@LaunchedEffect
        viewModel.expectExternalScreen()
        runCatching {
            consentLauncher.launch(IntentSenderRequest.Builder(pending).build())
        }.onFailure {
            viewModel.dismissConsent(cancelledByUser = false)
            // Force a visible message if Google's screen could not open.
            viewModel.connectFailedFallback(
                "Google Drive permission screen could not open. Update Google Play services and try again.",
            )
        }
    }

    StatusCard(snapshot.backups.maxByOrNull { it.createdAt }) {
        if (state.connected) {
            VaultPrimaryButton(text = "Back up now to Drive", enabled = !state.busy && options.ready,
                onClick = { enabling = false; askPassphrase = true })
        } else {
            VaultPrimaryButton(text = "Connect Google Drive", icon = VaultIcons.CloudUpload,
                enabled = !state.busy, onClick = { showPermissionDialog = true })
        }
    }
    SectionHeader("Google Drive")
    VaultCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(VaultIcons.CloudUpload)
            Column(Modifier.weight(1f)) {
                Text(if (state.connected) "Connected" else "Optional cloud backup",
                    style = MaterialTheme.typography.titleSmall)
                Text(if (state.connected) "Encrypted in your private Drive folder."
                    else "Use a Google account and internet connection to back up or restore. Your passphrase stays private.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (state.busy) {
            Text(
                state.progress?.let { "Preparing files: ${it.done + 1} of ${it.total}\u2026" }
                    ?: "Working with Google Drive\u2026",
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (options.ready) {
            val selected = remember(snapshot, options.excluded) { snapshot.forDrive(options.excluded) }
            DriveControls(
                automatic = options.automatic,
                connected = state.connected,
                busy = state.busy,
                selection = "${selected.records.size} of ${snapshot.records.size} records · " +
                    "${selected.documents.size} of ${snapshot.documents.size} files · " +
                    formatSize(selected.documents.sumOf { it.sizeBytes }),
                onSelect = { selecting = true },
                onAutomatic = { enabled ->
                    if (enabled) {
                        enabling = true
                        askPassphrase = true
                    } else viewModel.stopAuto()
                },
            )
            if (options.status.isNotBlank()) Text(options.status, style = MaterialTheme.typography.bodyMedium)
            if (options.verifiedAt > 0) Text("Last automatic check · " + com.example.bvonixvault.ui.components.formatDateTime(options.verifiedAt))
            if (options.automatic) {
                VaultSecondaryButton(text = "Back up now on unmetered network", enabled = !state.busy, onClick = viewModel::retryAuto)
            }
        } else if (options.status.isNotBlank()) Text(options.status)
        if (state.connected) {
            VaultSecondaryButton(
                text = "Refresh Drive list",
                enabled = !state.busy,
                onClick = {
                    val host = activity
                    if (host == null) {
                        viewModel.connectFailedFallback("Open Bvonix Vault fully, then try again.")
                    } else {
                        viewModel.refresh(host)
                    }
                },
            )
            if (state.files.isEmpty()) {
                Text(
                    "No Bvonix Vault backups in Drive yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "${countLabel(state.files.size, "backup")} on Drive",
                    style = MaterialTheme.typography.titleSmall,
                )
                state.files.forEach { file ->
                    DriveFileRow(
                        file = file,
                        enabled = !state.busy,
                        onRestore = {
                            viewModel.downloadForRestore(file) { onOpenRestore() }
                        },
                        onDelete = { confirmDelete = file },
                    )
                }
            }
            VaultTextButton(text = "Disconnect", onClick = viewModel::disconnect, enabled = !state.busy)
        }
    }

    state.message?.let { message ->
        InfoBanner(
            tone = if (message.contains("not granted", ignoreCase = true) ||
                message.contains("could not", ignoreCase = true) ||
                message.contains("not set up", ignoreCase = true)
            ) {
                Tone.Warning
            } else {
                Tone.Neutral
            },
            text = message,
        )
    }

    if (showPermissionDialog) {
        VaultDialog(
            title = "Allow Google Drive access?",
            onDismiss = { showPermissionDialog = false },
            confirmLabel = "Continue",
            onConfirm = {
                showPermissionDialog = false
                val host = activity
                if (host == null) {
                    viewModel.connectFailedFallback(
                        "Bvonix Vault could not open Google's permission screen from here. " +
                            "Leave this screen and open Backup & Restore again.",
                    )
                } else {
                    viewModel.expectExternalScreen()
                    viewModel.connect(host)
                }
            },
        ) {
            DialogText(
                "Bvonix Vault will ask Google for permission to store encrypted backup files in " +
                    "this app's private Drive folder only.\n\n" +
                    "• Your master password and backup passphrase stay on this phone.\n" +
                    "• Google never receives unlocked vault contents.\n" +
                    "• You can disconnect anytime. Local backups are unchanged.\n\n" +
                    "Next, Google will show its account and permission screen.",
            )
        }
    }

    if (selecting) {
        DriveItemPicker(snapshot, options, state.busy, viewModel::toggle) { selecting = false }
    }
    if (askPassphrase) {
        NewPassphraseDialog(
            title = if (enabling) "Protect automatic backups" else "Protect this Drive backup",
            confirmLabel = if (enabling) "Enable automatic backup" else "Upload to Drive",
            rejection = viewModel::rejection,
            strength = viewModel::strength,
            onDismiss = { askPassphrase = false },
            onConfirm = { passphrase ->
                askPassphrase = false
                viewModel.submit(passphrase, enabling)
            },
        )
    }
    confirmDelete?.let { file ->
        VaultDialog(
            title = "Remove from Google Drive?",
            onDismiss = { confirmDelete = null },
            confirmLabel = "Remove",
            destructive = true,
            onConfirm = {
                confirmDelete = null
                viewModel.deleteRemote(file)
            },
        ) {
            DialogText("${file.name} will be deleted from this app's Drive folder. Local copies are not affected.")
        }
    }
}

@Composable
private fun DriveFileRow(
    file: DriveBackupFile,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(if (file.name.startsWith("Auto-")) "Automatic backup" else file.name,
            style = MaterialTheme.typography.titleSmall)
        Text(
            buildString {
                append(formatSize(file.sizeBytes))
                file.modifiedTime?.let { append(" · "); append(it.take(16).replace("T", " ") + " UTC") }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VaultTextButton(text = "Restore", onClick = onRestore, enabled = enabled)
            VaultTextButton(text = "Delete", onClick = onDelete, enabled = enabled)
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}


@Composable
internal fun DriveControls(
    automatic: Boolean,
    connected: Boolean,
    busy: Boolean,
    selection: String,
    onSelect: () -> Unit,
    onAutomatic: (Boolean) -> Unit,
) {
    if (connected || automatic) {
        VaultDivider()
        ToggleRow(
            title = "Automatic backup",
            checked = automatic,
            enabled = !busy,
            onCheckedChange = onAutomatic,
            subtitle = if (automatic) "Updates on an unmetered network. Keeps the latest two copies."
                else "Prepares changes while unlocked. Uploads can finish while locked on an unmetered network. Keep your backup passphrase safe.",
        )
    }
    VaultDivider()
    SettingRow(
        title = "Selected items",
        subtitle = selection,
        leading = VaultIcons.Grid,
        onClick = if (busy) null else onSelect,
    )
}
