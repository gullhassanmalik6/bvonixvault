package com.example.bvonixvault.ui.backup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.data.drive.BackupOptions
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.ui.components.formatSize

private data class Choice(val key: String, val name: String, val detail: String, val version: String)

@Composable
internal fun DriveItemPicker(
    snapshot: VaultSnapshot,
    options: BackupOptions,
    busy: Boolean,
    toggle: (String) -> Unit,
    close: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val choices = remember(snapshot, query) {
        buildList {
            snapshot.records.forEach {
                add(Choice("r:${it.id}", it.title, snapshot.category(it.categoryId)?.name ?: "Record",
                    "r:${it.id}:${it.updatedAt}"))
            }
            snapshot.documents.forEach {
                add(Choice("f:${it.id}", it.name, formatSize(it.sizeBytes),
                    "f:${it.id}:${it.storageName}:${it.recordId}"))
            }
        }.filter { it.name.contains(query.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Include in Drive backups") },
        confirmButton = { TextButton(onClick = close, enabled = !busy) { Text("Done") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Changes apply to future Drive copies. New items are included automatically. Attachments are selected separately. Existing backups stay unchanged.")
                OutlinedTextField(value = query, onValueChange = { query = it },
                    label = { Text("Find a record or file") }, singleLine = true)
                if (choices.isEmpty()) Text("No matching items")
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(choices, key = { it.key }) { item ->
                        val checked = item.key !in options.excluded
                        val status = when {
                            !checked -> "Excluded"
                            item.version in options.covered -> "In last automatic backup"
                            options.automatic -> "Pending"
                            else -> "Selected"
                        }
                        Row(
                            Modifier.fillMaxWidth().toggleable(checked, enabled = !busy, role = Role.Checkbox,
                                onValueChange = { toggle(item.key) }).padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked, null)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium)
                                Text("${item.detail} · $status", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
    )
}
