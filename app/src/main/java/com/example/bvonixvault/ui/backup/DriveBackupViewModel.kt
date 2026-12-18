package com.example.bvonixvault.ui.backup

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.data.drive.DriveAuthResult
import com.example.bvonixvault.data.drive.DriveBackupClient
import com.example.bvonixvault.data.drive.DriveBackupFile
import com.example.bvonixvault.data.drive.PendingRestoreUri
import com.example.bvonixvault.data.vault.BackupChunkKind
import com.example.bvonixvault.data.vault.BackupCodec
import com.example.bvonixvault.data.vault.VaultLockedException
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.domain.model.BackupEntry
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.domain.policy.MasterPasswordPolicy
import com.example.bvonixvault.ui.components.backupFileName
import com.example.bvonixvault.ui.gate.AutoLockGuard
import com.example.bvonixvault.ui.vault.ImportProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.inject.Inject

data class DriveUiState(
    val busy: Boolean = false,
    val connected: Boolean = false,
    val files: List<DriveBackupFile> = emptyList(),
    val progress: ImportProgress? = null,
    val message: String? = null,
    val pendingConsent: PendingIntent? = null,
)

/**
 * Optional Google Drive backups. Encrypts on the phone first, then uploads only ciphertext into
 * the app's private Drive folder. Listing and download are for restore.
 */
