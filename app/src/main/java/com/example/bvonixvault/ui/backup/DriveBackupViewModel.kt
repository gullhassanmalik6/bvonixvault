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
import com.example.bvonixvault.data.vault.BackupCodec
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.domain.model.BackupEntry
import com.example.bvonixvault.domain.model.VaultDataState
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
import com.example.bvonixvault.data.drive.AutoBackup
import com.example.bvonixvault.data.drive.DriveArchive
import com.example.bvonixvault.data.drive.forDrive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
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
    private val automatic: AutoBackup,
    private val archive: DriveArchive,
    private val repository: VaultRepository,
    private val codec: BackupCodec,
    private val policy: MasterPasswordPolicy,
    private val guard: AutoLockGuard,
    private val pendingRestore: PendingRestoreUri,
) : ViewModel() {
    private val _state = MutableStateFlow(DriveUiState())
    val state: StateFlow<DriveUiState> = _state.asStateFlow()

    private var accessToken: String? = null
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
        connect(activity)
    }

    val options = automatic.options

    private fun change(action: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = _state.value.copy(message = "Backup settings could not be changed. Check your connection and unlock the vault.")
            } finally { _state.value = _state.value.copy(busy = false) }
        }
    }

    fun toggle(key: String) = change { automatic.toggle(key) }
    fun retryAuto() = change { automatic.retry() }
    fun stopAuto() = change { automatic.disable() }

    fun disconnect() = change {
        automatic.disable()
        accessToken = null
        _state.value = DriveUiState(message = "Disconnected. Existing Drive backups are unchanged.")
    }

    fun submit(passphrase: CharArray, enableAuto: Boolean) {
        val token = accessToken
        if (token == null || _state.value.busy || !options.value.ready) {
            passphrase.wipe()
            return
        }
        _state.value = _state.value.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                val snapshot = (repository.state.value as VaultDataState.Ready).snapshot.forDrive(options.value.excluded)
                val uploaded = withContext(Dispatchers.IO) {
                    val credential = codec.scheduleCredential(passphrase)
                    try {
                        if (enableAuto) {
                            automatic.enable(token, credential)
                            return@withContext null
                        }
                        val temp = java.io.File.createTempFile("upload-", ".svbackup", context.cacheDir)
                        try {
                            archive.prepare(temp, snapshot, credential) { index, count ->
                                _state.value = _state.value.copy(progress = ImportProgress(index, count))
                            }
                            _state.value = _state.value.copy(progress = null)
                            val job = currentCoroutineContext()
                            drive.upload(token, backupFileName(System.currentTimeMillis()), temp) { job.isActive }
                        } finally { temp.delete() }
                    } finally { credential.wipe() }
                }
                if (uploaded != null) {
                    repository.recordBackup(BackupEntry(uploaded.id, System.currentTimeMillis(), "Google Drive",
                        uploaded.name, uploaded.sizeBytes, true))
                    onToken(token, refresh = true)
                    _state.value = _state.value.copy(message = "Verified on Drive · ${snapshot.records.size} records and ${snapshot.documents.size} files")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: OutOfMemoryError) {
                _state.value = _state.value.copy(message = "Insufficient memory. Exclude large files and retry.")
            } catch (_: Exception) {
                _state.value = _state.value.copy(message = "Could not confirm backup. Keep your originals, check storage and reconnect Drive.")
            } finally {
                passphrase.wipe()
                _state.value = _state.value.copy(busy = false, progress = null)
            }
        }
    }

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
                val cache = withContext(Dispatchers.IO) {
                    val out = java.io.File.createTempFile("drive-", ".svbackup", context.cacheDir)
                    try {
                        drive.download(token, file, out)
                        Uri.fromFile(out)
                    } catch (e: Exception) {
                        out.delete()
                        throw e
                    }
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
                automatic.forget(file.id)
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
}
