package com.example.bvonixvault.ui.vault

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.ui.components.ChipRow
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.EmptyState
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDestructiveButton
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultDivider
import com.example.bvonixvault.ui.components.VaultFab
import com.example.bvonixvault.ui.components.VaultFilterChip
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSearchField
import com.example.bvonixvault.ui.components.fileTypeLabel
import com.example.bvonixvault.ui.components.formatDateTime
import com.example.bvonixvault.ui.components.formatSize

private enum class DocFilter(val label: String) {
    All("All"),
    Pdf("PDF"),
    Images("Photos"),
    Videos("Videos"),
    Other("Other"),
}

private fun VaultDocument.matches(filter: DocFilter) = when (filter) {
    DocFilter.All -> true
    DocFilter.Pdf -> mimeType == "application/pdf"
    DocFilter.Images -> mimeType.startsWith("image/")
    DocFilter.Videos -> mimeType.startsWith("video/")
    DocFilter.Other -> mimeType != "application/pdf" &&
        !mimeType.startsWith("image/") &&
        !mimeType.startsWith("video/")
}

internal fun formatDuration(millis: Long): String {
    val total = millis / 1000
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

@Composable
fun DocumentsScreen(
    onBack: () -> Unit,
    onOpenDocument: (String) -> Unit,
    viewModel: VaultDataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(DocFilter.All) }
    var busy by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            viewModel.importDocument(uri) { message ->
                busy = false
                toast = message
            }
        }
    }
    val pick = {
        viewModel.expectExternalScreen()
        picker.launch(arrayOf("*/*"))
    }
    Page(
        title = "Documents",
        onBack = onBack,
        toast = toast,
        onToastDismiss = { toast = null },
        fab = { VaultFab("Add document", VaultIcons.Plus) { pick() } },
    ) {
        if (busy) {
            Text("Encrypting\u2026", style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        VaultDataBoundary(state = state, onRetry = viewModel::retryLoad) { snapshot ->
            val documents = snapshot.documents.sortedByDescending { it.addedAt }
            if (documents.isEmpty()) {
                EmptyState(
                    icon = VaultIcons.File,
                    title = "No documents yet",
                    body = "Add a PDF, photo, video or any file. It is encrypted before it is stored in the vault.",
                    actionLabel = "Add document",
                    onAction = { pick() },
                )
                return@VaultDataBoundary
            }
            VaultSearchField(value = query, onValueChange = { query = it }, placeholder = "Search documents")
            ChipRow {
                DocFilter.entries.forEach { option ->
                    val count = documents.count { it.matches(option) }
                    VaultFilterChip(
                        label = "${option.label} $count",
                        selected = filter == option,
                        onClick = { filter = option },
                    )
                }
            }
            val shown = documents
                .filter { it.matches(filter) }
                .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
            Text(
                "${countLabel(documents.size, "file")} \u00b7 ${formatSize(documents.sumOf { it.sizeBytes })} stored encrypted",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (shown.isEmpty()) {
                EmptyState(
                    icon = VaultIcons.Search,
                    title = "No matching documents",
                    body = "Try another filter or search term.",
                )
            }
            shown.forEach { document ->
                DocumentRow(document = document, onClick = { onOpenDocument(document.id) })
            }
        }
    }
}

@Composable
fun DocumentDetailScreen(
    documentId: String,
    onBack: () -> Unit,
    viewModel: VaultDataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var toast by remember { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val document = (state as? com.example.bvonixvault.domain.model.VaultDataState.Ready)
        ?.snapshot?.documents?.firstOrNull { it.id == documentId }

    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        if (uri != null && document != null) {
            viewModel.exportDocument(document, uri) { toast = it }
        }
    }

    Page(
        title = document?.name ?: "Document",
        onBack = onBack,
        toast = toast,
        onToastDismiss = { toast = null },
    ) {
        VaultDataBoundary(state = state, onRetry = viewModel::retryLoad) {
            if (document == null) {
                EmptyState(
                    icon = VaultIcons.Info,
                    title = "This document no longer exists",
                    body = "It may have been deleted.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
                return@VaultDataBoundary
            }
            val preview by produceState<DocumentPreview?>(null, document.id) {
                value = viewModel.loadPreview(document)
            }
            PreviewCard(document = document, preview = preview)
            VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                DetailLine("Type", fileTypeLabel(document.mimeType, document.name))
                VaultDivider()
                DetailLine("Size", formatSize(document.sizeBytes))
                VaultDivider()
                DetailLine("Added", formatDateTime(document.addedAt))
                VaultDivider()
                DetailLine("Storage", "Encrypted on this device")
                VaultDivider()
                DetailLine(
                    "Integrity",
                    when {
                        preview == null -> "Checking\u2026"
                        preview?.verified == true -> "Verified"
                        else -> "Could not be verified"
                    },
                )
            }
            if (preview?.verified == false) {
                InfoBanner(
                    tone = Tone.Danger,
                    title = "This file could not be decrypted",
                    text = "It may be damaged. If you have a backup that includes it, restore from that.",
                    icon = VaultIcons.Warning,
                )
            }
            InfoBanner(
                tone = Tone.Warning,
                text = "A copy you save to your phone's storage is not encrypted. Anyone with access to that folder can open it.",
                icon = VaultIcons.Info,
            )
            VaultPrimaryButton(
                text = "Save a readable copy",
                icon = VaultIcons.Download,
                enabled = preview?.verified == true,
                onClick = {
                    viewModel.expectExternalScreen()
                    exporter.launch(document.name)
                },
            )
            VaultDestructiveButton(text = "Delete document", onClick = { confirmDelete = true })
            if (confirmDelete) {
                VaultDialog(
                    title = "Delete this document?",
                    onDismiss = { confirmDelete = false },
                    confirmLabel = "Delete",
                    destructive = true,
                    onConfirm = {
                        confirmDelete = false
                        viewModel.deleteDocument(document.id, onDone = onBack)
                    },
                ) { DialogText("\u201c${document.name}\u201d will be removed from this device. This can't be undone.") }
            }
        }
    }
}

@Composable
private fun PreviewCard(document: VaultDocument, preview: DocumentPreview?) {
    VaultCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Preview",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            StatusChip(text = "Decrypted only to view", tone = Tone.Primary, icon = VaultIcons.LockOpen)
        }
        val image = preview?.image
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "Preview of ${document.name}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .clip(MaterialTheme.shapes.small),
            )
            if (document.mimeType.startsWith("video/")) {
                val length = preview.videoDurationMs?.let { " \u00b7 ${formatDuration(it)}" }.orEmpty()
                Text(
                    "First frame$length. Playback isn't available in the app yet. Save a copy to watch it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VaultIcon(
                        if (preview?.verified == false) VaultIcons.FileBroken else VaultIcons.File,
                        size = 48.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        when {
                            preview == null -> "Decrypting\u2026"
                            preview.verified == false -> "This file can't be shown."
                            else -> "No preview for this file type. Save a copy to open it in another app."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
