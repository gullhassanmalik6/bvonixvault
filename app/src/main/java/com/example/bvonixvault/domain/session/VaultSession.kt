package com.example.bvonixvault.domain.session

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.wipe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory database key for the current process.
 *
 * The key is wiped on [lock]. Process death drops it as well, which means
 * the user must enter the master password again. The Android Keystore key
 * is not used as this session key. A portable backup must not read it.
 */
@Singleton
class VaultSession @Inject constructor() {
    private val databaseKey = AtomicReference<ByteArray?>(null)
    private val unlocked = MutableStateFlow(false)
    private val revision = MutableStateFlow(0)
    val isUnlocked: StateFlow<Boolean> = unlocked.asStateFlow()

    /**
     * Emits when the lock state changes and also when [notifyVaultChanged] is
     * called, for example after the vault key file is deleted while locked.
     */
    val gateSignal: Flow<Boolean> = combine(unlocked, revision) { isOpen, _ -> isOpen }

    fun unlock(databaseKey: ByteArray) {
        require(databaseKey.size == AesGcmCipher.KEY_SIZE_BYTES) { "Unexpected database key length" }
        val copy = databaseKey.copyOf()
        databaseKey.wipe()
        this.databaseKey.getAndSet(copy)?.wipe()
        unlocked.value = true
    }

    /**
     * Runs [block] with a private copy of the vault key and wipes the copy
     * afterwards. Returns null if the vault is locked. [block] must not keep
     * the array.
     */
    fun <T> withKey(block: (ByteArray) -> T): T? {
        val current = databaseKey.get() ?: return null
        val copy = current.copyOf()
        try {
            return block(copy)
        } finally {
            copy.wipe()
        }
    }

    fun lock() {
        databaseKey.getAndSet(null)?.wipe()
        unlocked.value = false
    }

    fun notifyVaultChanged() {
        revision.update { it + 1 }
    }
}
