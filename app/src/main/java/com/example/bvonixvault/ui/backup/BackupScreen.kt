package com.example.bvonixvault.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.BackupEntry
import com.example.bvonixvault.ui.components.IconTile
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.SettingRow
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.backupFileName
import com.example.bvonixvault.ui.components.formatDateTime
import com.example.bvonixvault.ui.components.formatSize
import com.example.bvonixvault.ui.vault.VaultDataBoundary
import com.example.bvonixvault.ui.vault.countLabel

@Composable
fun BackupScreen(
    onOpenRestore: () -> Unit,
    onOpenImportExport: () -> Unit,
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val vault by viewModel.vault.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var askPassphrase by rememberSaveable { mutableStateOf(false) }
    var includeMedia by rememberSaveable { mutableStateOf(false) }
    val backupProgress by viewModel.backupProgress.collectAsStateWithLifecycle()
    var toast by remember { mutableStateOf<String?>(null) }

    val saver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri == null) {
            viewModel.cancelStaged()
        } else {
            viewModel.writeStaged(uri) { _, message -> toast = message }
        }
    }

    Page(
        title = "Backup & Restore",
        toast = toast,
        onToastDismiss = { toast = null },
    ) {
        if (busy) {
            Text(
                backupProgress?.let { "Adding photos and videos: ${it.done + 1} of ${it.total}\u2026" }
                    ?: "Encrypting and checking your backup\u2026",
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        VaultDataBoundary(state = vault, onRetry = viewModel::retryLoad) { snapshot ->
            val last = snapshot.backups.firstOrNull()
            StatusCard(last)
            VaultCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(VaultIcons.CloudUpload)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Encrypted backup file", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "You choose where the file goes and set its passphrase.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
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
                    text = "Create backup",
                    icon = VaultIcons.Download,
                    enabled = !busy,
                    onClick = { askPassphrase = true },
                )
                VaultSecondaryButton(
                    text = "Restore from a backup",
                    icon = VaultIcons.Upload,
                    onClick = onOpenRestore,
                )
            }
            InfoBanner(
                tone = Tone.Neutral,
                title = "What's in a backup",
                text = "Categories and records, including the details you filled in for photos and videos. " +
                    "Photos and videos are included only if you tick the box when you make a backup, and it makes the file " +
                    "bigger. Documents and backup history are never included, so keep your own copies of important files.",
                icon = VaultIcons.Info,
            )
            InfoBanner(
                tone = Tone.Warning,
                title = "Uninstalling deletes your vault",
                text = "Your vault lives only on this phone. If you uninstall the app or clear its data, it is gone, " +
                    "and your master password can't bring it back. A backup file kept outside the app is the only way to " +
                    "get your records back. On a fresh install, choose \u201cI already have a backup\u201d.",
            )
            GoogleDriveCard()
            SectionHeader("Backup history")
            if (snapshot.backups.isEmpty()) {
                Text(
                    "No backups yet. Each one you make is listed here with its check result.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    snapshot.backups.take(8).forEach { HistoryRow(it) }
                }
            }
            SettingRow(
                title = "Import / Export",
                subtitle = "Readable files or part of your vault",
                leading = VaultIcons.Swap,
                onClick = onOpenImportExport,
                trailing = { VaultIcon(VaultIcons.ChevronRight, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            )
        }
    }

    if (askPassphrase) {
        NewPassphraseDialog(
            title = "Protect this backup",
            confirmLabel = "Choose location",
            rejection = viewModel::rejection,
            strength = viewModel::strength,
            onDismiss = { askPassphrase = false },
            onConfirm = { passphrase ->
                askPassphrase = false
                viewModel.stage(passphrase, categoryIds = null, recordInHistory = true, includeMedia = includeMedia)
                viewModel.expectExternalScreen()
                saver.launch(backupFileName(System.currentTimeMillis()))
            },
        )
    }
}

/** The opt-in for putting photos and videos into an encrypted backup. Off unless the user ticks it. */
@Composable
internal fun IncludeMediaRow(checked: Boolean, onToggle: () -> Unit, count: Int, bytes: Long) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Checkbox, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Include photos and videos", style = MaterialTheme.typography.bodyLarge)
            Text(
                "${countLabel(count, "item")}, about ${formatSize(bytes)}. The backup file will be at least that big " +
                    "and takes longer to make.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusCard(last: BackupEntry?) {
    if (last == null) {
        InfoBanner(
            tone = Tone.Warning,
            title = "No backup yet",
            text = "If this phone is lost or reset, your vault can't be recovered without a backup.",
            icon = VaultIcons.Warning,
        )
    } else {
        InfoBanner(
            tone = if (last.verified) Tone.Success else Tone.Warning,
            title = if (last.verified) "Last backup checked" else "Last backup not checked",
            text = "${formatDateTime(last.createdAt)} \u00b7 ${last.fileName}",
            icon = if (last.verified) VaultIcons.CheckCircle else VaultIcons.Warning,
        )
    }
}

@Composable
private fun GoogleDriveCard() {
    VaultCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(VaultIcons.CloudCheck)
            Column(modifier = Modifier.weight(1f)) {
                Text("Google Drive", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Not available in this version. Secure Vault works fully without it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusChip(text = "Optional")
        }
    }
}

@Composable
private fun HistoryRow(entry: BackupEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                formatDateTime(entry.createdAt),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "${entry.fileName} \u00b7 ${formatSize(entry.sizeBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        StatusChip(
            text = if (entry.verified) "Checked" else "Not checked",
            tone = if (entry.verified) Tone.Success else Tone.Warning,
        )
    }
}
