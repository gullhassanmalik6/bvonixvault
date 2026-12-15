package com.example.bvonixvault.ui.vault

import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.ui.components.EmptyState
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.VaultFab
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultSearchField

/** The records inside one category. */
@Composable
fun CategoryScreen(
    categoryId: String,
    onBack: () -> Unit,
    onOpenRecord: (String) -> Unit,
    onNewRecord: (String) -> Unit,
    onEditCategory: (String) -> Unit,
    viewModel: VaultDataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val category = (state as? VaultDataState.Ready)?.snapshot?.category(categoryId)
    Page(
        title = category?.name ?: "Category",
        onBack = onBack,
        actions = {
            if (category != null && !category.isDefault) {
                IconButton(onClick = { onEditCategory(categoryId) }) {
                    VaultIcon(VaultIcons.Edit, contentDescription = "Edit category")
                }
            }
        },
        fab = if (category != null) {
            { VaultFab("Add record", VaultIcons.Plus) { onNewRecord(categoryId) } }
        } else {
            null
        },
    ) {
        VaultDataBoundary(state = state, onRetry = viewModel::retryLoad) { snapshot ->
            val current = snapshot.category(categoryId)
            if (current == null) {
                EmptyState(
                    icon = VaultIcons.Folder,
                    title = "This category no longer exists",
                    body = "It may have been deleted.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
                return@VaultDataBoundary
            }
            val all = snapshot.recordsIn(categoryId).sortedByDescending { it.updatedAt }
            if (all.isEmpty()) {
                val isMedia = current.id == DefaultCategoryIds.MEDIA
                EmptyState(
                    icon = VaultIcons.forKey(current.iconKey),
                    title = if (isMedia) "No photos or videos yet" else "No records in ${current.name} yet",
                    body = if (isMedia) {
                        "Add a record with photos or videos, plus the date, place and people. Files are encrypted on this device."
                    } else {
                        "Add one and it is saved encrypted on this device."
                    },
                    actionLabel = if (isMedia) "Add photos or videos" else "Add record",
                    onAction = { onNewRecord(categoryId) },
                )
                return@VaultDataBoundary
            }
            VaultSearchField(value = query, onValueChange = { query = it }, placeholder = "Search ${current.name}")
            val shown = if (query.isBlank()) all else all.filter { it.title.contains(query.trim(), ignoreCase = true) }
            if (shown.isEmpty()) {
                EmptyState(
                    icon = VaultIcons.Search,
                    title = "No matching records",
                    body = "Search looks at record titles only.",
                )
            }
            shown.forEach { record ->
                RecordRow(
                record = record,
                category = current,
                onClick = { onOpenRecord(record.id) },
                subtitle = if (current.id == DefaultCategoryIds.MEDIA) {
                    mediaSubtitle(record, snapshot.documents)
                } else {
                    recordSubtitle(record)
                },
            )
            }
        }
    }
}