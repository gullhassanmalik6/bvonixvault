package com.example.bvonixvault.ui.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.domain.model.VaultDataState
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
    Default("Default"),
    Custom("Custom"),
}

private enum class SortOrder(val label: String) {
    Original("Original order"),
    Recent("Recently updated"),
    Largest("Most records"),
}

@Composable
fun VaultScreen(
    actions: VaultActions,
    viewModel: VaultDataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    VaultContent(state, actions, viewModel::retryLoad)
}

@Composable
internal fun VaultContent(state: VaultDataState, actions: VaultActions, retry: () -> Unit) {
    var sort by rememberSaveable { mutableStateOf(SortOrder.Original) }
    var menu by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var view by rememberSaveable { mutableStateOf(CategoryView.All) }
    Page(
        title = "My Vault",
        actions = {
            Box {
                IconButton(onClick = { menu = true }) {
                    VaultIcon(VaultIcons.Sort, contentDescription = "Sort categories, " + sort.label)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    SortOrder.entries.forEach { option ->
                        DropdownMenuItem(text = { Text(option.label) }, trailingIcon = {
                            if (sort == option) VaultIcon(VaultIcons.Check)
                        }, onClick = { sort = option; menu = false })
                    }
                }
            }
            FilledIconButton(onClick = { actions.onNewRecord(null) }) {
                VaultIcon(VaultIcons.Plus, contentDescription = "Add record")
            }
        },
    ) {
        VaultDataBoundary(state = state, onRetry = retry) { snapshot ->
            VaultSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search your vault",
            )
            if (query.isBlank()) {
                Row(Modifier.fillMaxWidth().selectableGroup()
                    .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
                    .padding(3.dp)) {
                    CategoryView.entries.forEach { option ->
                        val active = view == option
                        Box(Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                            .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .selectable(active, role = Role.Tab, onClick = { view = option })
                            .heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                            Text(option.label, style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                CategoryGrid(snapshot, view, sort, actions)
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
private fun CategoryGrid(snapshot: VaultSnapshot, view: CategoryView, sort: SortOrder, actions: VaultActions) {
    val ordered = remember(snapshot, view, sort) {
        val base = snapshot.categories.filter {
            when (view) {
                CategoryView.All -> true
                CategoryView.Default -> it.isDefault
                CategoryView.Custom -> !it.isDefault
            }
        }.sortedBy { it.sortOrder }
        when (sort) {
            SortOrder.Original -> base
            SortOrder.Recent -> base.sortedByDescending { category ->
                snapshot.recordsIn(category.id).maxOfOrNull { it.updatedAt } ?: 0L
            }
            SortOrder.Largest -> base.sortedByDescending { snapshot.countFor(it) }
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
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 292.dp * LocalDensity.current.fontScale) 1 else 2
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            (0..ordered.size).chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { index ->
                        val category = ordered.getOrNull(index)
                        if (category == null) {
                            DashedActionCard("Add category", VaultIcons.Plus, actions.onNewCategory,
                                Modifier.weight(1f).fillMaxHeight().heightIn(min = 88.dp))
                        } else {
                            CategoryCard(category, countText(snapshot, category), onClick = {
                                when (category.id) {
                                    DefaultCategoryIds.DOCUMENTS -> actions.onOpenDocuments()
                                    DefaultCategoryIds.NOTES -> actions.onOpenNotes()
                                    DefaultCategoryIds.MEDIA -> actions.onOpenMedia()
                                    else -> actions.onOpenCategory(category.id)
                                }
                            }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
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
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        IconTile(icon = VaultIcons.forKey(category.iconKey), size = 40.dp)
        Column {
            Text(category.name, style = MaterialTheme.typography.titleSmall)
            Text(countText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
