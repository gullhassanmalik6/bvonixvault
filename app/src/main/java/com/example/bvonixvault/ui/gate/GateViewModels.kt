package com.example.bvonixvault.ui.gate

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.data.preferences.VaultPreferences
import com.example.bvonixvault.domain.model.PasswordRejection
import com.example.bvonixvault.domain.model.PasswordStrength
import com.example.bvonixvault.domain.model.ThemeMode
import com.example.bvonixvault.domain.model.UnlockResult
import com.example.bvonixvault.domain.model.VaultGate
import com.example.bvonixvault.domain.model.VaultSetupResult
import com.example.bvonixvault.domain.policy.MasterPasswordPolicy
import com.example.bvonixvault.domain.policy.PasswordChecks
import com.example.bvonixvault.domain.repository.VaultKeyRepository
import com.example.bvonixvault.domain.session.VaultSession
import com.example.bvonixvault.domain.usecase.BiometricUnlockUseCase
import com.example.bvonixvault.domain.usecase.EarlierVaultUseCase
import com.example.bvonixvault.domain.usecase.RecoveryResetResult
import com.example.bvonixvault.domain.usecase.ResetWithRecoveryKeyUseCase
import com.example.bvonixvault.domain.usecase.StartOverResult
import com.example.bvonixvault.domain.usecase.StartOverUseCase
import com.example.bvonixvault.domain.usecase.CreateVaultUseCase
import com.example.bvonixvault.domain.usecase.LockVaultUseCase
import com.example.bvonixvault.domain.usecase.UnlockVaultUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * System file pickers move this app to the background. Without this guard a
 * short auto-lock timeout would lock the vault in the middle of a backup or
 * an export. A screen calls [expectExternalScreen] right before it opens one.
 */
@Singleton
class AutoLockGuard @Inject constructor() {
    @Volatile
    private var skipNext = false

    fun expectExternalScreen() {
        skipNext = true
    }

    fun consume(): Boolean {
        val skip = skipNext
        skipNext = false
        return skip
    }
}

