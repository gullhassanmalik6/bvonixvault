package com.example.bvonixvault.data.vault

import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.VaultCategory
import com.example.bvonixvault.domain.model.VaultRecord
import com.example.bvonixvault.domain.model.VaultSnapshot
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    Json("JSON", "json", "application/json"),
    Csv("CSV", "csv", "text/csv"),
    Text("TXT", "txt", "text/plain"),
}

/**
 * Builds an unencrypted copy of chosen categories. Anyone who can open the saved
 * file can read it, so the screen asks for confirmation before it is written.
 * Documents are not part of readable exports. Photos and videos are listed by name and details,
 * and their files can be saved separately as copies.
 */
object ReadableExport {
    fun build(snapshot: VaultSnapshot, format: ExportFormat, categoryIds: Set<String>, exportedAt: Long): String {
        val categories = snapshot.categories
            .filter { it.id in categoryIds }
            .sortedBy { it.sortOrder }
        return when (format) {
            ExportFormat.Json -> json(snapshot, categories, exportedAt)
            ExportFormat.Csv -> csv(snapshot, categories)
            ExportFormat.Text -> text(snapshot, categories, exportedAt)
        }
    }

    /** One item in an export: a record, or for Photos & Videos, a file with its details. */
    private class Entry(val title: String, val fields: List<Pair<String, String>>)

    /**
     * Records of a category. Photos & Videos are files, so each one is listed by name with its type,
     * size, date added and any details written for it. The photo or video itself is not in the file.
     */
    private fun entries(snapshot: VaultSnapshot, category: VaultCategory): List<Entry> {
        val records = snapshot.recordsIn(category.id).sortedBy { it.title.lowercase() }
        fun VaultRecord.pairs() = fields.filter { it.value.isNotBlank() || category.id != DefaultCategoryIds.MEDIA }
            .map { it.label to it.value }
        if (category.id != DefaultCategoryIds.MEDIA) {
            return records.map { Entry(it.title, it.pairs()) }
        }
        val media = snapshot.documents.filter { it.isMedia }
        val described = media.mapNotNull { it.recordId }.toSet()
        val files = media.sortedBy { it.name.lowercase() }.map { document ->
            val details = document.recordId?.let { id -> snapshot.records.firstOrNull { it.id == id } }
            Entry(
                document.name,
                listOf(
                    "Type" to if (document.isVideo) "Video" else "Photo",
                    "Size" to "${document.sizeBytes} bytes",
                    "Added" to Instant.ofEpochMilli(document.addedAt).toString(),
                ) + details?.pairs().orEmpty(),
            )
        }
        return files + records.filter { it.id !in described }.map { Entry(it.title, it.pairs()) }
    }

    private fun json(
        snapshot: VaultSnapshot,
        categories: List<com.example.bvonixvault.domain.model.VaultCategory>,
        exportedAt: Long,
    ): String {
        val root = JSONObject()
        root.put("app", "Secure Vault")
        root.put("exportedAt", Instant.ofEpochMilli(exportedAt).toString())
        val list = JSONArray()
        categories.forEach { category ->
            val entry = JSONObject()
            entry.put("category", category.name)
            val records = JSONArray()
            entries(snapshot, category).forEach { record ->
                val item = JSONObject()
                item.put("title", record.title)
                val fields = JSONArray()
                record.fields.forEach { field ->
                    fields.put(JSONObject().put("label", field.first).put("value", field.second))
                }
                item.put("fields", fields)
                records.put(item)
            }
            entry.put("records", records)
            list.put(entry)
        }
        root.put("categories", list)
        return root.toString(2)
    }

    private fun csv(
        snapshot: VaultSnapshot,
        categories: List<com.example.bvonixvault.domain.model.VaultCategory>,
    ): String {
        val out = StringBuilder("Category,Title,Field,Value\r\n")
        categories.forEach { category ->
            entries(snapshot, category).forEach { record ->
                if (record.fields.isEmpty()) {
                    out.append(row(category.name, record.title, "", ""))
                }
                record.fields.forEach { field ->
                    out.append(row(category.name, record.title, field.first, field.second))
                }
            }
        }
        return out.toString()
    }

    private fun row(vararg cells: String): String =
        cells.joinToString(",", postfix = "\r\n") { cell -> "\"" + cell.replace("\"", "\"\"") + "\"" }

    private fun text(
        snapshot: VaultSnapshot,
        categories: List<com.example.bvonixvault.domain.model.VaultCategory>,
        exportedAt: Long,
    ): String {
        val out = StringBuilder("Secure Vault export\n")
        out.append("Exported ").append(Instant.ofEpochMilli(exportedAt)).append("\n")
        categories.forEach { category ->
            out.append("\n== ").append(category.name).append(" ==\n")
            entries(snapshot, category).forEach { record ->
                out.append("\n").append(record.title).append("\n")
                record.fields.forEach { field ->
                    out.append("  ").append(field.first).append(": ").append(field.second).append("\n")
                }
            }
        }
        return out.toString()
    }
}
