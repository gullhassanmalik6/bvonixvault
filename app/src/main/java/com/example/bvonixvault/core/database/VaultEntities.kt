package com.example.bvonixvault.core.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "vault_category",
    indices = [Index(value = ["sort_order"])],
)
data class VaultCategoryEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "vault_record",
    foreignKeys = [
        ForeignKey(
            entity = VaultCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["category_id"]),
        Index(value = ["is_pinned"]),
    ],
)
data class VaultRecordEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "is_pinned") val isPinned: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "content_schema_version") val contentSchemaVersion: Int,
)

/**
 * Non-sensitive values stay in [plainValue] inside the SQLCipher database.
 * Password and secret values will be stored as AES-GCM blobs in
 * [cipherValue] and [cipherNonce]. Record persistence is not connected yet.
 */
@Entity(
    tableName = "record_field",
    foreignKeys = [
        ForeignKey(
            entity = VaultRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["record_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["record_id"])],
)
data class RecordFieldEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "record_id") val recordId: String,
    @ColumnInfo(name = "label") val label: String,
    @ColumnInfo(name = "field_type") val fieldType: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "is_sensitive") val isSensitive: Boolean,
    @ColumnInfo(name = "plain_value") val plainValue: String?,
    @ColumnInfo(name = "cipher_value") val cipherValue: ByteArray?,
    @ColumnInfo(name = "cipher_nonce") val cipherNonce: ByteArray?,
)

@Entity(
    tableName = "secure_attachment",
    foreignKeys = [
        ForeignKey(
            entity = VaultRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["record_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["record_id"])],
)
data class SecureAttachmentEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "record_id") val recordId: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "storage_name") val storageName: String,
    @ColumnInfo(name = "nonce") val nonce: ByteArray,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "backup_metadata")
data class BackupMetadataEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "destination") val destination: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "verification_status") val verificationStatus: String,
    @ColumnInfo(name = "format_version") val formatVersion: Int,
)
