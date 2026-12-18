package com.example.bvonixvault.domain.usecase

import android.os.Build
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.domain.model.VaultSetupResult
import com.example.bvonixvault.domain.policy.MasterPasswordPolicy
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import com.example.bvonixvault.domain.repository.VaultAlreadyExistsException
import com.example.bvonixvault.domain.repository.VaultKeyDamagedException
import com.example.bvonixvault.domain.repository.VaultKeyRepository
import com.example.bvonixvault.domain.repository.VaultNotFoundException
import com.example.bvonixvault.domain.session.VaultSession
import com.example.bvonixvault.domain.model.UnlockResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class CreateVaultUseCase @Inject constructor(
    private val repository: VaultKeyRepository,
    private val session: VaultSession,
    private val policy: MasterPasswordPolicy,
) {
    suspend operator fun invoke(
        password: CharArray,
        confirmation: CharArray,
    ): VaultSetupResult = withContext(Dispatchers.Default) {
        try {
            val rejection = policy.rejection(password, confirmation)
            if (rejection != null) return@withContext VaultSetupResult.Rejected(rejection)
            if (repository.exists()) return@withContext VaultSetupResult.AlreadyExists
            val databaseKey = repository.create(password.copyOf())
            try {
                session.unlock(databaseKey)
            } finally {
                databaseKey.wipe()
            }
            VaultSetupResult.Created
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: VaultAlreadyExistsException) {
            VaultSetupResult.AlreadyExists
        } catch (_: Exception) {
            VaultSetupResult.Failed
        } finally {
            password.wipe()
            confirmation.wipe()
        }
    }
}

class UnlockVaultUseCase @Inject constructor(
    private val repository: VaultKeyRepository,
    private val session: VaultSession,
) {
    suspend operator fun invoke(password: CharArray): UnlockResult = withContext(Dispatchers.Default) {
        try {
            if (password.isEmpty()) return@withContext UnlockResult.Rejected
            val databaseKey = repository.unlock(password.copyOf())
            try {
                session.unlock(databaseKey)
            } finally {
                databaseKey.wipe()
            }
            UnlockResult.Unlocked
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: InvalidCredentialException) {
            UnlockResult.Rejected
        } catch (_: VaultNotFoundException) {
            UnlockResult.NotFound
        } catch (_: VaultKeyDamagedException) {
            UnlockResult.Damaged
        } catch (_: Exception) {
            UnlockResult.Failed
        } finally {
            password.wipe()
        }
    }
}

class LockVaultUseCase @Inject constructor(
    private val session: VaultSession,
) {
    operator fun invoke() {
        session.lock()
    }
}

/**
 * Deletes every vault file and the wrapped key, then locks. After this the
 * app is back at first-run setup. Encrypted backups made earlier are not
 * touched, and they still open with their own passphrase.
 */
class ClearVaultUseCase @Inject constructor(
    private val keys: VaultKeyRepository,
    private val session: VaultSession,
    private val data: com.example.bvonixvault.data.vault.VaultRepository,
    private val biometric: com.example.bvonixvault.core.security.BiometricVaultKey,
) {
    suspend operator fun invoke() {
        data.wipeAll()
        keys.destroy()
        biometric.disable()
        session.lock()
        session.notifyVaultChanged()
    }
}

enum class StartOverResult { Done, NoRoom, Failed }

/**
 * "Forgot password? Start over". Puts the current vault aside, still encrypted, and returns the
 * app to first-run setup. Nothing is deleted, so a vault that someone else started over on
 * purpose can still be opened by its real password, and a forgotten password that comes back
 * later still opens its data. Earlier encrypted backups are not touched either.
 */
class StartOverUseCase @Inject constructor(
    private val setAside: com.example.bvonixvault.data.local.SetAsideVaults,
    private val session: VaultSession,
) {
    suspend operator fun invoke(): StartOverResult = withContext(Dispatchers.IO) {
        session.lock()
        val result = when {
            setAside.count() >= com.example.bvonixvault.data.local.SetAsideVaults.MAX_SLOTS -> StartOverResult.NoRoom
            setAside.setAside() -> StartOverResult.Done
            else -> StartOverResult.Failed
        }
        session.notifyVaultChanged()
        result
    }
}