@HiltViewModel
class AppGateViewModel @Inject constructor(
    private val keys: VaultKeyRepository,
    private val session: VaultSession,
    private val lockVault: LockVaultUseCase,
    private val preferences: VaultPreferences,
    private val guard: AutoLockGuard,
) : ViewModel() {
    private val gateState = MutableStateFlow<VaultGate>(VaultGate.Loading)
    val gate: StateFlow<VaultGate> = gateState.asStateFlow()
    private var backgroundedAt: Long? = null

    private val restoreRequested = MutableStateFlow(false)

    /** True when the user chose "I have a backup" at setup. The app opens Restore once the vault exists. */
    val restoreAfterSetup: StateFlow<Boolean> = restoreRequested.asStateFlow()

    fun setRestoreAfterSetup(requested: Boolean) {
        restoreRequested.value = requested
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

    init {
        viewModelScope.launch {
            session.gateSignal.collect { unlocked ->
                gateState.value = when {
                    unlocked -> VaultGate.Unlocked
                    keys.exists() -> VaultGate.Locked
                    else -> VaultGate.NeedsSetup
                }
            }
        }
    }

    fun lock() {
        lockVault()
    }

    fun onBackgrounded() {
        backgroundedAt = SystemClock.elapsedRealtime()
    }

    fun onForegrounded() {
        val left = backgroundedAt ?: return
        backgroundedAt = null
        if (guard.consume() || !session.isUnlocked.value) return
        viewModelScope.launch {
            val minutes = preferences.autoLockMinutes.first()
            val away = SystemClock.elapsedRealtime() - left
            if (minutes >= 0 && away >= minutes * 60_000L) lockVault()
        }
    }
}

data class PasswordSetupUiState(
    val loading: Boolean = false,
    val revealed: Boolean = false,
    val strength: PasswordStrength = PasswordStrength.Weak,
    val checks: PasswordChecks = PasswordChecks(false, false, false),
    val errorMessage: String? = null,
    val completed: Boolean = false,
    /** A vault that was set aside on this phone can still be opened with its own password. */
    val hasEarlier: Boolean = false,
    val openingEarlier: Boolean = false,
    val earlierError: String? = null,
)

@HiltViewModel
class PasswordSetupViewModel @Inject constructor(
    private val createVault: CreateVaultUseCase,
    private val policy: MasterPasswordPolicy,
    private val earlier: EarlierVaultUseCase,
) : ViewModel() {
    private val state = MutableStateFlow(PasswordSetupUiState(hasEarlier = earlier.exists()))

    /** Opens a vault that was set aside, with its own password. The app then moves on by itself. */
    fun openEarlier(password: String) {
        if (state.value.openingEarlier) return
        state.value = state.value.copy(openingEarlier = true, earlierError = null)
        val chars = password.toCharArray()
        viewModelScope.launch {
            val opened = earlier.open(chars)
            state.value = state.value.copy(
                openingEarlier = false,
                earlierError = if (opened) null else "That password doesn't open an earlier vault on this phone.",
            )
        }
    }

    fun clearEarlierError() {
        state.value = state.value.copy(earlierError = null)
    }
    val uiState: StateFlow<PasswordSetupUiState> = state.asStateFlow()

    fun onPasswordChanged(password: String) {
        val characters = password.toCharArray()
        val strength = policy.strength(characters)
        val checks = policy.checks(characters)
        characters.wipe()
        state.value = state.value.copy(strength = strength, checks = checks, errorMessage = null)
    }

    fun toggleReveal() {
        state.value = state.value.copy(revealed = !state.value.revealed)
    }

    fun create(password: String, confirmation: String) {
        if (state.value.loading) return
        state.value = state.value.copy(loading = true, errorMessage = null)
        val passwordChars = password.toCharArray()
        val confirmationChars = confirmation.toCharArray()
        viewModelScope.launch {
            when (val result = createVault(passwordChars, confirmationChars)) {
                VaultSetupResult.Created -> state.value = state.value.copy(loading = false, completed = true)
                is VaultSetupResult.Rejected -> state.value = state.value.copy(
                    loading = false,
                    errorMessage = rejectionMessage(result.reason),
                )
                VaultSetupResult.AlreadyExists -> state.value = state.value.copy(
                    loading = false,
                    errorMessage = "A vault key already exists on this device.",
                )
                VaultSetupResult.Failed -> state.value = state.value.copy(
                    loading = false,
                    errorMessage = "The vault key could not be created. Nothing was saved.",
                )
            }
        }
    }

    private fun rejectionMessage(reason: PasswordRejection): String = when (reason) {
        PasswordRejection.TooShort -> "Use at least 12 characters."
        PasswordRejection.TooLong -> "Use 128 characters or fewer."
        PasswordRejection.TooRepetitive -> "Do not use a single repeated character."
        PasswordRejection.Blocklisted -> "That password is too common for a vault."
        PasswordRejection.ConfirmationMismatch -> "The passwords do not match."
    }
}

data class UnlockUiState(
    val loading: Boolean = false,
    val revealed: Boolean = false,
    val errorMessage: String? = null,
    val startingOver: Boolean = false,
    /** The password was wrong for the current vault but opens an earlier one that was set aside. */
    val earlierFound: Boolean = false,
    val hasRecovery: Boolean = false,
    val recoveryBusy: Boolean = false,
    val recoveryError: String? = null,
    val canUseFingerprint: Boolean = false,
)

@HiltViewModel
class UnlockViewModel @Inject constructor(
    private val unlockVault: UnlockVaultUseCase,
    private val startOverVault: StartOverUseCase,
    private val earlier: EarlierVaultUseCase,
    private val keys: VaultKeyRepository,
    private val resetWithRecovery: ResetWithRecoveryKeyUseCase,
    private val policy: MasterPasswordPolicy,
    private val biometricKey: com.example.bvonixvault.core.security.BiometricVaultKey,
    private val biometricUnlock: BiometricUnlockUseCase,
) : ViewModel() {
    private val state = MutableStateFlow(
        UnlockUiState(hasRecovery = keys.hasRecovery(), canUseFingerprint = biometricKey.canUnlock()),
    )

    /** A cipher for the system fingerprint prompt, or null if fingerprint unlock can't be used right now. */
    fun fingerprintCipher(): javax.crypto.Cipher? {
        val cipher = biometricKey.newDecryptCipher()
        if (cipher == null) {
            state.value = state.value.copy(
                canUseFingerprint = false,
                errorMessage = if (biometricKey.isEnabled()) null else "Fingerprint unlock was switched off, for example because a fingerprint was added to the phone. Use your password, then turn it on again in Settings.",
            )
        }
        return cipher
    }

    fun onFingerprintSuccess(cipher: javax.crypto.Cipher) {
        if (state.value.loading) return
        state.value = state.value.copy(loading = true, errorMessage = null)
        viewModelScope.launch {
            val opened = biometricUnlock(cipher)
            state.value = state.value.copy(
                loading = false,
                errorMessage = if (opened) null else "Fingerprint unlock didn't work. Use your password.",
            )
        }
    }

    fun onFingerprintFailure(failure: com.example.bvonixvault.ui.components.BiometricFailure) {
        if (failure == com.example.bvonixvault.ui.components.BiometricFailure.Lockout) {
            state.value = state.value.copy(errorMessage = "Too many fingerprint tries. Use your password.")
        }
    }
    val uiState: StateFlow<UnlockUiState> = state.asStateFlow()

    fun clearRecoveryError() {
        state.value = state.value.copy(recoveryError = null)
    }

    /** Opens the vault with the recovery key and sets a new master password. Nothing is erased. */
    fun resetWithRecoveryKey(code: String, newPassword: String, confirmation: String) {
        if (state.value.recoveryBusy) return
        state.value = state.value.copy(recoveryBusy = true, recoveryError = null)
        val password = newPassword.toCharArray()
        val confirm = confirmation.toCharArray()
        viewModelScope.launch {
            val message = when (val result = resetWithRecovery(code, password, confirm)) {
                RecoveryResetResult.Done -> null
                RecoveryResetResult.BadCode -> "That recovery key doesn't match. Check each character and try again."
                RecoveryResetResult.NoRecoveryKey -> "No recovery key was made for this vault."
                is RecoveryResetResult.Rejected -> when (result.reason) {
                    PasswordRejection.TooShort -> "Use at least 12 characters."
                    PasswordRejection.TooLong -> "Use 128 characters or fewer."
                    PasswordRejection.TooRepetitive -> "Do not use a single repeated character."
                    PasswordRejection.Blocklisted -> "That password is too common for a vault."
                    PasswordRejection.ConfirmationMismatch -> "The passwords do not match."
                }
                RecoveryResetResult.Failed -> "The password could not be changed. Nothing was changed."
            }
            state.value = state.value.copy(recoveryBusy = false, recoveryError = message)
        }
    }

    fun toggleReveal() {
        state.value = state.value.copy(revealed = !state.value.revealed)
    }

    fun clearError() {
        state.value = state.value.copy(errorMessage = null)
    }

    fun unlock(password: String) {
        if (state.value.loading) return
        state.value = state.value.copy(loading = true, errorMessage = null, earlierFound = false)
        val passwordChars = password.toCharArray()
        val spare = password.toCharArray()
        viewModelScope.launch {
            val result = unlockVault(passwordChars)
            var found = false
            if (result == UnlockResult.Rejected && earlier.exists()) {
                found = earlier.matches(spare)
            } else {
                spare.wipe()
            }
            val message = when {
                found -> null
                else -> when (result) {
                    UnlockResult.Unlocked -> null
                    UnlockResult.Rejected -> "Incorrect password. Check for typos and caps lock, then try again."
                    UnlockResult.NotFound -> "No vault key was found on this device."
                    UnlockResult.Damaged -> "The vault key file could not be read. Nothing was overwritten."
                    UnlockResult.Failed -> "The vault could not be unlocked."
                }
            }
            state.value = state.value.copy(loading = false, errorMessage = message, earlierFound = found)
        }
    }

    fun dismissEarlier() {
        state.value = state.value.copy(earlierFound = false)
    }

    /** Switches to the earlier vault this password opened. The current vault is kept, not deleted. */
    fun openEarlier(password: String) {
        if (state.value.loading) return
        state.value = state.value.copy(loading = true, earlierFound = false)
        val chars = password.toCharArray()
        viewModelScope.launch {
            val opened = earlier.open(chars)
            state.value = state.value.copy(
                loading = false,
                errorMessage = if (opened) null else "The earlier vault could not be opened. Nothing was changed.",
            )
        }
    }

    /**
     * Puts this vault aside, still encrypted, and goes to first-run setup. Used only after
     * a typed confirmation and the phone's own screen lock. Nothing is deleted.
     */
    fun startOver() {
        if (state.value.startingOver) return
        state.value = state.value.copy(startingOver = true)
        viewModelScope.launch {
            val message = try {
                when (startOverVault()) {
                    StartOverResult.Done -> null
                    StartOverResult.NoRoom ->
                        "Too many earlier vaults are already set aside on this phone. Open one with its password and delete it in Settings first."
                    StartOverResult.Failed -> "The vault could not be set aside. Nothing was changed."
                }
            } catch (_: Exception) {
                "The vault could not be set aside. Nothing was changed."
            }
            state.value = state.value.copy(startingOver = false, errorMessage = message)
        }
    }
}