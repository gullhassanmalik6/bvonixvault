package com.example.bvonixvault.data.vault

import com.example.bvonixvault.domain.model.BackupEntry
import com.example.bvonixvault.domain.model.FieldTemplate
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.domain.model.VaultCategory
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.domain.model.VaultField
import com.example.bvonixvault.domain.model.VaultRecord
import com.example.bvonixvault.domain.model.VaultSnapshot
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** The stored bytes are damaged, truncated, or from a format this build cannot read. */
class VaultDataCorruptException(message: String = "Vault data could not be read") : Exception(message)

/**
 * Binary encoding of a [VaultSnapshot]. It carries no secrets of its own.
 * The result is encrypted as a whole before it is written anywhere, so
 * there is no separate "sensitive field" path to get wrong.
 *
 * Reads are bounded. A damaged file fails with [VaultDataCorruptException]
 * instead of allocating whatever length it claims.
 */
object VaultSnapshotCodec {
    /** 2 added a thumbnail name and a video length to each document. Version 1 still reads. */
    private const val FORMAT_VERSION = 2
    private const val MAX_STRING_BYTES = 8 * 1024 * 1024
    private const val MAX_COUNT = 200_000

    fun encode(snapshot: VaultSnapshot, includeDocuments: Boolean = true, includeBackups: Boolean = true): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(FORMAT_VERSION)
            out.writeInt(snapshot.categories.size)
            snapshot.categories.forEach { category ->
                out.writeText(category.id)
                out.writeText(category.name)
                out.writeText(category.description)
                out.writeText(category.iconKey)
                out.writeBoolean(category.isDefault)
                out.writeInt(category.sortOrder)
                out.writeInt(category.templates.size)
                category.templates.forEach { template ->
                    out.writeText(template.label)
                    out.writeText(template.type.name)
                }
            }
            out.writeInt(snapshot.records.size)
            snapshot.records.forEach { record ->
                out.writeText(record.id)
                out.writeText(record.categoryId)
                out.writeText(record.title)
                out.writeBoolean(record.pinned)
                out.writeLong(record.createdAt)
                out.writeLong(record.updatedAt)
                out.writeInt(record.fields.size)
                record.fields.forEach { field ->
                    out.writeText(field.id)
                    out.writeText(field.label)
                    out.writeText(field.type.name)
                    out.writeText(field.value)
                }
            }
            val documents = if (includeDocuments) snapshot.documents else emptyList()
            out.writeInt(documents.size)
            documents.forEach { document ->
                out.writeText(document.id)
                out.writeText(document.name)
                out.writeText(document.mimeType)
                out.writeLong(document.sizeBytes)
                out.writeText(document.storageName)
                out.writeLong(document.addedAt)
                out.writeBoolean(document.recordId != null)
                if (document.recordId != null) out.writeText(document.recordId)
                out.writeBoolean(document.thumbnailName != null)
                if (document.thumbnailName != null) out.writeText(document.thumbnailName)
                out.writeLong(document.durationMs)
            }
            val backups = if (includeBackups) snapshot.backups else emptyList()
            out.writeInt(backups.size)
            backups.forEach { backup ->
                out.writeText(backup.id)
                out.writeLong(backup.createdAt)
                out.writeText(backup.destination)
                out.writeText(backup.fileName)
                out.writeLong(backup.sizeBytes)
                out.writeBoolean(backup.verified)
            }
        }
        return bytes.toByteArray()
    }

    fun decode(bytes: ByteArray): VaultSnapshot {
        try {
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val version = input.readInt()
                if (version !in 1..FORMAT_VERSION) throw VaultDataCorruptException("Unsupported data version")
                val categories = List(input.readCount()) {
                    VaultCategory(
                        id = input.readText(),
                        name = input.readText(),
                        description = input.readText(),
                        iconKey = input.readText(),
                        isDefault = input.readBoolean(),
                        sortOrder = input.readInt(),
                        templates = List(input.readCount()) {
                            FieldTemplate(
                                label = input.readText(),
                                type = FieldType.fromName(input.readText()),
                            )
                        },
                    )
                }
                val records = List(input.readCount()) {
                    VaultRecord(
                        id = input.readText(),
                        categoryId = input.readText(),
                        title = input.readText(),
                        pinned = input.readBoolean(),
                        createdAt = input.readLong(),
                        updatedAt = input.readLong(),
                        fields = List(input.readCount()) {
                            VaultField(
                                id = input.readText(),
                                label = input.readText(),
                                type = FieldType.fromName(input.readText()),
                                value = input.readText(),
                            )
                        },
                    )
                }
                val documents = List(input.readCount()) {
                    val id = input.readText()
                    val name = input.readText()
                    val mime = input.readText()
                    val size = input.readLong()
                    val storage = input.readText()
                    val added = input.readLong()
                    val recordId = if (input.readBoolean()) input.readText() else null
                    // Version 1 files have no thumbnail or length.
                    val thumbnail = if (version >= 2 && input.readBoolean()) input.readText() else null
                    val duration = if (version >= 2) input.readLong() else 0L
                    VaultDocument(id, name, mime, size, storage, added, recordId, thumbnail, duration)
                }
                val backups = List(input.readCount()) {
                    BackupEntry(
                        id = input.readText(),
                        createdAt = input.readLong(),
                        destination = input.readText(),
                        fileName = input.readText(),
                        sizeBytes = input.readLong(),
                        verified = input.readBoolean(),
                    )
                }
                return VaultSnapshot(categories, records, documents, backups)
            }
        } catch (exception: VaultDataCorruptException) {
            throw exception
        } catch (_: IOException) {
            throw VaultDataCorruptException()
        } catch (_: RuntimeException) {
            throw VaultDataCorruptException()
        }
    }

    private fun DataOutputStream.writeText(value: String) {
        val encoded = value.encodeToByteArray()
        if (encoded.size > MAX_STRING_BYTES) throw IllegalArgumentException("Value is too large to store")
        writeInt(encoded.size)
        write(encoded)
    }

    private fun DataInputStream.readText(): String {
        val length = readInt()
        if (length < 0 || length > MAX_STRING_BYTES || length > available()) {
            throw VaultDataCorruptException()
        }
        val bytes = ByteArray(length)
        readFully(bytes)
        return bytes.decodeToString()
    }

    private fun DataInputStream.readCount(): Int {
        val count = readInt()
        if (count < 0 || count > MAX_COUNT) throw VaultDataCorruptException()
        return count
    }
}
