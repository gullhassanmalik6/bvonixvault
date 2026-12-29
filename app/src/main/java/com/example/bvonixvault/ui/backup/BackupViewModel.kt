package com.example.bvonixvault.ui.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.data.vault.BackupChunkKind
import com.example.bvonixvault.data.vault.BackupCodec
import com.example.bvonixvault.data.vault.ExportFormat
import com.example.bvonixvault.data.vault.ReadableExport
import com.example.bvonixvault.data.vault.VaultLockedException
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.data.vault.VaultSnapshotCodec
import com.example.bvonixvault.domain.model.BackupEntry
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.domain.policy.MasterPasswordPolicy
import com.example.bvonixvault.ui.gate.AutoLockGuard
import com.example.bvonixvault.ui.vault.ImportProgress
import com.example.bvonixvault.ui.vault.countLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.util.UUID
import javax.inject.Inject

/** An encrypted export that is waiting for the user to pick where to save it. */
private class StagedExport(
    val passphrase: CharArray,
    val categoryIds: Set<String>?,
    val recordInHistory: Boolean,
    val includeMedia: Boolean,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: VaultRepository,
    private val codec: BackupCodec,
    private val policy: MasterPasswordPolicy,
    private val guard: AutoLockGuard,
) : ViewModel() {
    val vault: StateFlow<VaultDataState> = repository.state

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private var staged: StagedExport? = null

    private val _backupProgress = MutableStateFlow<ImportProgress?>(null)

    /** How far adding photos and videos to a backup has got, or null. */
    val backupProgress: StateFlow<ImportProgress?> = _backupProgress.asStateFlow()

    private val _mediaProgress = MutableStateFlow<ImportProgress?>(null)

    /** How far saving photo and video copies has got, or null when nothing is being saved. */
    val mediaProgress: StateFlow<ImportProgress?> = _mediaProgress.asStateFlow()

    /**
     * Decrypts every photo and video, one at a time, and saves a readable copy in the folder at [tree].
     * The screen has already warned that these copies are not encrypted.
     */
    fun saveMediaCopies(tree: Uri, onResult: (String) -> Unit) {
        if (_mediaProgress.value != null) return
        viewModelScope.launch {
            val documents = (repository.state.value as? VaultDataState.Ready)?.snapshot?.documents
                .orEmpty().filter { it.isMedia }.sortedBy { it.addedAt }
            var saved = 0
            var failed = 0
            try {
                val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                documents.forEachIndexed { index, document ->
                    _mediaProgress.value = ImportProgress(done = index, total = documents.size)
                    try {
                        withContext(Dispatchers.IO) {
                            val bytes = repository.readDocument(document)
                            try {
                                val target = DocumentsContract.createDocument(
                                    context.contentResolver,
                                    parent,
                                    document.mimeType,
                                    document.name,
                                ) ?: throw IllegalStateException("Cannot create a file there")
                                context.contentResolver.openOutputStream(target, "w")?.use { it.write(bytes) }
                                    ?: throw IllegalStateException("Cannot write to that file")
                            } finally {
                                bytes.wipe()
                            }
                        }
                        saved++
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        failed++
                    } catch (_: OutOfMemoryError) {
                        failed++
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                failed = documents.size - saved
            } finally {
                _mediaProgress.value = null
            }
            onResult(
                when {
                    documents.isEmpty() -> "There are no photos or videos to save."
                    failed == 0 -> "Saved ${countLabel(saved, "copy", "copies")}. They are not encrypted."
                    saved == 0 -> "The copies could not be saved. Pick a different folder and try again."
                    else -> "Saved $saved. ${countLabel(failed, "item")} could not be saved. The copies are not encrypted."
                },
            )
        }
    }
    fun expectExternalScreen() = guard.expectExternalScreen()

    fun retryLoad() {
        viewModelScope.launch { repository.reload() }
    }

    fun rejection(passphrase: CharArray, confirmation: CharArray) = policy.rejection(passphrase, confirmation)

    fun strength(passphrase: CharArray) = policy.strength(passphrase)

    /** Keeps the passphrase in memory only until the file picker returns. */
    fun stage(
        passphrase: CharArray,
        categoryIds: Set<String>?,
        recordInHistory: Boolean,
        includeMedia: Boolean = false,
    ) {
        staged?.passphrase?.wipe()
        staged = StagedExport(passphrase, categoryIds, recordInHistory, includeMedia)
    }

    fun cancelStaged() {
        staged?.passphrase?.wipe()
        staged = null
    }

    /** Encrypts the staged data, writes it to [uri], then reads it back to check it opens. */
    fun writeStaged(uri: Uri, onResult: (success: Boolean, message: String) -> Unit) {
        val pending = staged
        staged = null
        if (pending == null) {
            onResult(false, "That backup was not started. Please try again.")
            return
        }
        _busy.value = true
        viewModelScope.launch {
            try {
                val full = (repository.state.value as? VaultDataState.Ready)?.snapshot
                    ?: throw IllegalStateException("Vault is not open")
                val snapshot = filtered(full, pending.categoryIds)
                val media = if (pending.categoryIds == null) {
                    full.documents.filter { !it.isMedia || pending.includeMedia }
                } else if (pending.includeMedia && DefaultCategoryIds.MEDIA in pending.categoryIds) {
                    full.documents.filter { it.isMedia }.sortedBy { it.addedAt }
                } else {
                    emptyList()
                }
                val fileName = displayName(uri) ?: "backup.svbackup"
                var skipped = 0
                val verified = if (media.isEmpty()) {
                    withContext(Dispatchers.IO) {
                        val bytes = codec.create(snapshot, pending.passphrase)
                        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                            ?: throw IllegalStateException("Cannot write to that location")
                        val readBack = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        try {
                            val reopened = readBack?.let { codec.open(it, pending.passphrase) }
                            reopened != null &&
                                reopened.records.size == snapshot.records.size &&
                                reopened.categories.size == snapshot.categories.size
                        } catch (_: Exception) {
                            false
                        } finally {
                            bytes.wipe()
                        }
                    }
                } else {
                    val result = writeWithMedia(uri, snapshot, media, pending.passphrase)
                    skipped = result.skipped
                    result.verified
                }
                val size = withContext(Dispatchers.IO) { sizeOf(uri) }
                if (pending.recordInHistory) {
                    repository.recordBackup(
                        BackupEntry(
                            id = UUID.randomUUID().toString(),
                            createdAt = System.currentTimeMillis(),
                            destination = "Location you chose",
                            fileName = fileName,
                            sizeBytes = size,
                            verified = verified,
                        ),
                    )
                }
                if (skipped > 0) {
                    onResult(false, "Partial backup. $skipped files could not be read. Keep your originals and retry.")
                } else if (verified) {
                    val included = when {
                        media.isEmpty() -> ""
                        skipped == 0 -> " It includes ${countLabel(media.size, "file")}."
                        else -> " It includes ${media.size - skipped} of ${media.size} files. " +
                            "$skipped could not be read."
                    }
                    onResult(true, "Saved and checked: $fileName. It opens with your passphrase.$included")
                } else {
                    onResult(false, "The file was saved but could not be checked. Make another backup to be safe.")
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                onResult(false, "Backup could not be confirmed. Keep the originals and retry.")
            } finally {
                pending.passphrase.wipe()
                _busy.value = false
                _backupProgress.value = null
            }
        }
    }

    private class StreamResult(val verified: Boolean, val skipped: Int)

    /** Writes a version 2 backup, one photo or video at a time, then reads all of it back to check. */
    private suspend fun writeWithMedia(
        uri: Uri,
        snapshot: VaultSnapshot,
        media: List<VaultDocument>,
        passphrase: CharArray,
    ): StreamResult = withContext(Dispatchers.IO) {
        var skipped = 0
        val raw = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IllegalStateException("Cannot write to that location")
        BufferedOutputStream(raw).use { out ->
            codec.startStream(out, passphrase).use { writer ->
                writer.addSnapshot(snapshot.copy(documents = media))
                media.forEachIndexed { index, document ->
                    _backupProgress.value = ImportProgress(done = index, total = media.size)
                    var file = ByteArray(0)
                    try {
                        file = repository.readDocument(document)
                    } catch (exception: VaultLockedException) {
                        // Locked mid-backup: stop, so a backup full of empty files is never presented as complete.
                        throw exception
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        skipped++
                    } catch (_: OutOfMemoryError) {
                        skipped++
                    }
                    try {
                        writer.add(BackupChunkKind.FILE, file)
                    } finally {
                        file.wipe()
                    }
                    val thumbnail = repository.readThumbnail(document)
                    try {
                        writer.add(BackupChunkKind.THUMBNAIL, thumbnail ?: ByteArray(0))
                    } finally {
                        thumbnail?.wipe()
                    }
                }
                writer.finish()
            }
        }
        _backupProgress.value = null
        StreamResult(
            verified = skipped == 0 && verifyStream(uri, passphrase, snapshot.records.size, snapshot.categories.size, media.size),
            skipped = skipped,
        )
    }

    private fun verifyStream(uri: Uri, passphrase: CharArray, records: Int, categories: Int, files: Int): Boolean {
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return false
            BufferedInputStream(input).use { stream ->
                codec.openStream(stream, passphrase).use { reader ->
                    val first = reader.next() ?: return false
                    if (first.kind != BackupChunkKind.SNAPSHOT) return false
                    val opened = try {
                        VaultSnapshotCodec.decode(first.bytes)
                    } finally {
                        first.bytes.wipe()
                    }
                    var chunks = 0
                    while (true) {
                        val chunk = reader.next() ?: break
                        chunk.bytes.wipe()
                        chunks++
                    }
                    opened.records.size == records &&
                        opened.categories.size == categories &&
                        opened.documents.size == files &&
                        chunks == files * 2
                }
            }
        } catch (_: Exception) {
            false
        }
    }
    /** Writes an unencrypted file. The screen has already asked the user to confirm. */
    fun writeReadable(
        uri: Uri,
        format: ExportFormat,
        categoryIds: Set<String>,
        onResult: (success: Boolean, message: String) -> Unit,
    ) {
        _busy.value = true
        viewModelScope.launch {
            try {
                val snapshot = (repository.state.value as? VaultDataState.Ready)?.snapshot
                    ?: throw IllegalStateException("Vault is not open")
                val text = ReadableExport.build(snapshot, format, categoryIds, System.currentTimeMillis())
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
                        ?: throw IllegalStateException("Cannot write to that location")
                }
                onResult(true, "Saved a readable ${format.label} file. It is not encrypted.")
            } catch (_: Exception) {
                onResult(false, "The file could not be written.")
            } finally {
                _busy.value = false
            }
        }
    }

    private fun filtered(snapshot: VaultSnapshot, categoryIds: Set<String>?): VaultSnapshot {
        if (categoryIds == null) return snapshot
        return snapshot.copy(
            categories = snapshot.categories.filter { it.id in categoryIds },
            records = snapshot.records.filter { it.categoryId in categoryIds },
        )
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun sizeOf(uri: Uri): Long =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L
        } ?: 0L

    override fun onCleared() {
        cancelStaged()
    }
}
