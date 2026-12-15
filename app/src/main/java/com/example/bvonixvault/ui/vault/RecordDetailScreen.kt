package com.example.bvonixvault.ui.vault

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.domain.model.PasswordStrength
import com.example.bvonixvault.domain.model.VaultCategory
import com.example.bvonixvault.domain.model.VaultField
import com.example.bvonixvault.domain.model.VaultRecord
import com.example.bvonixvault.domain.policy.MasterPasswordPolicy
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.EmptyState
import com.example.bvonixvault.ui.components.IconTile
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDestructiveButton
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultDivider
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.clipboardClearSeconds
import com.example.bvonixvault.ui.components.copySensitive
import com.example.bvonixvault.ui.components.formatDate
import com.example.bvonixvault.ui.components.formatDateTime

private const val MASK = "\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022"

@Composable
fun RecordDetailScreen(
    recordId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenDocument: (String) -> Unit,
    viewModel: VaultDataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val clearClipboard by viewModel.clearClipboard.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var toast by remember { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Page(
        title = "Record details",
        onBack = onBack,
        toast = toast,
        onToastDismiss = { toast = null },
    ) {
        VaultDataBoundary(state = state, onRetry = viewModel::retryLoad) { snapshot ->
            val record = snapshot.records.firstOrNull { it.id == recordId }
            if (record == null) {
                EmptyState(
                    icon = VaultIcons.Info,
                    title = "This record no longer exists",
                    body = "It may have been deleted.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
                return@VaultDataBoundary
            }
            val category = snapshot.category(record.categoryId)
            RecordHeader(record, category)
            VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                val visible = record.fields.filter { it.value.isNotBlank() }
                if (visible.isEmpty()) {
                    Text(
                        "No details were filled in. Use Edit to add some.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
                visible.forEachIndexed { index, field ->
                    if (index > 0) VaultDivider()
                    FieldRow(
                        field = field,
                        onCopy = {
                            copySensitive(
                                context = context,
                                label = field.label,
                                text = field.value,
                                clearAfterSeconds = clipboardClearSeconds(clearClipboard),
                            )
                            toast = if (clearClipboard) "${field.label} copied. It clears in 30 seconds." else "${field.label} copied."
                        },
                        onOpenUrl = {
                            val url = field.value.trim().let { if (it.startsWith("http", true)) it else "https://$it" }
                            viewModel.expectExternalScreen()
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                            } catch (_: Exception) {
                                toast = "No app could open that link."
                            }
                        },
                    )
                }
            }
            val attachments = snapshot.documents.filter { it.recordId == record.id }
            if (attachments.isNotEmpty()) {
                SectionHeader(if (record.categoryId == DefaultCategoryIds.MEDIA) "Photos & videos" else "Attachments")
                attachments.forEach { document ->
                    DocumentRow(document = document, onClick = { onOpenDocument(document.id) })
                }
            }
            Text(
                "Created ${formatDateTime(record.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                VaultSecondaryButton(
                    text = "Edit",
                    onClick = { onEdit(record.id) },
                    icon = VaultIcons.Edit,
                    modifier = Modifier.weight(1f),
                )
                VaultDestructiveButton(
                    text = "Delete",
                    onClick = { confirmDelete = true },
                    modifier = Modifier.weight(1f),
                )
            }
            if (confirmDelete) {
                VaultDialog(
                    title = "Delete this record?",
                    onDismiss = { confirmDelete = false },
                    confirmLabel = "Delete",
                    destructive = true,
                    onConfirm = {
                        confirmDelete = false
                        viewModel.deleteRecord(record.id, onDone = onBack)
                    },
                ) {
                    DialogText(
                        if (record.categoryId == DefaultCategoryIds.MEDIA) {
                            "Only these details will be removed. The photos and videos stay in your library."
                        } else {
                            "\u201c${record.title}\u201d will be removed from this device. " +
                                "Backups you already made keep their own copy. This can't be undone."
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordHeader(record: VaultRecord, category: VaultCategory?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        IconTile(icon = VaultIcons.forKey(category?.iconKey.orEmpty()), size = 56.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(record.title, style = MaterialTheme.typography.titleLarge)
            Text(
                "${category?.name ?: "Uncategorised"} \u00b7 Updated ${formatDate(record.updatedAt)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FieldRow(field: VaultField, onCopy: () -> Unit, onOpenUrl: () -> Unit) {
    var revealed by remember(field.id) { mutableStateOf(false) }
    val hidden = field.type.sensitive && !revealed
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    field.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (field.type == FieldType.Password) {
                    val strength = remember(field.value) { MasterPasswordPolicy().strength(field.value.toCharArray()) }
                    StatusChip(
                        text = strength.name,
                        tone = when (strength) {
                            PasswordStrength.Strong -> Tone.Success
                            PasswordStrength.Fair -> Tone.Warning
                            PasswordStrength.Weak -> Tone.Danger
                        },
                    )
                }
            }
            Text(
                text = if (hidden) MASK else field.value,
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = if (field.type.sensitive) FontFamily.Monospace else null,
            )
        }
        if (field.type.sensitive) {
            IconButton(onClick = { revealed = !revealed }) {
                VaultIcon(
                    if (revealed) VaultIcons.EyeOff else VaultIcons.Eye,
                    contentDescription = if (revealed) "Hide ${field.label}" else "Show ${field.label}",
                )
            }
        }
        if (field.type == FieldType.Url) {
            IconButton(onClick = onOpenUrl) {
                VaultIcon(VaultIcons.Link, contentDescription = "Open ${field.label}")
            }
        }
        IconButton(onClick = onCopy) {
            VaultIcon(VaultIcons.Copy, contentDescription = "Copy ${field.label}")
        }
    }
}