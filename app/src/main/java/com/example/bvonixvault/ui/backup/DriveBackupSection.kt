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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.data.drive.DriveBackupFile
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.IconTile
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDialog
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
    val context = LocalContext.current
    val activity = context.findActivity()
    var askPassphrase by rememberSaveable { mutableStateOf(false) }
    var includeMedia by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf<DriveBackupFile?>(null) }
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

    VaultCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(VaultIcons.CloudCheck)
            Column(modifier = Modifier.weight(1f)) {
                Text("Google Drive", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (state.connected) {
                        "Connected. Backups stay in this app's private Drive folder, encrypted with your passphrase."
                    } else {
                        "Optional. Uploads only encrypted backup files. Secure Vault still works fully offline."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusChip(
                text = if (state.connected) "On" else "Optional",
                tone = if (state.connected) Tone.Success else Tone.Neutral,
            )
        }
        InfoBanner(
            text = "Turning this on needs internet access and a Google account. " +
                "Google never receives your passphrase or your unlocked vault.",
        )
        if (state.busy) {
            Text(
                state.progress?.let { "Preparing photos and videos: ${it.done + 1} of ${it.total}\u2026" }
                    ?: "Working with Google Drive\u2026",
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (!state.connected) {
            VaultPrimaryButton(
                text = "Connect Google Drive",
                icon = VaultIcons.CloudUpload,
                enabled = !state.busy,
                onClick = { showPermissionDialog = true },
            )
        } else {
            val media = snapshot.documents.filter { it.isMedia }
            if (media.isNotEmpty()) {
                IncludeMediaRow(
                    checked = includeMedia,
                    onToggle = { includeMedia = !includeMedia },
                    count = media.size,
                    bytes = media.sumOf { it.sizeBytes },
                )
            }
            VaultPrimaryButton(
                text = "Upload encrypted backup",
                icon = VaultIcons.Upload,
                enabled = !state.busy,
                onClick = { askPassphrase = true },
            )
            VaultSecondaryButton(
                text = "Refresh Drive list",
                enabled = !state.busy,
                onClick = {
                    val host = activity
                    if (host == null) {
                        viewModel.connectFailedFallback("Open Secure Vault fully, then try again.")
                    } else {
                        viewModel.refresh(host)
                    }
                },
            )
            if (state.files.isEmpty()) {
                Text(
                    "No Secure Vault backups in Drive yet.",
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
                        "Secure Vault could not open Google's permission screen from here. " +
                            "Leave this screen and open Backup & Restore again.",
                    )
                } else {
                    viewModel.expectExternalScreen()
                    viewModel.connect(host)
                }
            },
        ) {
            DialogText(
                "Secure Vault will ask Google for permission to store encrypted backup files in " +
                    "this app's private Drive folder only.\n\n" +
                    "• Your master password and backup passphrase stay on this phone.\n" +
                    "• Google never receives unlocked vault contents.\n" +
                    "• You can disconnect anytime. Local backups are unchanged.\n\n" +
                    "Next, Google will show its account and permission screen.",
            )
        }
    }

    if (askPassphrase) {
        NewPassphraseDialog(
            title = "Protect this Drive backup",
            confirmLabel = "Upload to Drive",
            rejection = viewModel::rejection,
            strength = viewModel::strength,
            onDismiss = { askPassphrase = false },
            onConfirm = { passphrase ->
                askPassphrase = false
                viewModel.stageUpload(passphrase, includeMedia)
                viewModel.uploadStaged()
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
        Text(file.name, style = MaterialTheme.typography.titleSmall)
        Text(
            buildString {
                append(formatSize(file.sizeBytes))
                file.modifiedTime?.let { append(" · "); append(it.take(10)) }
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
