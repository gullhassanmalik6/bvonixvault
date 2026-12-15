package com.example.bvonixvault.ui.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.VaultCategory
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.ui.components.ChipRow
import com.example.bvonixvault.ui.components.DashedActionCard
import com.example.bvonixvault.ui.components.EmptyState
import com.example.bvonixvault.ui.components.IconTile
import com.example.bvonixvault.ui.components.Page
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.StatusChip
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultFab
import com.example.bvonixvault.ui.components.VaultFilterChip
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultSearchField

class VaultActions(
    val onOpenCategory: (String) -> Unit,
    val onOpenDocuments: () -> Unit,
    val onOpenMedia: () -> Unit,
    val onOpenNotes: () -> Unit,
    val onOpenNote: (String) -> Unit,
    val onOpenRecord: (String) -> Unit,
    val onOpenDocument: (String) -> Unit,
    val onNewCategory: () -> Unit,
    val onNewRecord: (categoryId: String?) -> Unit,
)

private enum class CategoryView(val label: String) {
    All("All"),
    Recent("Recently updated"),
    Largest("Most records"),
    Custom("Custom"),
}

@Composable
fun VaultScreen(
    actions: VaultActions,
    viewModel: VaultDataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var view by rememberSaveable { mutableStateOf(CategoryView.All) }
    Page(
        title = "My Vault",
        fab = { VaultFab("Add record", VaultIcons.Plus) { actions.onNewRecord(null) } },
    ) {
        VaultDataBoundary(state = state, onRetry = viewModel::retryLoad) { snapshot ->
            VaultSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search your vault",
            )
            if (query.isBlank()) {
                ChipRow {
                    CategoryView.entries.forEach { option ->
                        VaultFilterChip(
                            label = option.label,
                            selected = view == option,
                            onClick = { view = option },
                        )
                    }
                }
                CategoryGrid(snapshot = snapshot, view = view, actions = actions)
            } else {
                SearchResults(snapshot = snapshot, query = query.trim(), actions = actions)
            }
        }
    }
}

private fun VaultSnapshot.countFor(category: VaultCategory): Int =
    when (category.id) {
        DefaultCategoryIds.DOCUMENTS -> documents.size
        DefaultCategoryIds.MEDIA -> documents.count { it.isMedia }
        else -> recordsIn(category.id).size
    }

private fun countText(snapshot: VaultSnapshot, category: VaultCategory): String {
    val count = snapshot.countFor(category)
    return when (category.id) {
        DefaultCategoryIds.DOCUMENTS -> countLabel(count, "file")
        DefaultCategoryIds.NOTES -> countLabel(count, "note")
        DefaultCategoryIds.MEDIA -> countLabel(count, "item")
        else -> countLabel(count, "record")
    }
}

@Composable
private fun CategoryGrid(snapshot: VaultSnapshot, view: CategoryView, actions: VaultActions) {
    val ordered = remember(snapshot, view) {
        val base = snapshot.categories.sortedBy { it.sortOrder }
        when (view) {
            CategoryView.All -> base
            CategoryView.Recent -> base.sortedByDescending { category ->
                snapshot.recordsIn(category.id).maxOfOrNull { it.updatedAt } ?: 0L
            }
            CategoryView.Largest -> base.sortedByDescending { snapshot.countFor(it) }
            CategoryView.Custom -> base.filter { !it.isDefault }
        }
    }
    if (view == CategoryView.Custom && ordered.isEmpty()) {
        EmptyState(
            icon = VaultIcons.Folder,
            title = "No custom categories yet",
            body = "Make a category for anything the built-in ones don't cover, with the fields you need.",
            actionLabel = "Add new category",
            onAction = actions.onNewCategory,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ordered.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { category ->
                    CategoryCard(
                        category = category,
                        countText = countText(snapshot, category),
                        onClick = {
                            when (category.id) {
                                DefaultCategoryIds.DOCUMENTS -> actions.onOpenDocuments()
                                DefaultCategoryIds.NOTES -> actions.onOpenNotes()
                                DefaultCategoryIds.MEDIA -> actions.onOpenMedia()
                                else -> actions.onOpenCategory(category.id)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Column(modifier = Modifier.weight(1f)) {}
            }
        }
    }
    DashedActionCard(
        text = "Add new category",
        icon = VaultIcons.Plus,
        onClick = actions.onNewCategory,
    )
}

@Composable
private fun CategoryCard(
    category: VaultCategory,
    countText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    VaultCard(
        modifier = modifier.fillMaxHeight(),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconTile(icon = VaultIcons.forKey(category.iconKey), size = 44.dp)
        Column {
            Text(category.name, style = MaterialTheme.typography.titleSmall)
            Text(
                category.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StatusChip(text = countText)
    }
}

@Composable
private fun SearchResults(snapshot: VaultSnapshot, query: String, actions: VaultActions) {
    val categories = snapshot.categories.filter {
        it.name.contains(query, ignoreCase = true) || it.description.contains(query, ignoreCase = true)
    }
    val records = snapshot.records.filter { it.title.contains(query, ignoreCase = true) }
    val documents = snapshot.documents.filter { it.name.contains(query, ignoreCase = true) }
    if (categories.isEmpty() && records.isEmpty() && documents.isEmpty()) {
        EmptyState(
            icon = VaultIcons.Search,
            title = "Nothing matches \u201c$query\u201d",
            body = "Search looks at category names, record titles and document names. It doesn't search inside protected values.",
        )
        return
    }
    if (categories.isNotEmpty()) {
        SectionHeader("Categories")
        categories.forEach { category ->
            VaultCard(
                onClick = {
                    when (category.id) {
                        DefaultCategoryIds.DOCUMENTS -> actions.onOpenDocuments()
                        DefaultCategoryIds.NOTES -> actions.onOpenNotes()
                        DefaultCategoryIds.MEDIA -> actions.onOpenMedia()
                        else -> actions.onOpenCategory(category.id)
                    }
                },
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconTile(icon = VaultIcons.forKey(category.iconKey))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(category.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            countText(snapshot, category),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    if (records.isNotEmpty()) {
        SectionHeader("Records")
        records.forEach { record ->
            RecordRow(
                record = record,
                category = snapshot.category(record.categoryId),
                onClick = {
                    if (record.categoryId == DefaultCategoryIds.NOTES) {
                        actions.onOpenNote(record.id)
                    } else {
                        actions.onOpenRecord(record.id)
                    }
                },
            )
        }
    }
    if (documents.isNotEmpty()) {
        SectionHeader("Documents")
        documents.forEach { document ->
            DocumentRow(document = document, onClick = { actions.onOpenDocument(document.id) })
        }
    }
}
