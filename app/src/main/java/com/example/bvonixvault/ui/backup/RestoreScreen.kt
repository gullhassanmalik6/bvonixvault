package com.example.bvonixvault.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.EmptyState
import com.example.bvonixvault.ui.components.IconTile
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.StepIndicator
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.VaultSecureField
import com.example.bvonixvault.ui.vault.countLabel

@Composable
fun RestoreScreen(
    onBack: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenDrive: () -> Unit,
    viewModel: RestoreViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onFileChosen(uri)
    }
    val choose = {
        viewModel.expectExternalScreen()
        picker.launch(arrayOf("*/*"))
    }
    var confirmReplace by rememberSaveable { mutableStateOf(false) }

    Page(title = "Restore from backup", onBack = onBack) {
        StepIndicator(
            steps = RestoreStage.entries.map { it.label },
            current = state.stage.ordinal,
            failedIndex = state.failedAt?.ordinal,
        )
        when {
            state.stage == RestoreStage.Done -> DonePanel(
                records = state.resultRecords,
                files = state.resultFiles,
                skipped = state.skippedFiles,
                onOpenVault = onOpenVault,
            )
            state.failedAt != null && state.stage != RestoreStage.Choose -> {
                InfoBanner(
                    tone = Tone.Danger,
                    title = "Restore stopped",
                    text = state.error.orEmpty(),
                    icon = VaultIcons.Warning,
                )
                Text(
                    if (state.failedAt == RestoreStage.Restoring) {
                        "Your existing records were not changed. Files already restored stay in your library."
                    } else {
                        "Nothing in your vault was changed."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VaultPrimaryButton(text = "Choose a different file", onClick = { viewModel.restart() })
            }
            state.stage == RestoreStage.Choose -> {
                VaultCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconTile(VaultIcons.Upload)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Choose a backup file", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Pick a .svbackup file made by Bvonix Vault. Nothing changes until you confirm.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                state.error?.let { InfoBanner(text = it, tone = Tone.Danger, icon = VaultIcons.Warning) }
                VaultPrimaryButton(
                    text = "Choose file",
                    icon = VaultIcons.Folder,
                    loading = state.busy,
                    onClick = { choose() },
                )
                VaultSecondaryButton(
                    text = "Restore from Google Drive",
                    enabled = !state.busy,
                    onClick = onOpenDrive,
                )
                Text("Connect the same Google account in Backup & Restore. Choose Restore beside the backup, then enter its separate passphrase.", style = MaterialTheme.typography.bodySmall)
            }
            state.stage == RestoreStage.Passphrase -> PassphrasePanel(
                fileName = state.fileName,
                error = state.error,
                onCheck = viewModel::check,
                onChooseOther = { viewModel.restart() },
            )
            state.stage == RestoreStage.Checking -> BusyPanel("Opening and checking the backup\u2026")
            state.stage == RestoreStage.Review -> {
                VaultCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            state.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        StatusChip(text = "Passphrase accepted", tone = Tone.Success, icon = VaultIcons.Check)
                    }
                    Text(
                        "${countLabel(state.backupCategories, "category", "categories")} and " +
                            "${countLabel(state.backupRecords, "record")} in this backup.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "New to your vault: ${countLabel(state.newRecords, "record")}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.backupFiles > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Checkbox) { viewModel.setRestoreFiles(!state.restoreFiles) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = state.restoreFiles, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Also restore ${countLabel(state.backupFiles, "file")}",
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    "Ones already in your vault are skipped.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                SectionHeader("How should it be restored?")
                ModeCard(
                    title = "Merge",
                    body = "Add what's missing and keep everything you already have.",
                    selected = state.mode == RestoreMode.Merge,
                    badge = "Recommended",
                    onSelect = { viewModel.setMode(RestoreMode.Merge) },
                )
                ModeCard(
                    title = "Replace",
                    body = "Your categories and records become exactly what's in the backup. Records not in it are removed.",
                    selected = state.mode == RestoreMode.Replace,
                    onSelect = { viewModel.setMode(RestoreMode.Replace) },
                )
                VaultPrimaryButton(
                    text = "Restore",
                    onClick = {
                        if (state.mode == RestoreMode.Replace) confirmReplace = true else viewModel.restore()
                    },
                )
                VaultSecondaryButton(text = "Choose a different file", onClick = { viewModel.restart() })
            }
            else -> BusyPanel(
                if (state.filesTotal > 0) {
                    "Restoring files: ${state.filesDone + 1} of ${state.filesTotal}\u2026"
                } else {
                    "Restoring your records\u2026"
                },
            )
        }
    }

    if (confirmReplace) {
        VaultDialog(
            title = "Replace your records?",
            onDismiss = { confirmReplace = false },
            confirmLabel = "Replace",
            destructive = true,
            onConfirm = {
                confirmReplace = false
                viewModel.restore()
            },
        ) {
            DialogText(
                "Records and custom categories that aren't in this backup will be removed from this device. " +
                    "This can't be undone. Documents, photos and videos already in your vault are kept.",
            )
        }
    }
}

@Composable
private fun PassphrasePanel(
    fileName: String,
    error: String?,
    onCheck: (CharArray) -> Unit,
    onChooseOther: () -> Unit,
) {
    val field = remember { androidx.compose.foundation.text.input.TextFieldState() }
    var revealed by remember { mutableStateOf(false) }
    VaultCard {
        Text(fileName, style = MaterialTheme.typography.titleSmall)
        Text(
            "Enter the passphrase you set when you made this backup.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VaultSecureField(
            state = field,
            label = "Backup passphrase",
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
            isError = error != null,
            supportingText = error,
        )
    }
    VaultPrimaryButton(
        text = "Check backup",
        enabled = field.text.isNotEmpty(),
        onClick = { onCheck(field.toChars()) },
    )
    VaultSecondaryButton(text = "Choose a different file", onClick = onChooseOther)
}

@Composable
private fun BusyPanel(message: String) {
    VaultCard {
        Text(message, style = MaterialTheme.typography.bodyLarge)
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ModeCard(
    title: String,
    body: String,
    selected: Boolean,
    onSelect: () -> Unit,
    badge: String? = null,
) {
    VaultCard(
        onClick = onSelect,
        borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RadioButton(selected = selected, onClick = null)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    if (badge != null) StatusChip(text = badge, tone = Tone.Success)
                }
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DonePanel(records: Int, files: Int, skipped: Int, onOpenVault: () -> Unit) {
    EmptyState(
        icon = VaultIcons.CheckCircle,
        title = if (skipped > 0) "Partial restore" else "Restore complete",
        body = "Your vault now has ${countLabel(records, "record")}." +
            (if (files > 0) " Added ${countLabel(files, "file")}." else "") +
            (if (skipped > 0) " ${countLabel(skipped, "item")} could not be restored." else ""),
        actionLabel = "Open My Vault",
        onAction = onOpenVault,
    )
}
