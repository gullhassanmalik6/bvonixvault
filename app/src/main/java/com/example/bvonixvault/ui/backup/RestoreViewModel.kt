package com.example.bvonixvault.ui.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.data.vault.BackupChunkKind
import com.example.bvonixvault.data.vault.BackupCodec
import com.example.bvonixvault.data.vault.BackupDamagedException
import com.example.bvonixvault.data.vault.BackupUnsupportedVersionException
import com.example.bvonixvault.data.vault.VaultDataCorruptException
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.data.vault.VaultSnapshotCodec
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import com.example.bvonixvault.ui.gate.AutoLockGuard
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import javax.inject.Inject

enum class RestoreStage(val label: String) {
    Choose("Choose file"),
    Passphrase("Passphrase"),
    Checking("Check"),
    Review("Review"),
    Restoring("Restore"),
    Done("Done"),
}

enum class RestoreMode { Merge, Replace }

data class RestoreState(
    val stage: RestoreStage = RestoreStage.Choose,
    val fileName: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    /** Set when the process cannot continue; the stepper marks this step as failed. */
    val failedAt: RestoreStage? = null,
    val backupCategories: Int = 0,
    val backupRecords: Int = 0,
    val newCategories: Int = 0,
    val newRecords: Int = 0,
    val mode: RestoreMode = RestoreMode.Merge,
    val resultRecords: Int = 0,
    /** Photos and videos inside the backup (version 2 backups only). */
    val backupFiles: Int = 0,
    val restoreFiles: Boolean = true,
    val filesDone: Int = 0,
    val filesTotal: Int = 0,
    val resultFiles: Int = 0,
    val skippedFiles: Int = 0,
)

