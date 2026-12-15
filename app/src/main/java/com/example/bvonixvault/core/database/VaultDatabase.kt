package com.example.bvonixvault.core.database

import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(
    entities = [
        VaultCategoryEntity::class,
        VaultRecordEntity::class,
        RecordFieldEntity::class,
        SecureAttachmentEntity::class,
        BackupMetadataEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun categoryDao(): VaultCategoryDao
    abstract fun recordDao(): VaultRecordDao
    abstract fun fieldDao(): RecordFieldDao
    abstract fun attachmentDao(): SecureAttachmentDao
    abstract fun backupDao(): BackupMetadataDao
}
