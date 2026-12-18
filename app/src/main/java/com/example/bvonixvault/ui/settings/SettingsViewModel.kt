package com.example.bvonixvault.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.data.preferences.VaultPreferences
import com.example.bvonixvault.data.vault.StorageUsage
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.domain.model.ThemeMode
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.usecase.ClearVaultUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StorageUiState(
    val usage: StorageUsage = StorageUsage(0, 0),
    val records: Int = 0,
    val documents: Int = 0,
    val checking: Boolean = false,
    val integrityOk: Boolean? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: VaultPreferences,
    private val repository: VaultRepository,
    private val clearVault: ClearVaultUseCase,
    private val setAside: com.example.bvonixvault.data.local.SetAsideVaults,
    private val keys: com.example.bvonixvault.domain.repository.VaultKeyRepository,
    private val createRecoveryKey: com.example.bvonixvault.domain.usecase.CreateRecoveryKeyUseCase,
    private val biometricKey: com.example.bvonixvault.core.security.BiometricVaultKey,
    private val enableBiometric: com.example.bvonixvault.domain.usecase.EnableBiometricUseCase,
    private val changePassword: com.example.bvonixvault.domain.usecase.ChangeMasterPasswordUseCase,
    private val passwordPolicy: com.example.bvonixvault.domain.policy.MasterPasswordPolicy,
) : ViewModel() {
    private val _passwordChange = MutableStateFlow(ChangePasswordUiState())
    val passwordChange: StateFlow<ChangePasswordUiState> = _passwordChange.asStateFlow()

    fun askChangePassword(ask: Boolean) {
        _passwordChange.value = if (ask) ChangePasswordUiState(visible = true) else ChangePasswordUiState()
    }

    fun rejection(password: CharArray, confirmation: CharArray) = passwordPolicy.rejection(password, confirmation)

    fun strength(password: CharArray) = passwordPolicy.strength(password)

    fun changeMasterPassword(current: String, next: String, confirmation: String) {
        if (_passwordChange.value.busy) return
        _passwordChange.value = _passwordChange.value.copy(busy = true, error = null)
        viewModelScope.launch {
            val result = changePassword(current.toCharArray(), next.toCharArray(), confirmation.toCharArray())
            _passwordChange.value = when (result) {
                com.example.bvonixvault.domain.usecase.ChangePasswordResult.Done ->
                    ChangePasswordUiState(message = "Master password updated. Turn fingerprint unlock on again if you use it.")
                com.example.bvonixvault.domain.usecase.ChangePasswordResult.WrongCurrent ->
                    ChangePasswordUiState(visible = true, error = "That current password is incorrect.")
                is com.example.bvonixvault.domain.usecase.ChangePasswordResult.Rejected ->
                    ChangePasswordUiState(visible = true, error = when (result.reason) {
                        com.example.bvonixvault.domain.model.PasswordRejection.TooShort -> "Use at least 12 characters."
                        com.example.bvonixvault.domain.model.PasswordRejection.TooLong -> "Use 128 characters or fewer."
                        com.example.bvonixvault.domain.model.PasswordRejection.TooRepetitive -> "Do not use a single repeated character."
                        com.example.bvonixvault.domain.model.PasswordRejection.Blocklisted -> "That password is too common for a vault."
                        com.example.bvonixvault.domain.model.PasswordRejection.ConfirmationMismatch -> "The passwords do not match."
                    })
                com.example.bvonixvault.domain.usecase.ChangePasswordResult.Failed ->
                    ChangePasswordUiState(visible = true, error = "The password could not be changed. Nothing was changed.")
            }
            if (result is com.example.bvonixvault.domain.usecase.ChangePasswordResult.Done) {
                refreshFingerprint()
            }
        }
    }

    fun clearPasswordChangeMessage() {
        _passwordChange.value = _passwordChange.value.copy(message = null)
    }

    private val _fingerprint = MutableStateFlow(fingerprintNow())
    val fingerprint: StateFlow<FingerprintUiState> = _fingerprint.asStateFlow()

    private fun fingerprintNow() = FingerprintUiState(
        status = biometricKey.status(),
        enabled = biometricKey.isEnabled(),
    )

    fun refreshFingerprint() {
        _fingerprint.value = _fingerprint.value.copy(status = biometricKey.status(), enabled = biometricKey.isEnabled())
    }

    /** Checks the password and makes a cipher for the prompt. [onReady] is called with it, on the main thread. */
    fun beginFingerprint(password: String, onReady: (javax.crypto.Cipher) -> Unit) {
        if (_fingerprint.value.busy) return
        _fingerprint.value = _fingerprint.value.copy(busy = true, error = null, message = null)
        val chars = password.toCharArray()
        viewModelScope.launch {
            val cipher = enableBiometric.prepare(chars)
            if (cipher == null) {
                _fingerprint.value = _fingerprint.value.copy(
                    busy = false,
                    error = "That password is wrong, or fingerprint unlock could not be set up. Nothing was changed.",
                )
            } else {
                onReady(cipher)
            }
        }
    }

    fun finishFingerprint(cipher: javax.crypto.Cipher) {
        viewModelScope.launch {
            val saved = enableBiometric.finish(cipher)
            _fingerprint.value = fingerprintNow().copy(
                message = if (saved) "Fingerprint unlock is on." else "Fingerprint unlock could not be turned on.",
                askPassword = false,
            )
        }
    }

    fun abandonFingerprint(cancelled: Boolean) {
        enableBiometric.abandon()
        _fingerprint.value = fingerprintNow().copy(
            message = if (cancelled) null else "Fingerprint unlock could not be turned on.",
            askPassword = false,
        )
    }

    fun disableFingerprint() {
        biometricKey.disable()
        _fingerprint.value = fingerprintNow().copy(message = "Fingerprint unlock is off. Your password still works.")
    }

    fun askFingerprintPassword(ask: Boolean) {
        _fingerprint.value = _fingerprint.value.copy(askPassword = ask, error = null)
    }

    fun clearFingerprintMessage() {
        _fingerprint.value = _fingerprint.value.copy(message = null)
    }

    override fun onCleared() {
        enableBiometric.cancel()
        super.onCleared()
    }

    val lockedApps: StateFlow<Set<String>> = preferences.lockedApps.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptySet(),
    )

    private val _hasRecovery = MutableStateFlow(keys.hasRecovery())
    val hasRecoveryKey: StateFlow<Boolean> = _hasRecovery.asStateFlow()

    private val _recovery = MutableStateFlow(RecoveryUiState())
    val recovery: StateFlow<RecoveryUiState> = _recovery.asStateFlow()

    /** Checks the master password, then makes a recovery key. The code is held only until the user is done. */
    fun makeRecoveryKey(password: String) {
        if (_recovery.value.busy) return
        _recovery.value = RecoveryUiState(busy = true)
        val chars = password.toCharArray()
        viewModelScope.launch {
            val code = createRecoveryKey(chars)
            _hasRecovery.value = keys.hasRecovery()
            _recovery.value = if (code != null) {
                RecoveryUiState(code = code)
            } else {
                RecoveryUiState(error = "That password is wrong, or the key could not be made. Nothing was changed.")
            }
        }
    }

    fun finishRecovery() {
        _recovery.value = RecoveryUiState()
    }

    private val _earlier = MutableStateFlow(setAside.list())

    /** Vaults put aside by "Start over". They stay encrypted and are only deletable after a week. */
    val earlierVaults: StateFlow<List<com.example.bvonixvault.data.local.SetAsideVault>> = _earlier.asStateFlow()

    fun isDeletable(vault: com.example.bvonixvault.data.local.SetAsideVault) = setAside.isDeletable(vault)

    fun refreshEarlier() {
        _earlier.value = setAside.list()
    }

    fun deleteEarlier(slot: Int) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            setAside.delete(slot)
            _earlier.value = setAside.list()
        }
    }

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ThemeMode.System,
    )
    val allowScreenCapture: StateFlow<Boolean> = preferences.allowScreenCapture.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )
    val autoLockMinutes: StateFlow<Int> = preferences.autoLockMinutes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VaultPreferences.DEFAULT_AUTO_LOCK_MINUTES,
    )
    val clearClipboard: StateFlow<Boolean> = preferences.clearClipboard.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    private val _storage = MutableStateFlow(StorageUiState())
    val storage: StateFlow<StorageUiState> = _storage.asStateFlow()

    private val _clearing = MutableStateFlow(false)
    val clearing: StateFlow<Boolean> = _clearing.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setAllowScreenCapture(allowed: Boolean) {
        viewModelScope.launch { preferences.setAllowScreenCapture(allowed) }
    }

    fun setAutoLockMinutes(minutes: Int) {
        viewModelScope.launch { preferences.setAutoLockMinutes(minutes) }
    }

    fun setClearClipboard(enabled: Boolean) {
        viewModelScope.launch { preferences.setClearClipboard(enabled) }
    }

    /** Re-reads file sizes and counts. Called when the storage screen opens. */
    fun refreshStorage() {
        val snapshot = (repository.state.value as? VaultDataState.Ready)?.snapshot
        _storage.value = _storage.value.copy(
            usage = repository.storageBytes(),
            records = snapshot?.records?.size ?: 0,
            documents = snapshot?.documents?.size ?: 0,
        )
    }

    fun verifyIntegrity() {
        if (_storage.value.checking) return
        _storage.value = _storage.value.copy(checking = true, integrityOk = null)
        viewModelScope.launch {
            val ok = repository.verifyIntegrity()
            _storage.value = _storage.value.copy(checking = false, integrityOk = ok)
        }
    }

    fun dismissIntegrityResult() {
        _storage.value = _storage.value.copy(integrityOk = null)
    }

    /** Deletes the whole vault and returns the app to first-run setup. */
    fun clearAll() {
        if (_clearing.value) return
        _clearing.value = true
        viewModelScope.launch {
            try {
                clearVault()
            } finally {
                _clearing.value = false
            }
        }
    }
}

/** State of the recovery key flow. [code] is shown once and then dropped. */
data class RecoveryUiState(
    val busy: Boolean = false,
    val code: String? = null,
    val error: String? = null,
)

/** State of the fingerprint unlock setting. */
data class FingerprintUiState(
    val status: com.example.bvonixvault.core.security.BiometricStatus = com.example.bvonixvault.core.security.BiometricStatus.NoHardware,
    val enabled: Boolean = false,
    val busy: Boolean = false,
    val askPassword: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

/** UI state for changing the master password. */
data class ChangePasswordUiState(
    val visible: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)