@HiltViewModel
class RestoreViewModel @Inject constructor(
    private val pendingRestore: com.example.bvonixvault.data.drive.PendingRestoreUri,
    @param:ApplicationContext private val context: Context,
    private val repository: VaultRepository,
    private val codec: BackupCodec,
    private val guard: AutoLockGuard,
) : ViewModel() {
    private val _state = MutableStateFlow(RestoreState())
    val state: StateFlow<RestoreState> = _state.asStateFlow()



    private var fileBytes: ByteArray? = null
    private var restored: VaultSnapshot? = null

    /** Set for version 2 backups, which are read from the file as needed instead of held in memory. */
    private var streamUri: Uri? = null
    private var streamKey: ByteArray? = null

    private var downloaded: java.io.File? = null

    init {
        pendingRestore.take()?.let { uri ->
            downloaded = uri.path?.let { java.io.File(it) }?.takeIf {
                it.parentFile == context.cacheDir && it.name.startsWith("drive-")
            }
            onFileChosen(uri)
        }
    }

    private fun releaseDownload() {
        downloaded?.delete()
        downloaded = null
    }

    fun expectExternalScreen() = guard.expectExternalScreen()

    fun restart() {
        releaseDownload()
        wipeMemory()
        _state.value = RestoreState()
    }

    fun onFileChosen(uri: Uri) {
        _state.update { it.copy(busy = true, error = null, failedAt = null) }
        viewModelScope.launch {
            try {
                val name = if (uri.scheme == "file") "Drive backup" else withContext(Dispatchers.IO) {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    }
                } ?: "backup file"
                val version = withContext(Dispatchers.IO) { peekVersion(uri) }
                if (version == BackupCodec.STREAM_VERSION) {
                    wipeMemory()
                    streamUri = uri
                    _state.update {
                        it.copy(stage = RestoreStage.Passphrase, fileName = name, busy = false, error = null)
                    }
                    return@launch
                }
                val bytes = withContext(Dispatchers.IO) { readLimited(uri) }
                if (bytes == null) {
                    fail(RestoreStage.Choose, "That file is too large to be a Secure Vault backup.", name)
                    return@launch
                }
                if (!looksLikeBackup(bytes)) {
                    bytes.wipe()
                    fail(RestoreStage.Choose, "This isn't a Secure Vault backup file. Pick a .svbackup file.", name)
                    return@launch
                }
                fileBytes?.wipe()
                fileBytes = bytes
                _state.update {
                    it.copy(stage = RestoreStage.Passphrase, fileName = name, busy = false, error = null)
                }
            } catch (_: Exception) {
                fail(RestoreStage.Choose, "That file couldn't be read.", "")
            }
        }
    }

    /** The format version of a Secure Vault backup, or null if the file is not one. */
    private fun peekVersion(uri: Uri): Int? {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { stream ->
            val head = ByteArray(BackupCodec.MAGIC.size + 1)
            var read = 0
            while (read < head.size) {
                val n = stream.read(head, read, head.size - read)
                if (n < 0) return null
                read += n
            }
            if (!head.copyOfRange(0, BackupCodec.MAGIC.size).contentEquals(BackupCodec.MAGIC)) return null
            return head[BackupCodec.MAGIC.size].toInt() and 0xFF
        }
    }

    private fun readLimited(uri: Uri): ByteArray? {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (out.size() + read > BackupCodec.MAX_BYTES) return null
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    private fun looksLikeBackup(bytes: ByteArray) =
        bytes.size >= BackupCodec.MAGIC.size &&
            bytes.copyOfRange(0, BackupCodec.MAGIC.size).contentEquals(BackupCodec.MAGIC)

    /** Decrypts the chosen file with [passphrase], which is wiped when this returns. */
    fun check(passphrase: CharArray) {
        val chosen = streamUri
        if (chosen != null) {
            checkStream(chosen, passphrase)
            return
        }
        val bytes = fileBytes
        if (bytes == null) {
            passphrase.wipe()
            restart()
            return
        }
        _state.update { it.copy(stage = RestoreStage.Checking, busy = true, error = null) }
        viewModelScope.launch {
            try {
                val snapshot = withContext(Dispatchers.Default) { codec.open(bytes, passphrase) }
                val current = (repository.state.value as? VaultDataState.Ready)?.snapshot ?: VaultSnapshot.Empty
                val knownRecords = current.records.map { it.id }.toSet()
                val knownCategories = current.categories.map { it.id }.toSet()
                restored = snapshot
                _state.update {
                    it.copy(
                        stage = RestoreStage.Review,
                        busy = false,
                        backupCategories = snapshot.categories.size,
                        backupRecords = snapshot.records.size,
                        newCategories = snapshot.categories.count { c -> c.id !in knownCategories },
                        newRecords = snapshot.records.count { r -> r.id !in knownRecords },
                    )
                }
            } catch (_: InvalidCredentialException) {
                _state.update {
                    it.copy(
                        stage = RestoreStage.Passphrase,
                        busy = false,
                        error = "That passphrase doesn't open this backup, or the file was changed after it was made.",
                    )
                }
            } catch (_: BackupUnsupportedVersionException) {
                fail(RestoreStage.Checking, "This backup was made by a newer version of Secure Vault. Update the app and try again.")
            } catch (_: BackupDamagedException) {
                fail(RestoreStage.Checking, "This backup file is damaged and can't be read.")
            } catch (_: Exception) {
                fail(RestoreStage.Checking, "The backup couldn't be checked.")
            } finally {
                passphrase.wipe()
            }
        }
    }

    private class Verified(val snapshot: VaultSnapshot, val key: ByteArray)

    /** Reads the whole backup once, so a damaged or cut-short file is found before anything is changed. */
    private fun openAndVerify(uri: Uri, passphrase: CharArray): Verified {
        val input = context.contentResolver.openInputStream(uri) ?: throw BackupDamagedException()
        BufferedInputStream(input).use { stream ->
            codec.openStream(stream, passphrase).use { reader ->
                val first = reader.next() ?: throw BackupDamagedException()
                if (first.kind != BackupChunkKind.SNAPSHOT) throw BackupDamagedException()
                val snapshot = try {
                    VaultSnapshotCodec.decode(first.bytes)
                } catch (_: VaultDataCorruptException) {
                    throw BackupDamagedException()
                } finally {
                    first.bytes.wipe()
                }
                var chunks = 0
                while (true) {
                    val chunk = reader.next() ?: break
                    try {
                        val document = snapshot.documents.getOrNull(chunks / 2) ?: throw BackupDamagedException()
                        if (chunks % 2 == 0) {
                            if (chunk.kind != BackupChunkKind.FILE ||
                                (chunk.bytes.isNotEmpty() && chunk.bytes.size.toLong() != document.sizeBytes)
                            ) throw BackupDamagedException()
                        } else if (chunk.kind != BackupChunkKind.THUMBNAIL) throw BackupDamagedException()
                    } finally { chunk.bytes.wipe() }
                    chunks++
                }
                if (chunks != snapshot.documents.size * 2) throw BackupDamagedException()
                return Verified(snapshot, reader.keyCopy())
            }
        }
    }

    private fun checkStream(uri: Uri, passphrase: CharArray) {
        _state.update { it.copy(stage = RestoreStage.Checking, busy = true, error = null) }
        viewModelScope.launch {
            try {
                val verified = withContext(Dispatchers.IO) { openAndVerify(uri, passphrase) }
                val snapshot = verified.snapshot
                streamKey?.wipe()
                streamKey = verified.key
                val current = (repository.state.value as? VaultDataState.Ready)?.snapshot ?: VaultSnapshot.Empty
                val knownRecords = current.records.map { it.id }.toSet()
                val knownCategories = current.categories.map { it.id }.toSet()
                restored = snapshot
                _state.update {
                    it.copy(
                        stage = RestoreStage.Review,
                        busy = false,
                        backupCategories = snapshot.categories.size,
                        backupRecords = snapshot.records.size,
                        newCategories = snapshot.categories.count { c -> c.id !in knownCategories },
                        newRecords = snapshot.records.count { r -> r.id !in knownRecords },
                        backupFiles = snapshot.documents.size,
                    )
                }
            } catch (_: InvalidCredentialException) {
                _state.update {
                    it.copy(
                        stage = RestoreStage.Passphrase,
                        busy = false,
                        error = "That passphrase doesn't open this backup, or the file was changed after it was made.",
                    )
                }
            } catch (_: BackupUnsupportedVersionException) {
                fail(RestoreStage.Checking, "This backup was made by a newer version of Secure Vault. Update the app and try again.")
            } catch (_: BackupDamagedException) {
                fail(RestoreStage.Checking, "This backup file is damaged or was cut short, so it can't be read.")
            } catch (_: Exception) {
                fail(RestoreStage.Checking, "The backup couldn't be checked.")
            } finally {
                passphrase.wipe()
            }
        }
    }

    fun setRestoreFiles(restoreFiles: Boolean) = _state.update { it.copy(restoreFiles = restoreFiles) }

    /** Adds the backup's photos and videos that this vault doesn't already have. Returns (added, skipped). */
    private suspend fun restoreFiles(uri: Uri, key: ByteArray, snapshot: VaultSnapshot): Pair<Int, Int> =
        withContext(Dispatchers.IO) {
            val have = (repository.state.value as? VaultDataState.Ready)?.snapshot?.documents.orEmpty()
                .map { it.id }.toSet()
            var added = 0
            var skipped = 0
            val input = context.contentResolver.openInputStream(uri) ?: throw BackupDamagedException()
            BufferedInputStream(input).use { stream ->
                codec.openStreamWithKey(stream, key).use { reader ->
                    reader.next()?.bytes?.wipe()
                    snapshot.documents.forEachIndexed { index, document ->
                        _state.update { it.copy(filesDone = index, filesTotal = snapshot.documents.size) }
                        val file = reader.next() ?: throw BackupDamagedException()
                        val thumbnail = reader.next() ?: throw BackupDamagedException()
                        try {
                            when {
                                document.id in have -> Unit
                                file.bytes.isEmpty() && document.sizeBytes > 0 -> skipped++
                                else -> try {
                                    repository.addDocument(
                                        name = document.name,
                                        mimeType = document.mimeType,
                                        bytes = file.bytes,
                                        recordId = document.recordId,
                                        thumbnail = thumbnail.bytes.takeIf { it.isNotEmpty() },
                                        durationMs = document.durationMs,
                                        id = document.id,
                                        addedAt = document.addedAt,
                                    )
                                    added++
                                } catch (exception: CancellationException) {
                                    throw exception
                                } catch (_: Exception) {
                                    skipped++
                                } catch (_: OutOfMemoryError) {
                                    skipped++
                                }
                            }
                        } finally {
                            file.bytes.wipe()
                            thumbnail.bytes.wipe()
                        }
                    }
                    if (reader.next() != null) throw BackupDamagedException()
                }
            }
            added to skipped
        }

    fun setMode(mode: RestoreMode) = _state.update { it.copy(mode = mode) }

    fun restore() {
        val snapshot = restored ?: return
        val mode = _state.value.mode
        _state.update { it.copy(stage = RestoreStage.Restoring, busy = true, error = null) }
        viewModelScope.launch {
            try {
                // Files first, records last: records change in one step, so a failure along the way
                // leaves the existing records exactly as they were.
                val uri = streamUri
                val key = streamKey
                var result = 0 to 0
                if (uri != null && key != null && _state.value.restoreFiles && snapshot.documents.isNotEmpty()) {
                    result = restoreFiles(uri, key, snapshot)
                }
                if (mode == RestoreMode.Merge) repository.mergeFrom(snapshot) else repository.replaceFrom(snapshot)
                val total = (repository.state.value as? VaultDataState.Ready)?.snapshot?.records?.size ?: 0
                wipeMemory()
                releaseDownload()
                _state.update {
                    it.copy(
                        stage = RestoreStage.Done,
                        busy = false,
                        resultRecords = total,
                        resultFiles = result.first,
                        skippedFiles = result.second,
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: BackupDamagedException) {
                fail(RestoreStage.Restoring, "The backup file was damaged part-way through. Your existing records were not changed.")
            } catch (_: Exception) {
                fail(RestoreStage.Restoring, "Restoring failed. Your existing records were not changed.")
            }
        }
    }

    private fun fail(stage: RestoreStage, message: String, fileName: String? = null) {
        _state.update {
            it.copy(
                stage = stage,
                busy = false,
                error = message,
                failedAt = stage,
                fileName = fileName ?: it.fileName,
            )
        }
    }

    private fun wipeMemory() {
        fileBytes?.wipe()
        fileBytes = null
        restored = null
        streamKey?.wipe()
        streamKey = null
        streamUri = null
    }

    override fun onCleared() {
        releaseDownload()
        wipeMemory()
    }
}
