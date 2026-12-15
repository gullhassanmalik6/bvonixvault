package com.example.bvonixvault.ui.vault

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.data.vault.DocumentImporter
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.ui.components.ChipRow
import com.example.bvonixvault.ui.components.DashedActionCard
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.LoadingState
import com.example.bvonixvault.ui.components.ScreenColumn
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultFilterChip
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.VaultTextField
import com.example.bvonixvault.ui.components.VaultTopBar
import java.time.Instant
import java.time.ZoneOffset

private val customFieldTypes = listOf(
    FieldType.Text,
    FieldType.Multiline,
    FieldType.Password,
    FieldType.Date,
    FieldType.Url,
)

@Composable
fun RecordEditScreen(
    recordId: String?,
    categoryId: String?,
    describeDocumentId: String? = null,
    onClose: () -> Unit,
    viewModel: RecordFormViewModel = hiltViewModel(),
    dataViewModel: VaultDataViewModel = hiltViewModel(),
) {
    LaunchedEffect(recordId, categoryId, describeDocumentId) {
        viewModel.start(recordId, categoryId, describeDocumentId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var addingField by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    // If some files couldn't be added, stay on the page so the user can read why.
    LaunchedEffect(state.saved, state.notice) { if (state.saved && state.notice == null) onClose() }

    val requestClose = { if (state.dirty) confirmDiscard = true else onClose() }
    BackHandler(enabled = state.dirty) { confirmDiscard = true }

    val isMedia = state.categoryId == DefaultCategoryIds.MEDIA
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        uris.forEach { uri ->
            var name = "Attachment"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0)?.takeIf { value -> value.isNotBlank() }?.let { value -> name = value }
            }
            viewModel.addAttachment(uri, name)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        VaultTopBar(
            title = if (recordId == null) "New record" else "Edit record",
            onBack = requestClose,
        )
        if (!state.ready) {
            LoadingState("Opening your vault\u2026")
        } else {
            ScreenColumn(modifier = Modifier.weight(1f)) {
                VaultTextField(
                    value = state.title,
                    onValueChange = viewModel::onTitleChange,
                    label = "Record title",
                    isError = state.titleError,
                    supportingText = if (state.titleError) "Give this record a title" else null,
                )
                CategoryPicker(
                    selectedId = state.categoryId,
                    choices = state.categories,
                    onSelect = viewModel::onCategoryChange,
                )
                SectionHeader("Fields")
                state.fields.forEach { field ->
                    FieldEditor(
                        field = field,
                        onChange = { viewModel.onFieldChange(field.id, it) },
                        onRemove = { viewModel.removeField(field.id) },
                    )
                }
                DashedActionCard(
                    text = "Add custom field",
                    icon = VaultIcons.Plus,
                    onClick = { addingField = true },
                )
                SectionHeader(if (isMedia) "Photos & videos" else "Attachments (optional)")
                VaultCard {
                    if (state.attachments.isEmpty()) {
                        Text(
                            if (isMedia) {
                                "Pick photos or videos for this record. They are encrypted on this device and also " +
                                    "appear in Documents. Each file can be up to ${DocumentImporter.MAX_BYTES / (1024 * 1024)} MB."
                            } else {
                                "Attach files to this record. They are encrypted and also appear in Documents."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.attachments.forEach { attachment ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            VaultIcon(VaultIcons.Paperclip, size = 20.dp)
                            Text(
                                attachment.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                            )
                            IconButton(onClick = { viewModel.removeAttachment(attachment.uri) }) {
                                VaultIcon(VaultIcons.Close, contentDescription = "Remove ${attachment.name}")
                            }
                        }
                    }
                    VaultSecondaryButton(
                        text = if (isMedia) "Add photos or videos" else "Add attachment",
                        icon = if (isMedia) VaultIcons.Image else VaultIcons.Paperclip,
                        onClick = {
                            dataViewModel.expectExternalScreen()
                            picker.launch(if (isMedia) arrayOf("image/*", "video/*") else arrayOf("*/*"))
                        },
                    )
                }
                state.error?.let { InfoBanner(text = it, tone = Tone.Danger, icon = VaultIcons.Warning) }
                state.notice?.let {
                    InfoBanner(
                        text = "The record was saved. $it",
                        tone = Tone.Warning,
                        icon = VaultIcons.Warning,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.saved) {
                    VaultPrimaryButton(text = "Done", onClick = onClose, modifier = Modifier.fillMaxWidth())
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        VaultSecondaryButton(text = "Cancel", onClick = requestClose, modifier = Modifier.weight(1f))
                        VaultPrimaryButton(
                            text = "Save record",
                            onClick = viewModel::save,
                            loading = state.saving,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text(
                    "Saved encrypted on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (confirmDiscard) {
        VaultDialog(
            title = "Discard changes?",
            onDismiss = { confirmDiscard = false },
            confirmLabel = "Discard",
            dismissLabel = "Keep editing",
            destructive = true,
            onConfirm = {
                confirmDiscard = false
                onClose()
            },
        ) { DialogText("What you typed here hasn't been saved.") }
    }
    if (addingField) {
        AddFieldDialog(
            onDismiss = { addingField = false },
            onAdd = { label, type ->
                addingField = false
                viewModel.addField(label, type)
            },
        )
    }
}

@Composable
private fun CategoryPicker(
    selectedId: String,
    choices: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val name = choices.firstOrNull { it.first == selectedId }?.second.orEmpty()
    Box {
        VaultTextField(
            value = name,
            onValueChange = {},
            label = "Category",
            readOnly = true,
            trailing = { VaultIcon(VaultIcons.ChevronDown, size = 20.dp) },
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(onClickLabel = "Choose category") { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { (id, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        open = false
                        onSelect(id)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FieldEditor(field: FormField, onChange: (String) -> Unit, onRemove: () -> Unit) {
    var revealed by remember(field.id) { mutableStateOf(false) }
    var picking by remember(field.id) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.weight(1f)) {
            when (field.type) {
                FieldType.Multiline -> VaultTextField(
                    value = field.value,
                    onValueChange = onChange,
                    label = field.label,
                    singleLine = false,
                    minLines = 3,
                )
                FieldType.Password, FieldType.Secret -> VaultTextField(
                    value = field.value,
                    onValueChange = onChange,
                    label = field.label,
                    secret = true,
                    revealed = revealed,
                    onToggleReveal = { revealed = !revealed },
                    supportingText = "Hidden until you reveal it",
                )
                FieldType.Date -> {
                    VaultTextField(
                        value = field.value,
                        onValueChange = {},
                        label = field.label,
                        readOnly = true,
                        trailing = { VaultIcon(VaultIcons.Calendar, size = 20.dp) },
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable(onClickLabel = "Pick a date") { picking = true },
                    )
                }
                FieldType.Url -> VaultTextField(
                    value = field.value,
                    onValueChange = onChange,
                    label = field.label,
                    keyboardType = KeyboardType.Uri,
                )
                FieldType.Text -> VaultTextField(
                    value = field.value,
                    onValueChange = onChange,
                    label = field.label,
                )
            }
        }
        IconButton(onClick = onRemove, modifier = Modifier.padding(top = 4.dp)) {
            VaultIcon(
                VaultIcons.Trash,
                contentDescription = "Remove ${field.label}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (picking) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                    picking = false
                }) { Text("Set date") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
private fun AddFieldDialog(onDismiss: () -> Unit, onAdd: (String, FieldType) -> Unit) {
    var label by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(FieldType.Text) }
    VaultDialog(
        title = "Add custom field",
        onDismiss = onDismiss,
        confirmLabel = "Add field",
        confirmEnabled = label.isNotBlank(),
        onConfirm = { onAdd(label, type) },
    ) {
        VaultTextField(value = label, onValueChange = { label = it }, label = "Field name")
        Text("Type", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
        ChipRow {
            customFieldTypes.forEach { option ->
                VaultFilterChip(label = option.label, selected = type == option, onClick = { type = option })
            }
        }
    }
}