@HiltViewModel
class DriveBackupViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val drive: DriveBackupClient,
    private val repository: VaultRepository,
    private val codec: BackupCodec,
    private val policy: MasterPasswordPolicy,
    private val guard: AutoLockGuard,
    private val pendingRestore: PendingRestoreUri,
) : ViewModel() {
    private val _state = MutableStateFlow(DriveUiState())
    val state: StateFlow<DriveUiState> = _state.asStateFlow()

    private var accessToken: String? = null
    private var stagedPassphrase: CharArray? = null
    private var stagedIncludeMedia: Boolean = false

    fun expectExternalScreen() = guard.expectExternalScreen()

    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }

    fun rejection(passphrase: CharArray, confirmation: CharArray) = policy.rejection(passphrase, confirmation)

    fun strength(passphrase: CharArray) = policy.strength(passphrase)

    /** Starts Google authorization. Must use the visible [activity] so the permission UI can open. */
    fun connect(activity: Activity) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, message = null, pendingConsent = null)
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { drive.authorize(activity) }) {
                is DriveAuthResult.Ready -> onToken(result.accessToken, refresh = true)
                is DriveAuthResult.NeedsConsent -> {
                    _state.value = _state.value.copy(busy = false, pendingConsent = result.pendingIntent)
                }
                is DriveAuthResult.Failed -> {
                    _state.value = _state.value.copy(busy = false, message = result.message)
                }
            }
        }
    }

    fun onConsentResult(activity: Activity, data: Intent?) {
        _state.value = _state.value.copy(busy = true, pendingConsent = null)
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { drive.tokenFromConsent(activity, data) }) {
                is DriveAuthResult.Ready -> onToken(result.accessToken, refresh = true)
                is DriveAuthResult.Failed ->
                    _state.value = _state.value.copy(busy = false, message = result.message)
                is DriveAuthResult.NeedsConsent ->
                    _state.value = _state.value.copy(
                        busy = false,
                        message = "Google Drive access was not granted. Tap Connect and allow access when asked.",
                    )
            }
        }
    }

    fun dismissConsent(cancelledByUser: Boolean = true) {
        _state.value = _state.value.copy(
            pendingConsent = null,
            busy = false,
            message = if (cancelledByUser) {
                "Google Drive permission was not granted. You can try again anytime."
            } else {
                null
            },
        )
    }

    fun refresh(activity: Activity) {
        val token = accessToken ?: return connect(activity)
        _state.value = _state.value.copy(busy = true, message = null)
        viewModelScope.launch { onToken(token, refresh = true) }
    }

    fun disconnect() {
        accessToken = null
        _state.value = DriveUiState(message = "Disconnected from Google Drive. Local backups are unchanged.")
    }

    fun stageUpload(passphrase: CharArray, includeMedia: Boolean) {
        stagedPassphrase?.wipe()
        stagedPassphrase = passphrase
        stagedIncludeMedia = includeMedia
    }

    fun cancelStaged() {
        stagedPassphrase?.wipe()
        stagedPassphrase = null
    }

    fun uploadStaged() {
        val passphrase = stagedPassphrase
        stagedPassphrase = null
        val includeMedia = stagedIncludeMedia
        if (passphrase == null) {
            _state.value = _state.value.copy(message = "That Drive backup was not started. Please try again.")
            return
        }
        val token = accessToken
        if (token == null) {
            passphrase.wipe()
            _state.value = _state.value.copy(
                message = "Connect Google Drive first, then upload the backup.",
            )
            return
        }
        _state.value = _state.value.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                val full = (repository.state.value as? VaultDataState.Ready)?.snapshot
                    ?: throw IllegalStateException("Vault is not open")
                val media = if (includeMedia) {
                    full.documents.filter { it.isMedia }.sortedBy { it.addedAt }
                } else {
                    emptyList()
                }
                val fileName = backupFileName(System.currentTimeMillis())
                val bytes = buildBackupBytes(full, media, passphrase)
                val uploaded = try {
                    withContext(Dispatchers.IO) { drive.upload(token, fileName, bytes) }
                } finally {
                    bytes.wipe()
                }
                repository.recordBackup(
                    BackupEntry(
                        id = UUID.randomUUID().toString(),
                        createdAt = System.currentTimeMillis(),
                        destination = "Google Drive",
                        fileName = uploaded.name,
                        sizeBytes = uploaded.sizeBytes,
                        verified = true,
                    ),
                )
                onToken(token, refresh = true)
                _state.value = _state.value.copy(
                    message = "Uploaded to Google Drive: ${uploaded.name}. " +
                        "It opens only with the passphrase you set.",
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _state.value = _state.value.copy(
                    busy = false,
                    progress = null,
                    message = exception.message ?: "The Drive upload failed. Nothing was sent.",
                )
            } finally {
                passphrase.wipe()
                _state.value = _state.value.copy(busy = false, progress = null)
            }
        }
    }

    /** Surfaces a connection error when the Activity is missing or Google's UI cannot open. */
    fun connectFailedFallback(message: String) {
        _state.value = _state.value.copy(busy = false, pendingConsent = null, message = message)
    }

    fun downloadForRestore(file: DriveBackupFile, onReady: (Uri) -> Unit) {
        val token = accessToken ?: run {
            _state.value = _state.value.copy(
                message = "Connect Google Drive first, then restore from the list.",
            )
            return
        }
        _state.value = _state.value.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { drive.download(token, file.id) }
                val cache = withContext(Dispatchers.IO) {
                    val out = java.io.File(context.cacheDir, "drive-${file.id}.svbackup")
                    out.writeBytes(bytes)
                    bytes.wipe()
                    Uri.fromFile(out)
                }
                pendingRestore.set(cache)
                _state.value = _state.value.copy(busy = false)
                onReady(cache)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _state.value = _state.value.copy(
                    busy = false,
                    message = exception.message ?: "The Drive file could not be downloaded.",
                )
            }
        }
    }

    fun deleteRemote(file: DriveBackupFile) {
        val token = accessToken ?: return
        _state.value = _state.value.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { drive.delete(token, file.id) }
                onToken(token, refresh = true)
                _state.value = _state.value.copy(message = "Removed ${file.name} from Google Drive.")
            } catch (exception: Exception) {
                _state.value = _state.value.copy(
                    busy = false,
                    message = exception.message ?: "The Drive file could not be deleted.",
                )
            }
        }
    }

    private suspend fun onToken(token: String, refresh: Boolean) {
        accessToken = token
        if (!refresh) {
            _state.value = _state.value.copy(busy = false, connected = true, pendingConsent = null)
            return
        }
        try {
            val files = withContext(Dispatchers.IO) { drive.list(token) }
            _state.value = _state.value.copy(
                busy = false,
                connected = true,
                files = files,
                pendingConsent = null,
            )
        } catch (exception: Exception) {
            _state.value = _state.value.copy(
                busy = false,
                connected = true,
                message = exception.message ?: "Connected, but the Drive list could not be loaded.",
            )
        }
    }

    private suspend fun buildBackupBytes(
        full: VaultSnapshot,
        media: List<VaultDocument>,
        passphrase: CharArray,
    ): ByteArray = withContext(Dispatchers.IO) {
        if (media.isEmpty()) {
            return@withContext codec.create(
                full.copy(documents = emptyList(), backups = emptyList()),
                passphrase.copyOf(),
            )
        }
        val buffer = ByteArrayOutputStream()
        codec.startStream(buffer, passphrase.copyOf()).use { writer ->
            writer.addSnapshot(full.copy(documents = media, backups = emptyList()))
            media.forEachIndexed { index, document ->
                _state.value = _state.value.copy(progress = ImportProgress(index, media.size))
                var file = ByteArray(0)
                try {
                    file = repository.readDocument(document)
                } catch (exception: VaultLockedException) {
                    throw exception
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // Empty chunk marks a skipped file; restore already handles that.
                } catch (_: OutOfMemoryError) {
                    // Same as local backup path.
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
        buffer.toByteArray()
    }

    override fun onCleared() {
        cancelStaged()
        super.onCleared()
    }
}
