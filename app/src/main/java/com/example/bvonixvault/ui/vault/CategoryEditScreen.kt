package com.example.bvonixvault.ui.vault

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.ui.components.ChipRow
import com.example.bvonixvault.ui.components.DashedActionCard
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.LoadingState
import com.example.bvonixvault.ui.components.ScreenColumn
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDestructiveButton
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultFilterChip
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.VaultTextField
import com.example.bvonixvault.ui.components.VaultTopBar

private val templateTypes = listOf(
    FieldType.Text,
    FieldType.Multiline,
    FieldType.Password,
    FieldType.Date,
    FieldType.Url,
)

@Composable
fun CategoryEditScreen(
    categoryId: String?,
    onClose: () -> Unit,
    viewModel: CategoryEditViewModel = hiltViewModel(),
) {
    LaunchedEffect(categoryId) { viewModel.start(categoryId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var addingField by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.finished) { if (state.finished) onClose() }
    val requestClose = { if (state.dirty) confirmDiscard = true else onClose() }
    BackHandler(enabled = state.dirty) { confirmDiscard = true }

    Column(modifier = Modifier.fillMaxSize()) {
        VaultTopBar(
            title = if (state.editingId == null) "New category" else "Edit category",
            onBack = requestClose,
        )
        if (!state.ready) {
            LoadingState("Opening your vault\u2026")
        } else {
            ScreenColumn(modifier = Modifier.weight(1f)) {
                VaultTextField(
                    value = state.name,
                    onValueChange = viewModel::onName,
                    label = "Category name",
                    isError = state.nameError != null,
                    supportingText = state.nameError,
                )
                VaultTextField(
                    value = state.description,
                    onValueChange = viewModel::onDescription,
                    label = "Short description (optional)",
                )
                SectionHeader("Icon")
                IconPicker(selected = state.iconKey, onSelect = viewModel::onIcon)
                SectionHeader("Fields in this category")
                Text(
                    "Every record you add here starts with these fields. You can still add more to a single record.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VaultCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    if (state.templates.isEmpty()) {
                        Text(
                            "No starting fields. Records will only have a title.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                    state.templates.forEach { template ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                template.label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            StatusChip(text = template.type.label)
                            IconButton(onClick = { viewModel.removeTemplate(template) }) {
                                VaultIcon(VaultIcons.Close, contentDescription = "Remove ${template.label}")
                            }
                        }
                    }
                }
                DashedActionCard(
                    text = "Add field",
                    icon = VaultIcons.Plus,
                    onClick = { addingField = true },
                )
                state.error?.let { InfoBanner(text = it, tone = Tone.Danger, icon = VaultIcons.Warning) }
                if (state.editingId != null) {
                    Spacer(Modifier.height(8.dp))
                    VaultDestructiveButton(text = "Delete category", onClick = { confirmDelete = true })
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VaultSecondaryButton(text = "Cancel", onClick = requestClose, modifier = Modifier.weight(1f))
                VaultPrimaryButton(
                    text = "Save category",
                    onClick = viewModel::save,
                    loading = state.saving,
                    modifier = Modifier.weight(1f),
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
        ) { DialogText("What you changed here hasn't been saved.") }
    }
    if (confirmDelete) {
        VaultDialog(
            title = "Delete this category?",
            onDismiss = { confirmDelete = false },
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
        ) {
            DialogText(
                if (state.recordCount == 0) {
                    "The category will be removed."
                } else {
                    "Its ${countLabel(state.recordCount, "record")} will move to Other Data. Nothing else is deleted."
                },
            )
        }
    }
    if (addingField) {
        AddTemplateDialog(
            onDismiss = { addingField = false },
            onAdd = { label, type ->
                addingField = false
                viewModel.addTemplate(label, type)
            },
        )
    }
}

@Composable
private fun IconPicker(selected: String, onSelect: (String) -> Unit) {
    val icons = VaultIcons.categoryChoices
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        icons.chunked(6).forEach { rowIcons ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowIcons.forEach { (key, icon) ->
                    val isSelected = key == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface,
                            )
                            .border(
                                BorderStroke(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                RoundedCornerShape(12.dp),
                            )
                            .semantics {
                                this.selected = isSelected
                                contentDescription = "Icon: $key"
                            }
                            .clickable(role = Role.RadioButton) { onSelect(key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        VaultIcon(
                            icon,
                            size = 24.dp,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                repeat(6 - rowIcons.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AddTemplateDialog(onDismiss: () -> Unit, onAdd: (String, FieldType) -> Unit) {
    var label by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(FieldType.Text) }
    VaultDialog(
        title = "Add field",
        onDismiss = onDismiss,
        confirmLabel = "Add field",
        confirmEnabled = label.isNotBlank(),
        onConfirm = { onAdd(label, type) },
    ) {
        VaultTextField(value = label, onValueChange = { label = it }, label = "Field name")
        Text("Type", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
        ChipRow {
            templateTypes.forEach { option ->
                VaultFilterChip(label = option.label, selected = type == option, onClick = { type = option })
            }
        }
    }
}