/** Opens a vault that was set aside, using its own password. */
class EarlierVaultUseCase @Inject constructor(
    private val setAside: com.example.bvonixvault.data.local.SetAsideVaults,
    private val session: VaultSession,
) {
    fun exists(): Boolean = setAside.count() > 0

    /** True when [password] opens one of the set-aside vaults. Nothing changes. */
    suspend fun matches(password: CharArray): Boolean = withContext(Dispatchers.Default) {
        try {
            val match = setAside.find(password.copyOf()) ?: return@withContext false
            match.key.wipe()
            true
        } finally {
            password.wipe()
        }
    }

    /** Switches to the set-aside vault [password] opens, and unlocks it. The vault it replaces is kept. */
    suspend fun open(password: CharArray): Boolean = withContext(Dispatchers.Default) {
        try {
            val match = setAside.find(password.copyOf()) ?: return@withContext false
            if (!setAside.makeLive(match.slot)) {
                match.key.wipe()
                return@withContext false
            }
            session.unlock(match.key)
            session.notifyVaultChanged()
            true
        } finally {
            password.wipe()
        }
    }
}

sealed interface RecoveryResetResult {
    data object Done : RecoveryResetResult
    data object BadCode : RecoveryResetResult
    data object NoRecoveryKey : RecoveryResetResult
    data class Rejected(val reason: com.example.bvonixvault.domain.model.PasswordRejection) : RecoveryResetResult
    data object Failed : RecoveryResetResult
}

/**
 * Makes a recovery key for the vault that is open. The master password is asked for again, so
 * someone who finds the app open can't quietly make a key. A new key replaces the old one.
 * Returns the code to show once, or null if the password was wrong or something failed.
 */
class CreateRecoveryKeyUseCase @Inject constructor(
    private val keys: VaultKeyRepository,
) {
    suspend operator fun invoke(password: CharArray): String? = withContext(Dispatchers.Default) {
        var databaseKey: ByteArray? = null
        var code: CharArray? = null
        try {
            databaseKey = keys.unlock(password.copyOf())
            code = com.example.bvonixvault.domain.policy.RecoveryCode.generate()
            val shown = com.example.bvonixvault.domain.policy.RecoveryCode.display(code)
            keys.setRecovery(databaseKey, code.copyOf())
            shown
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        } finally {
            password.wipe()
            databaseKey?.wipe()
            code?.wipe()
        }
    }
}

/**
 * Forgot the password but have the recovery key: opens the vault with the code, and sets the
 * new master password in the same step. Nothing is erased and the data stays as it was.
 */
class ResetWithRecoveryKeyUseCase @Inject constructor(
    private val keys: VaultKeyRepository,
    private val session: VaultSession,
    private val policy: MasterPasswordPolicy,
) {
    suspend operator fun invoke(
        code: String,
        newPassword: CharArray,
        confirmation: CharArray,
    ): RecoveryResetResult = withContext(Dispatchers.Default) {
        var databaseKey: ByteArray? = null
        try {
            val rejection = policy.rejection(newPassword, confirmation)
            if (rejection != null) return@withContext RecoveryResetResult.Rejected(rejection)
            val plain = com.example.bvonixvault.domain.policy.RecoveryCode.normalize(code)
                ?: return@withContext RecoveryResetResult.BadCode
            databaseKey = keys.unlockWithRecovery(plain)
            keys.replacePassword(databaseKey, newPassword.copyOf())
            session.unlock(databaseKey.copyOf())
            RecoveryResetResult.Done
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: InvalidCredentialException) {
            RecoveryResetResult.BadCode
        } catch (_: VaultNotFoundException) {
            RecoveryResetResult.NoRecoveryKey
        } catch (_: Exception) {
            RecoveryResetResult.Failed
        } finally {
            newPassword.wipe()
            confirmation.wipe()
            databaseKey?.wipe()
        }
    }
}

