package com.example.bvonixvault.ui.vault

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.VaultRecord
import com.example.bvonixvault.ui.components.ChipRow
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.EmptyState
import com.example.bvonixvault.ui.components.LoadingState
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultFab
import com.example.bvonixvault.ui.components.VaultFilterChip
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultSearchField
import com.example.bvonixvault.ui.components.VaultTopBar
import com.example.bvonixvault.ui.components.formatDate
import com.example.bvonixvault.ui.components.formatDateTime

private enum class NoteFilter(val label: String) { All("All"), Starred("Starred") }

@Composable
fun NotesScreen(
    onBack: () -> Unit,
    onOpenNote: (String?) -> Unit,
    viewModel: VaultDataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(NoteFilter.All) }
    Page(
        title = "Private Notes",
        onBack = onBack,
        actions = {
            StatusChip(text = "Encrypted", tone = Tone.Success, icon = VaultIcons.Lock)
            Spacer(Modifier.width(12.dp))
        },
        fab = { VaultFab("New note", VaultIcons.Plus) { onOpenNote(null) } },
    ) {
        VaultDataBoundary(state = state, onRetry = viewModel::retryLoad) { snapshot ->
            val notes = snapshot.recordsIn(DefaultCategoryIds.NOTES)
                .sortedWith(compareByDescending<VaultRecord> { it.pinned }.thenByDescending { it.updatedAt })
            if (notes.isEmpty()) {
                EmptyState(
                    icon = VaultIcons.NoteLock,
                    title = "No notes yet",
                    body = "Notes are encrypted on this device. Their text is hidden in this list.",
                    actionLabel = "New note",
                    onAction = { onOpenNote(null) },
                )
                return@VaultDataBoundary
            }
            VaultSearchField(value = query, onValueChange = { query = it }, placeholder = "Search note titles")
            ChipRow {
                NoteFilter.entries.forEach { option ->
                    VaultFilterChip(label = option.label, selected = filter == option, onClick = { filter = option })
                }
            }
            val shown = notes
                .filter { filter == NoteFilter.All || it.pinned }
                .filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
            if (shown.isEmpty()) {
                EmptyState(
                    icon = VaultIcons.Search,
                    title = "No matching notes",
                    body = "Search looks at note titles only, never the text inside.",
                )
            }
            shown.forEach { note ->
                VaultCard(
                    onClick = { onOpenNote(note.id) },
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                note.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                VaultIcon(
                                    VaultIcons.Lock,
                                    size = 16.dp,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "Protected \u00b7 open to read",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                "Edited ${formatDate(note.updatedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (note.pinned) {
                            VaultIcon(VaultIcons.Star, tint = MaterialTheme.colorScheme.primary, contentDescription = "Starred")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NoteEditorScreen(
    noteId: String?,
    onClose: () -> Unit,
    viewModel: NoteEditorViewModel = hiltViewModel(),
) {
    LaunchedEffect(noteId) { viewModel.start(noteId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val exit = { viewModel.saveAndExit(onClose) }

    BackHandler { exit() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.saveAndExit {} }

    Column(modifier = Modifier.fillMaxSize()) {
        VaultTopBar(
            title = "",
            onBack = { exit() },
            actions = {
                StatusChip(text = "Encrypted", tone = Tone.Success, icon = VaultIcons.Lock)
                IconButton(onClick = viewModel::togglePinned) {
                    VaultIcon(
                        VaultIcons.Star,
                        contentDescription = if (state.pinned) "Remove star" else "Star this note",
                        tint = if (state.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
        if (!state.ready) {
            LoadingState("Opening your vault\u2026")
            return@Column
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicTextField(
                value = state.title,
                onValueChange = viewModel::onTitle,
                textStyle = MaterialTheme.typography.headlineMedium.copy(color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box {
                        if (state.title.isEmpty()) {
                            Text(
                                "Title",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        inner()
                    }
                },
            )
            Text(
                if (state.isNew) "New note" else "Last modified ${formatDateTime(state.updatedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BasicTextField(
                value = state.body,
                onValueChange = viewModel::onBody,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 280.dp),
                decorationBox = { inner ->
                    Box {
                        if (state.body.isEmpty()) {
                            Text(
                                "Write something private\u2026",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        inner()
                    }
                },
            )
            Spacer(Modifier.height(16.dp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (state.status) {
                    SaveStatus.Saving -> "Saving\u2026"
                    SaveStatus.Saved -> "Autosaved \u00b7 encrypted on this device"
                    SaveStatus.Failed -> "Couldn't save. Your text is still here."
                    SaveStatus.Idle -> "${state.body.length} characters"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (state.status == SaveStatus.Failed) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { confirmDelete = true }) {
                VaultIcon(
                    VaultIcons.Trash,
                    contentDescription = "Delete note",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
    if (confirmDelete) {
        VaultDialog(
            title = "Delete this note?",
            onDismiss = { confirmDelete = false },
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                viewModel.delete(onClose)
            },
        ) { DialogText("The note will be removed from this device. This can't be undone.") }
    }
}
