package com.example.bvonixvault.ui.vault

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.data.vault.DocumentImporter
import com.example.bvonixvault.data.vault.ImportOutcome
import com.example.bvonixvault.data.vault.VaultImporter
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.FieldTemplate
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultField
import com.example.bvonixvault.domain.model.VaultRecord
import com.example.bvonixvault.domain.model.VaultSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class FormField(
    val id: String,
    val label: String,
    val type: FieldType,
    val value: String = "",
    val custom: Boolean = false,
)

data class PendingAttachment(val uri: Uri, val name: String)

data class RecordFormState(
    val ready: Boolean = false,
    val editingId: String? = null,
    val title: String = "",
    val categoryId: String = DefaultCategoryIds.PERSONAL,
    val fields: List<FormField> = emptyList(),
    val attachments: List<PendingAttachment> = emptyList(),
    val categories: List<Pair<String, String>> = emptyList(),
    val titleError: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val dirty: Boolean = false,
    val saved: Boolean = false,
    val notice: String? = null,
)

@HiltViewModel
class RecordFormViewModel @Inject constructor(
    private val repository: VaultRepository,
    private val importer: VaultImporter,
) : ViewModel() {
    private val _state = MutableStateFlow(RecordFormState())
    val state: StateFlow<RecordFormState> = _state.asStateFlow()

    private var snapshot: VaultSnapshot = VaultSnapshot.Empty
    private var started = false
    private var createdAt = 0L

    /** A photo or video already in the vault that this new record describes. */
    private var describedDocumentId: String? = null

    fun start(recordId: String?, categoryId: String?, describeDocumentId: String? = null) {
        if (started) return
        started = true
        viewModelScope.launch {
            val ready = repository.state.filterIsInstance<VaultDataState.Ready>().first()
            snapshot = ready.snapshot
            val choices = snapshot.categories
                .filter { it.id != DefaultCategoryIds.DOCUMENTS }
                // Photos and videos are added from the gallery. A details record exists only for one of those.
                .filter { it.id != DefaultCategoryIds.MEDIA || recordId != null || describeDocumentId != null }
                .sortedBy { it.sortOrder }
                .map { it.id to it.name }
            val existing = recordId?.let { id -> snapshot.records.firstOrNull { it.id == id } }
            if (existing != null) {
                createdAt = existing.createdAt
                val category = snapshot.category(existing.categoryId)
                val templateLabels = category?.templates.orEmpty().map { it.label }
                val stored = existing.fields.map {
                    FormField(it.id, it.label, it.type, it.value, custom = it.label !in templateLabels)
                }
                // Template fields the record never filled in are offered again, in template order.
                val missing = category?.templates.orEmpty()
                    .filter { template -> stored.none { it.label == template.label } }
                    .map { newField(it) }
                _state.value = RecordFormState(
                    ready = true,
                    editingId = existing.id,
                    title = existing.title,
                    categoryId = existing.categoryId,
                    fields = ordered(category?.templates.orEmpty(), stored + missing),
                    categories = choices,
                )
            } else {
                val chosen = categoryId?.takeIf { id -> choices.any { it.first == id } }
                    ?: choices.firstOrNull { it.first == DefaultCategoryIds.PERSONAL }?.first
                    ?: choices.firstOrNull()?.first
                    ?: DefaultCategoryIds.OTHER
                val category = snapshot.category(chosen)
                val described = describeDocumentId?.let { id -> snapshot.documents.firstOrNull { it.id == id } }
                describedDocumentId = described?.id
                _state.value = RecordFormState(
                    ready = true,
                    categoryId = chosen,
                    title = described?.name?.substringBeforeLast('.').orEmpty(),
                    fields = category?.templates.orEmpty().map { newField(it) },
                    categories = choices,
                )
            }
        }
    }

    private fun newField(template: FieldTemplate) =
        FormField(UUID.randomUUID().toString(), template.label, template.type)

    private fun ordered(templates: List<FieldTemplate>, fields: List<FormField>): List<FormField> {
        val fromTemplates = templates.mapNotNull { template ->
            fields.firstOrNull { !it.custom && it.label == template.label }
        }
        return fromTemplates + fields.filter { it !in fromTemplates }
    }

    fun onTitleChange(value: String) = _state.update {
        it.copy(title = value, titleError = false, dirty = true)
    }

    fun onFieldChange(id: String, value: String) = _state.update { current ->
        current.copy(
            fields = current.fields.map { if (it.id == id) it.copy(value = value) else it },
            dirty = true,
        )
    }

    fun removeField(id: String) = _state.update { current ->
        current.copy(fields = current.fields.filterNot { it.id == id }, dirty = true)
    }

    fun addField(label: String, type: FieldType) {
        val clean = label.trim()
        if (clean.isEmpty()) return
        _state.update { current ->
            current.copy(
                fields = current.fields + FormField(UUID.randomUUID().toString(), clean, type, custom = true),
                dirty = true,
            )
        }
    }

    /** Switching category swaps the empty template fields and keeps everything the user typed. */
    fun onCategoryChange(categoryId: String) {
        _state.update { current ->
            if (current.categoryId == categoryId) return@update current
            val templates = snapshot.category(categoryId)?.templates.orEmpty()
            val kept = current.fields.filter { it.custom || it.value.isNotBlank() }
            val fromTemplates = templates.map { template ->
                kept.firstOrNull { !it.custom && it.label == template.label && it.type == template.type }
                    ?: newField(template)
            }
            val extras = kept.filter { it !in fromTemplates }
            current.copy(categoryId = categoryId, fields = fromTemplates + extras, dirty = true)
        }
    }

    fun addAttachment(uri: Uri, name: String) = _state.update { current ->
        if (current.attachments.any { it.uri == uri }) current
        else current.copy(attachments = current.attachments + PendingAttachment(uri, name), dirty = true)
    }

    fun removeAttachment(uri: Uri) = _state.update { current ->
        current.copy(attachments = current.attachments.filterNot { it.uri == uri })
    }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    fun save() {
        val current = _state.value
        if (current.saving) return
        if (current.title.isBlank()) {
            _state.update { it.copy(titleError = true) }
            return
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val id = current.editingId ?: UUID.randomUUID().toString()
                val record = VaultRecord(
                    id = id,
                    categoryId = current.categoryId,
                    title = current.title.trim(),
                    fields = current.fields
                        .filter { it.value.isNotBlank() }
                        .map { VaultField(it.id, it.label, it.type, it.value) },
                    pinned = false,
                    createdAt = if (createdAt > 0) createdAt else now,
                    updatedAt = now,
                )
                repository.saveRecord(record)
                describedDocumentId?.let { repository.linkDocument(it, id) }
                var skipped = 0
                current.attachments.forEach { attachment ->
                    if (importer.import(attachment.uri, id) !is ImportOutcome.Added) skipped++
                }
                val limit = DocumentImporter.MAX_BYTES / (1024 * 1024)
                _state.update {
                    it.copy(
                        saving = false,
                        saved = true,
                        dirty = false,
                        notice = if (skipped > 0) {
                            "${if (skipped == 1) "1 file was" else "$skipped files were"} not added. " +
                                "Files over $limit MB, or ones that couldn't be read, are skipped."
                        } else {
                            null
                        },
                    )
                }
            } catch (_: Exception) {
                _state.update {
                    it.copy(saving = false, error = "The record could not be saved. Nothing was changed.")
                }
            }
        }
    }
}
