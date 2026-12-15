package com.example.bvonixvault.ui.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.domain.model.DefaultCategories
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultField
import com.example.bvonixvault.domain.model.VaultRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject

enum class SaveStatus { Idle, Saving, Saved, Failed }

data class NoteState(
    val ready: Boolean = false,
    val isNew: Boolean = true,
    val title: String = "",
    val body: String = "",
    val pinned: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val status: SaveStatus = SaveStatus.Idle,
    val deleted: Boolean = false,
)

/** Edits one note and saves it by itself shortly after you stop typing. */
@HiltViewModel
class NoteEditorViewModel @Inject constructor(
    private val repository: VaultRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(NoteState())
    val state: StateFlow<NoteState> = _state.asStateFlow()

    private var started = false
    private var noteId: String = UUID.randomUUID().toString()
    private var fieldId: String = UUID.randomUUID().toString()
    private var persisted = false
    private var autosave: Job? = null
    private val writeMutex = Mutex()

    fun start(existingId: String?) {
        if (started) return
        started = true
        viewModelScope.launch {
            val snapshot = repository.state.filterIsInstance<VaultDataState.Ready>().first().snapshot
            val note = existingId?.let { id -> snapshot.records.firstOrNull { it.id == id } }
            if (note != null) {
                noteId = note.id
                persisted = true
                val field = note.fields.firstOrNull { it.label == DefaultCategories.NOTE_BODY_LABEL }
                    ?: note.fields.firstOrNull { it.type == FieldType.Multiline }
                fieldId = field?.id ?: fieldId
                _state.value = NoteState(
                    ready = true,
                    isNew = false,
                    title = if (note.title == UNTITLED) "" else note.title,
                    body = field?.value.orEmpty(),
                    pinned = note.pinned,
                    createdAt = note.createdAt,
                    updatedAt = note.updatedAt,
                )
            } else {
                _state.value = NoteState(ready = true)
            }
        }
    }

    fun onTitle(value: String) {
        _state.update { it.copy(title = value, status = SaveStatus.Idle) }
        scheduleSave()
    }

    fun onBody(value: String) {
        _state.update { it.copy(body = value, status = SaveStatus.Idle) }
        scheduleSave()
    }

    fun togglePinned() {
        _state.update { it.copy(pinned = !it.pinned, status = SaveStatus.Idle) }
        scheduleSave()
    }

    private fun scheduleSave() {
        autosave?.cancel()
        autosave = viewModelScope.launch {
            delay(AUTOSAVE_DELAY_MS)
            persist()
        }
    }

    /** Saves right now, then calls [onDone]. Used when leaving the editor. */
    fun saveAndExit(onDone: () -> Unit) {
        autosave?.cancel()
        viewModelScope.launch {
            persist()
            onDone()
        }
    }

    private suspend fun persist() {
        writeMutex.withLock {
            val current = _state.value
            if (!current.ready || current.deleted) return
            // A brand-new note with nothing in it is not worth keeping.
            if (!persisted && current.title.isBlank() && current.body.isBlank()) return
            _state.update { it.copy(status = SaveStatus.Saving) }
            try {
                val now = System.currentTimeMillis()
                val created = if (current.createdAt > 0) current.createdAt else now
                repository.saveRecord(
                    VaultRecord(
                        id = noteId,
                        categoryId = DefaultCategoryIds.NOTES,
                        title = current.title.trim().ifEmpty { UNTITLED },
                        fields = listOf(
                            VaultField(fieldId, DefaultCategories.NOTE_BODY_LABEL, FieldType.Multiline, current.body),
                        ),
                        pinned = current.pinned,
                        createdAt = created,
                        updatedAt = now,
                    ),
                )
                persisted = true
                _state.update {
                    it.copy(status = SaveStatus.Saved, isNew = false, createdAt = created, updatedAt = now)
                }
            } catch (_: Exception) {
                _state.update { it.copy(status = SaveStatus.Failed) }
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        autosave?.cancel()
        viewModelScope.launch {
            writeMutex.withLock {
                _state.update { it.copy(deleted = true) }
                if (persisted) {
                    try {
                        repository.deleteRecord(noteId)
                    } catch (_: Exception) {
                        // Leaving the editor shows the list again; a note that failed to delete stays there.
                    }
                }
            }
            onDone()
        }
    }

    private companion object {
        const val AUTOSAVE_DELAY_MS = 800L
        const val UNTITLED = "Untitled note"
    }
}
