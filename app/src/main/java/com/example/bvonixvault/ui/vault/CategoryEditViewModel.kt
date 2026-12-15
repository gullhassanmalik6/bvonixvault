package com.example.bvonixvault.ui.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.domain.model.FieldTemplate
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.domain.model.VaultCategory
import com.example.bvonixvault.domain.model.VaultDataState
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

data class CategoryFormState(
    val ready: Boolean = false,
    val editingId: String? = null,
    val name: String = "",
    val description: String = "",
    val iconKey: String = "folder",
    val templates: List<FieldTemplate> = emptyList(),
    val nameError: String? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val dirty: Boolean = false,
    val finished: Boolean = false,
    val recordCount: Int = 0,
)

@HiltViewModel
class CategoryEditViewModel @Inject constructor(
    private val repository: VaultRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(CategoryFormState())
    val state: StateFlow<CategoryFormState> = _state.asStateFlow()
    private var started = false
    private var sortOrder = 0
    private var existingNames: List<String> = emptyList()

    fun start(categoryId: String?) {
        if (started) return
        started = true
        viewModelScope.launch {
            val snapshot = repository.state.filterIsInstance<VaultDataState.Ready>().first().snapshot
            val existing = categoryId?.let { snapshot.category(it) }
            sortOrder = (snapshot.categories.maxOfOrNull { it.sortOrder } ?: 0) + 1
            existingNames = snapshot.categories.filter { it.id != existing?.id }.map { it.name.lowercase() }
            _state.value = if (existing != null && !existing.isDefault) {
                sortOrder = existing.sortOrder
                CategoryFormState(
                    ready = true,
                    editingId = existing.id,
                    name = existing.name,
                    description = existing.description,
                    iconKey = existing.iconKey,
                    templates = existing.templates,
                    recordCount = snapshot.recordsIn(existing.id).size,
                )
            } else {
                CategoryFormState(
                    ready = true,
                    templates = listOf(FieldTemplate("Notes", FieldType.Multiline)),
                )
            }
        }
    }

    fun onName(value: String) = _state.update { it.copy(name = value.take(40), nameError = null, dirty = true) }
    fun onDescription(value: String) = _state.update { it.copy(description = value.take(60), dirty = true) }
    fun onIcon(key: String) = _state.update { it.copy(iconKey = key, dirty = true) }

    fun addTemplate(label: String, type: FieldType) {
        val clean = label.trim()
        if (clean.isEmpty()) return
        _state.update { current ->
            if (current.templates.any { it.label.equals(clean, ignoreCase = true) }) current
            else current.copy(templates = current.templates + FieldTemplate(clean, type), dirty = true)
        }
    }

    fun removeTemplate(template: FieldTemplate) = _state.update {
        it.copy(templates = it.templates - template, dirty = true)
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val name = current.name.trim()
        when {
            name.isEmpty() -> {
                _state.update { it.copy(nameError = "Give this category a name") }
                return
            }
            name.lowercase() in existingNames -> {
                _state.update { it.copy(nameError = "A category with this name already exists") }
                return
            }
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                repository.saveCategory(
                    VaultCategory(
                        id = current.editingId ?: UUID.randomUUID().toString(),
                        name = name,
                        description = current.description.trim().ifEmpty { "Custom category" },
                        iconKey = current.iconKey,
                        isDefault = false,
                        sortOrder = sortOrder,
                        templates = current.templates,
                    ),
                )
                _state.update { it.copy(saving = false, finished = true, dirty = false) }
            } catch (_: Exception) {
                _state.update { it.copy(saving = false, error = "The category could not be saved.") }
            }
        }
    }

    fun delete() {
        val id = _state.value.editingId ?: return
        viewModelScope.launch {
            try {
                repository.deleteCategory(id)
                _state.update { it.copy(finished = true, dirty = false) }
            } catch (_: Exception) {
                _state.update { it.copy(error = "The category could not be deleted.") }
            }
        }
    }
}
