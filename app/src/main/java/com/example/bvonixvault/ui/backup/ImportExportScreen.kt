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
import com.example.bvonixvault.data.vault.ExportFormat
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.ui.components.ChipRow
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultDivider
import com.example.bvonixvault.ui.components.VaultFilterChip
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.backupFileName
import com.example.bvonixvault.ui.vault.VaultDataBoundary
import com.example.bvonixvault.ui.vault.countLabel

private enum class Mode(val label: String) { Export("Export"), Import("Import") }

@Composable
fun ImportExportScreen(
    onBack: () -> Unit,
    onOpenRestore: () -> Unit,
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val vault by viewModel.vault.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(Mode.Export) }
    var readable by rememberSaveable { mutableStateOf(false) }
    var format by rememberSaveable { mutableStateOf(ExportFormat.Json) }
    var unselected by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var askPassphrase by rememberSaveable { mutableStateOf(false) }
    var confirmReadable by rememberSaveable { mutableStateOf(false) }
    var confirmCopies by rememberSaveable { mutableStateOf(false) }
    var includeMedia by rememberSaveable { mutableStateOf(false) }
    val backupProgress by viewModel.backupProgress.collectAsStateWithLifecycle()
    var toast by remember { mutableStateOf<String?>(null) }
    val mediaProgress by viewModel.mediaProgress.collectAsStateWithLifecycle()
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) viewModel.saveMediaCopies(tree) { toast = it }
    }

    val encryptedSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri == null) viewModel.cancelStaged()
        else viewModel.writeStaged(uri) { _, message -> toast = message }
    }
    val readableSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            val snapshot = (vault as? com.example.bvonixvault.domain.model.VaultDataState.Ready)?.snapshot
            val ids = snapshot?.categories?.map { it.id }.orEmpty().filter { it !in unselected }.toSet()
            viewModel.writeReadable(uri, format, ids) { _, message -> toast = message }
        }
    }

    Page(
        title = "Import / Export",
        onBack = onBack,
        toast = toast,
        onToastDismiss = { toast = null },
    ) {
        ChipRow {
            Mode.entries.forEach { option ->
                VaultFilterChip(label = option.label, selected = mode == option, onClick = { mode = option })
            }
        }
        if (busy) {
            backupProgress?.let {
                Text("Adding photos and videos: ${it.done + 1} of ${it.total}\u2026", style = MaterialTheme.typography.bodyMedium)
            }
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (mode == Mode.Import) {
            ImportPanel(onOpenRestore)
            return@Page
        }
        VaultDataBoundary(state = vault, onRetry = viewModel::retryLoad) { snapshot ->
            val exportable = snapshot.categories
                .filter { it.id != DefaultCategoryIds.DOCUMENTS }
                .sortedBy { it.sortOrder }
            val selected = exportable.map { it.id }.filter { it !in unselected }.toSet()
            val selectedRecords = snapshot.records.count { it.categoryId in selected }
            val mediaCount = snapshot.documents.count { it.isMedia }
            val mediaSelected = DefaultCategoryIds.MEDIA in selected
            // A readable file lists each photo and video, so they count as items to export there.
            val selectedItems = selectedRecords + if (readable && mediaSelected) mediaCount else 0

            SectionHeader("Format")
            FormatCard(
                title = "Encrypted file",
                body = "A .svbackup file locked with a passphrase you choose. Opens in Secure Vault only.",
                selected = !readable,
                badge = "Recommended",
                onSelect = { readable = false },
            )
            FormatCard(
                title = "Readable file",
                body = "JSON, CSV or plain text. Easy to open anywhere, but not encrypted.",
                selected = readable,
                onSelect = { readable = true },
            )
            if (readable) {
                ChipRow {
                    ExportFormat.entries.forEach { option ->
                        VaultFilterChip(label = option.label, selected = format == option, onClick = { format = option })
                    }
                }
                InfoBanner(
                    tone = Tone.Warning,
                    title = "Readable files are not protected",
                    text = "Anyone who can open the saved file can read everything in it, including passwords. Delete it when you're done.",
                    icon = VaultIcons.Warning,
                )
            }

            SectionHeader(
                text = "What to export",
                action = if (selected.size == exportable.size) "Clear all" else "Select all",
                onAction = {
                    unselected = if (selected.size == exportable.size) exportable.map { it.id } else emptyList()
                },
            )
            VaultCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                exportable.forEachIndexed { index, category ->
                    if (index > 0) VaultDivider()
                    val isMedia = category.id == DefaultCategoryIds.MEDIA
                    val count = if (isMedia) mediaCount else snapshot.recordsIn(category.id).size
                    val checked = category.id in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Checkbox) {
                                unselected = if (checked) unselected + category.id else unselected - category.id
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(category.name, style = MaterialTheme.typography.bodyLarge)
                        }
                        Text(
                            countLabel(count, if (isMedia) "item" else "record"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    }
                }
            }
            Text(
                "Documents are not part of exports. You can save a copy of any document from its own page. " +
                    "Encrypted files hold records, and photos and videos if you tick the box. Readable files list each photo and video by name and details.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (mediaSelected && mediaCount > 0) {
                SectionHeader("Photos & videos")
                VaultCard {
                    Text(
                        "Save the $mediaCount photos and videos themselves into a folder you choose.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    mediaProgress?.let { current ->
                        Text(
                            "Saving ${current.done + 1} of ${current.total}\u2026",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        LinearProgressIndicator(
                            progress = { current.done / current.total.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    VaultSecondaryButton(
                        text = "Save copies to a folder",
                        icon = VaultIcons.Download,
                        enabled = !busy && mediaProgress == null,
                        onClick = { confirmCopies = true },
                    )
                }
            }
            if (confirmCopies) {
                VaultDialog(
                    title = "Save unencrypted copies?",
                    onDismiss = { confirmCopies = false },
                    confirmLabel = "Choose folder",
                    destructive = true,
                    onConfirm = {
                        confirmCopies = false
                        viewModel.expectExternalScreen()
                        folderPicker.launch(null)
                    },
                ) {
                    DialogText(
                        "The photos and videos will be saved as normal files. Anyone with access to that folder can open them, " +
                            "and your gallery app may show them. The vault keeps its encrypted copies.",
                    )
                }
            }
            if (!readable && mediaSelected && mediaCount > 0) {
                IncludeMediaRow(
                    checked = includeMedia,
                    onToggle = { includeMedia = !includeMedia },
                    count = mediaCount,
                    bytes = snapshot.documents.filter { it.isMedia }.sumOf { it.sizeBytes },
                )
            }
            VaultPrimaryButton(
                text = if (readable) "Export readable ${format.label}" else "Export encrypted file",
                icon = VaultIcons.Upload,
                enabled = !busy && (if (readable) selectedItems else selectedRecords) > 0,
                onClick = { if (readable) confirmReadable = true else askPassphrase = true },
            )
            if ((if (readable) selectedItems else selectedRecords) == 0) {
                Text(
                    "There are no records in the selected categories yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "You choose where the file is saved on the next screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (askPassphrase) {
                NewPassphraseDialog(
                    title = "Protect this export",
                    confirmLabel = "Choose location",
                    rejection = viewModel::rejection,
                    strength = viewModel::strength,
                    onDismiss = { askPassphrase = false },
                    onConfirm = { passphrase ->
                        askPassphrase = false
                        viewModel.stage(passphrase, categoryIds = selected, recordInHistory = false, includeMedia = includeMedia)
                        viewModel.expectExternalScreen()
                        encryptedSaver.launch(backupFileName(System.currentTimeMillis()))
                    },
                )
            }
            if (confirmReadable) {
                VaultDialog(
                    title = "Save an unencrypted file?",
                    onDismiss = { confirmReadable = false },
                    confirmLabel = "Save readable file",
                    destructive = true,
                    onConfirm = {
                        confirmReadable = false
                        viewModel.expectExternalScreen()
                        readableSaver.launch("SecureVault_export.${format.extension}")
                    },
                ) {
                    DialogText(
                        "This ${format.label} file will hold ${countLabel(selectedItems, "item")} in plain text. " +
                            "Anyone with access to the file can read it.",
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatCard(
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
private fun ImportPanel(onOpenRestore: () -> Unit) {
    VaultCard {
        Text("Import a Secure Vault backup", style = MaterialTheme.typography.titleSmall)
        Text(
            "Choose a .svbackup file and enter its passphrase. You can review what's inside before anything changes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VaultSecondaryButton(
            text = "Choose a backup file",
            icon = VaultIcons.Upload,
            onClick = onOpenRestore,
        )
    }
    Text(
        "Only Secure Vault backup files can be imported in this version.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
