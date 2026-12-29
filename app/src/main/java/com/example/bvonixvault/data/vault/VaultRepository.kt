package com.example.bvonixvault.data.vault

import android.content.Context
import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.domain.model.BackupEntry
import com.example.bvonixvault.domain.model.DefaultCategories
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.VaultCategory
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.domain.model.VaultRecord
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.domain.session.VaultSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** The vault is locked, so nothing can be read or saved. */
class VaultLockedException : Exception()

/**
 * Holds the decrypted vault in memory while it is unlocked, and writes every
 * change to the encrypted file before the screen sees it.
 *
 * On lock the decrypted snapshot is dropped. Strings and objects are
 * garbage collected, not wiped, so this narrows exposure and does not
 * remove it.
 */
@Singleton
class VaultRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val session: VaultSession,
    cipher: AesGcmCipher,
) {
    private val root = File(context.noBackupFilesDir, "vault-data")
    private val vaultFile = EncryptedVaultFile(File(root, "vault.svdb"), cipher)
    private val documents = EncryptedDocumentStore(File(root, "documents"), cipher)
    private val writeLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow<VaultDataState>(VaultDataState.Locked)
    val state: StateFlow<VaultDataState> = mutableState.asStateFlow()

    init {
        scope.launch {
            session.isUnlocked.collect { unlocked ->
                if (unlocked) load() else mutableState.value = VaultDataState.Locked
            }
        }
    }

    suspend fun reload() = load()

    private suspend fun load() {
        mutableState.value = VaultDataState.Loading
        writeLock.withLock {
            val result = try {
                val snapshot = session.withKey { key ->
                    if (vaultFile.exists()) {
                        vaultFile.read(key)
                    } else {
                        val fresh = VaultSnapshot(DefaultCategories.all, emptyList(), emptyList(), emptyList())
                        vaultFile.write(key, fresh)
                        fresh
                    }
                }
                if (snapshot == null) {
                    VaultDataState.Locked
                } else {
                    VaultDataState.Ready(ensureDefaults(snapshot))
                }
            } catch (_: VaultDataCorruptException) {
                VaultDataState.Failed(
                    "The vault data file could not be read. It was not changed. " +
                        "Restore from an encrypted backup if this keeps happening.",
                )
            } catch (_: Exception) {
                VaultDataState.Failed("The vault data could not be opened.")
            }
            mutableState.value = result
        }
    }

    /** Re-adds a default category if an older file lacks it. Never removes anything. */
    private fun ensureDefaults(snapshot: VaultSnapshot): VaultSnapshot {
        val missing = DefaultCategories.all.filter { default -> snapshot.categories.none { it.id == default.id } }
        return if (missing.isEmpty()) snapshot else snapshot.copy(categories = snapshot.categories + missing)
    }

    private fun current(): VaultSnapshot =
        (mutableState.value as? VaultDataState.Ready)?.snapshot ?: throw VaultLockedException()

    /** Applies [transform], writes it encrypted, and only then publishes it. */
    private suspend fun update(transform: (VaultSnapshot) -> VaultSnapshot) {
        withContext(Dispatchers.IO) {
            writeLock.withLock {
                val next = transform(current())
                val written = session.withKey { key -> vaultFile.write(key, next) }
                if (written == null) throw VaultLockedException()
                mutableState.value = VaultDataState.Ready(next)
            }
        }
    }

    suspend fun saveRecord(record: VaultRecord) = update { snapshot ->
        val exists = snapshot.records.any { it.id == record.id }
        snapshot.copy(
            records = if (exists) {
                snapshot.records.map { if (it.id == record.id) record else it }
            } else {
                snapshot.records + record
            },
        )
    }

    /**
     * Deletes a record. Its attached files are deleted too, unless [keepDocuments] is set,
     * in which case they stay in the vault and are no longer attached to anything.
     */
    suspend fun deleteRecord(id: String, keepDocuments: Boolean = false) {
        val attached = if (keepDocuments) emptyList() else current().documents.filter { it.recordId == id }
        update { snapshot ->
            snapshot.copy(
                records = snapshot.records.filterNot { it.id == id },
                documents = if (keepDocuments) {
                    snapshot.documents.map { if (it.recordId == id) it.copy(recordId = null) else it }
                } else {
                    snapshot.documents.filterNot { it.recordId == id }
                },
            )
        }
        attached.forEach { deleteFiles(it) }
    }

    private fun deleteFiles(document: VaultDocument) {
        documents.delete(document.storageName)
        document.thumbnailName?.let { documents.delete(it) }
    }

    suspend fun saveCategory(category: VaultCategory) = update { snapshot ->
        val exists = snapshot.categories.any { it.id == category.id }
        snapshot.copy(
            categories = if (exists) {
                snapshot.categories.map { if (it.id == category.id) category else it }
            } else {
                snapshot.categories + category
            },
        )
    }

    /** Records in a deleted custom category move to Other Data. Default categories cannot be deleted. */
    suspend fun deleteCategory(id: String) = update { snapshot ->
        val target = snapshot.category(id)
        if (target == null || target.isDefault) return@update snapshot
        snapshot.copy(
            categories = snapshot.categories.filterNot { it.id == id },
            records = snapshot.records.map {
                if (it.categoryId == id) it.copy(categoryId = DefaultCategoryIds.OTHER) else it
            },
        )
    }

    /**
     * Encrypts [bytes] into the vault. A photo or video can come with a small [thumbnail]
     * (JPEG bytes) that is encrypted separately, so the gallery doesn't have to decrypt
     * whole files to draw its grid.
     */
    suspend fun addDocument(
        name: String,
        mimeType: String,
        bytes: ByteArray,
        recordId: String?,
        thumbnail: ByteArray? = null,
        durationMs: Long = 0L,
        id: String = UUID.randomUUID().toString(),
        addedAt: Long = System.currentTimeMillis(),
    ): VaultDocument {
        val storageName = session.withKey { key -> documents.write(key, bytes) } ?: throw VaultLockedException()
        val thumbnailName = try {
            thumbnail?.let { jpeg -> session.withKey { key -> documents.write(key, jpeg) } }
        } catch (exception: Exception) {
            documents.delete(storageName)
            throw exception
        }
        val document = VaultDocument(
            id = id,
            name = name,
            mimeType = mimeType,
            sizeBytes = bytes.size.toLong(),
            storageName = storageName,
            addedAt = addedAt,
            recordId = recordId,
            thumbnailName = thumbnailName,
            durationMs = durationMs,
        )
        try {
            update { it.copy(documents = it.documents + document) }
        } catch (exception: Exception) {
            deleteFiles(document)
            throw exception
        }
        return document
    }

    suspend fun readDocument(document: VaultDocument): ByteArray = withContext(Dispatchers.IO) {
        session.withKey { key -> documents.read(key, document.storageName) } ?: throw VaultLockedException()
    }

    /** The stored thumbnail, or null if this document has none or it can't be read. */
    suspend fun readThumbnail(document: VaultDocument): ByteArray? = withContext(Dispatchers.IO) {
        val name = document.thumbnailName ?: return@withContext null
        try {
            session.withKey { key -> documents.read(key, name) }
        } catch (_: VaultDataCorruptException) {
            null
        }
    }

    suspend fun deleteDocument(id: String) = deleteDocuments(setOf(id))

    /**
     * Deletes files in one write. A details record made for a photo or video goes with it
     * when no other file uses that record.
     */
    suspend fun deleteDocuments(ids: Set<String>) {
        val doomed = current().documents.filter { it.id in ids }
        if (doomed.isEmpty()) return
        update { snapshot ->
            val remaining = snapshot.documents.filterNot { it.id in ids }
            val orphanedDetails = doomed.mapNotNull { it.recordId }.toSet().filter { recordId ->
                val record = snapshot.records.firstOrNull { it.id == recordId }
                record?.categoryId == DefaultCategoryIds.MEDIA && remaining.none { it.recordId == recordId }
            }.toSet()
            snapshot.copy(
                documents = remaining,
                records = snapshot.records.filterNot { it.id in orphanedDetails },
            )
        }
        doomed.forEach { deleteFiles(it) }
    }

    /** Attaches an existing file to a record, or detaches it when [recordId] is null. */
    suspend fun linkDocument(documentId: String, recordId: String?) = update { snapshot ->
        snapshot.copy(
            documents = snapshot.documents.map { if (it.id == documentId) it.copy(recordId = recordId) else it },
        )
    }

    suspend fun recordBackup(entry: BackupEntry) = update { it.copy(backups = listOf(entry) + it.backups) }

    /**
     * Adds the categories and records from a restored backup. Items whose id
     * already exists keep the current version.
     */
    suspend fun mergeFrom(restored: VaultSnapshot) = update { snapshot ->
        val knownCategories = snapshot.categories.map { it.id }.toSet()
        val knownRecords = snapshot.records.map { it.id }.toSet()
        snapshot.copy(
            categories = snapshot.categories + restored.categories.filter { it.id !in knownCategories },
            records = snapshot.records + restored.records.filter { it.id !in knownRecords },
        )
    }

    /**
     * Replaces categories and records. Documents and backup history stay. A document whose
     * record is no longer there is kept and simply stops being attached to one.
     */
    suspend fun replaceFrom(restored: VaultSnapshot) = update { snapshot ->
        val withDefaults = ensureDefaults(restored)
        val validCategories = withDefaults.categories.map { it.id }.toSet()
        val records = withDefaults.records.filter { it.categoryId in validCategories }
        val recordIds = records.map { it.id }.toSet()
        snapshot.copy(
            categories = withDefaults.categories,
            records = records,
            documents = snapshot.documents.map { doc ->
                if (doc.recordId != null && doc.recordId !in recordIds) doc.copy(recordId = null) else doc
            },
        )
    }

    /** Decrypts the stored file and parses it. True means it opened cleanly. */
    suspend fun verifyIntegrity(): Boolean = withContext(Dispatchers.IO) {
        writeLock.withLock {
            try {
                session.withKey { key -> vaultFile.read(key) } != null
            } catch (_: Exception) {
                false
            }
        }
    }

    fun storageBytes(): StorageUsage = StorageUsage(
        dataBytes = vaultFile.sizeBytes(),
        documentBytes = documents.totalBytes(),
    )

    /** Deletes every vault data file. The caller removes the wrapped key. */
    suspend fun wipeAll() = withContext(Dispatchers.IO) {
        writeLock.withLock {
            File(root, "drive").deleteRecursively()
            vaultFile.delete()
            documents.deleteAll()
            mutableState.value = VaultDataState.Locked
        }
    }
}

data class StorageUsage(val dataBytes: Long, val documentBytes: Long) {
    val totalBytes: Long get() = dataBytes + documentBytes
}
