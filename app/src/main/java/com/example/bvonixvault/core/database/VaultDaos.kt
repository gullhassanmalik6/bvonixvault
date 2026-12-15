package com.example.bvonixvault.core.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultCategoryDao {
    @Query("SELECT * FROM vault_category ORDER BY sort_order ASC")
    fun observeAll(): Flow<List<VaultCategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: VaultCategoryEntity)

    @Query("DELETE FROM vault_category WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface VaultRecordDao {
    @Query(
        """
        SELECT * FROM vault_record
        WHERE (:categoryId IS NULL OR category_id = :categoryId)
        ORDER BY is_pinned DESC, updated_at DESC
        """,
    )
    fun observe(categoryId: String?): Flow<List<VaultRecordEntity>>

    @Query("SELECT COUNT(*) FROM vault_record")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: VaultRecordEntity)

    @Query("DELETE FROM vault_record WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface RecordFieldDao {
    @Query("SELECT * FROM record_field WHERE record_id = :recordId ORDER BY sort_order ASC")
    fun observeForRecord(recordId: String): Flow<List<RecordFieldEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(field: RecordFieldEntity)
}

@Dao
interface SecureAttachmentDao {
    @Query("SELECT COUNT(*) FROM secure_attachment")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(attachment: SecureAttachmentEntity)
}

@Dao
interface BackupMetadataDao {
    @Query("SELECT * FROM backup_metadata ORDER BY created_at DESC LIMIT 1")
    suspend fun latest(): BackupMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(metadata: BackupMetadataEntity)
}