/** Opens the vault with the key a fingerprint check just unlocked. The password is not involved. */
class BiometricUnlockUseCase @Inject constructor(
    private val biometric: com.example.bvonixvault.core.security.BiometricVaultKey,
    private val session: VaultSession,
) {
    suspend operator fun invoke(cipher: javax.crypto.Cipher): Boolean = withContext(Dispatchers.Default) {
        val key = biometric.unwrap(cipher) ?: return@withContext false
        if (key.size != com.example.bvonixvault.core.security.AesGcmCipher.KEY_SIZE_BYTES) {
            key.wipe()
            return@withContext false
        }
        session.unlock(key)
        true
    }
}

/**
 * Turns fingerprint unlock on for the open vault. The master password is asked for again first.
 * [prepare] checks the password and returns a cipher for the biometric prompt; [finish] stores
 * the wrapped key once the prompt succeeds. The database key is held only in between.
 */
class EnableBiometricUseCase @Inject constructor(
    private val keys: VaultKeyRepository,
    private val biometric: com.example.bvonixvault.core.security.BiometricVaultKey,
) {
    private var pendingKey: ByteArray? = null

    suspend fun prepare(password: CharArray): javax.crypto.Cipher? = withContext(Dispatchers.Default) {
        // Fingerprint unlock needs Android 11+ (BiometricVaultKey.status() reports
        // NeedsNewerAndroid below that, so the UI never offers it). This guard is
        // the backstop that keeps the API-30 key spec off older devices.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext null
        cancel()
        try {
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return@withContext null
            val key = keys.unlock(password.copyOf())
            try {
                val cipher = biometric.newEncryptCipher()
                pendingKey = key
                cipher
            } catch (exception: Exception) {
                key.wipe()
                biometric.disable()
                null
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        } finally {
            password.wipe()
        }
    }

    suspend fun finish(cipher: javax.crypto.Cipher): Boolean = withContext(Dispatchers.Default) {
        val key = pendingKey ?: return@withContext false
        pendingKey = null
        try {
            biometric.store(cipher, key)
            true
        } catch (_: Exception) {
            biometric.disable()
            false
        } finally {
            key.wipe()
        }
    }

    /** Drops the held key and any half-made Keystore key. Called when the prompt is cancelled. */
    fun cancel() {
        pendingKey?.wipe()
        pendingKey = null
    }

    fun abandon() {
        cancel()
        biometric.disable()
    }
}
sealed interface ChangePasswordResult {
    data object Done : ChangePasswordResult
    data object WrongCurrent : ChangePasswordResult
    data class Rejected(val reason: com.example.bvonixvault.domain.model.PasswordRejection) : ChangePasswordResult
    data object Failed : ChangePasswordResult
}

/**
 * Changes the master password while the vault is open. The current password is checked first.
 * Fingerprint unlock is turned off afterwards (it was wrapped under the old password path for
 * enrollment), and must be turned on again. The recovery key still opens the same vault key.
 */
class ChangeMasterPasswordUseCase @Inject constructor(
    private val keys: VaultKeyRepository,
    private val biometric: com.example.bvonixvault.core.security.BiometricVaultKey,
    private val policy: MasterPasswordPolicy,
) {
    suspend operator fun invoke(
        currentPassword: CharArray,
        newPassword: CharArray,
        confirmation: CharArray,
    ): ChangePasswordResult = withContext(Dispatchers.Default) {
        var databaseKey: ByteArray? = null
        try {
            val rejection = policy.rejection(newPassword, confirmation)
            if (rejection != null) return@withContext ChangePasswordResult.Rejected(rejection)
            databaseKey = try {
                keys.unlock(currentPassword.copyOf())
            } catch (_: InvalidCredentialException) {
                return@withContext ChangePasswordResult.WrongCurrent
            }
            keys.replacePassword(databaseKey, newPassword.copyOf())
            biometric.disable()
            ChangePasswordResult.Done
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            ChangePasswordResult.Failed
        } finally {
            currentPassword.wipe()
            newPassword.wipe()
            confirmation.wipe()
            databaseKey?.wipe()
        }
    }
}
