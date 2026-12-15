package com.example.bvonixvault.data.local

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.KdfParameters
import java.io.File

/** A whole vault that was put aside, still encrypted, when its owner chose to start over. */
data class SetAsideVault(val slot: Int, val atMillis: Long, val bytes: Long)

/** A set-aside vault that a password opened. [key] is the database key; the caller wipes it. */
class EarlierVaultMatch(val slot: Int, val key: ByteArray)

/**
 * Holds vaults that were put aside by "Forgot password? Start over", instead of deleting them.
 *
 * Starting over only moves the old key file and data into a slot here. Nothing is decrypted
 * or deleted. If someone else starts over on a phone on purpose, the owner can still open the
 * earlier vault by typing its real password, and a user who later remembers a forgotten
 * password gets their data back. A set-aside vault can be deleted only after [DELETE_AFTER_MILLIS]
 * and only from inside an unlocked vault.
 */
class SetAsideVaults(
    private val liveKeyDir: File,
    private val liveDataDir: File,
    private val base: File,
    private val cipher: AesGcmCipher,
    private val deriver: Argon2idDeriver,
    private val parameters: KdfParameters,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun list(): List<SetAsideVault> = (1..MAX_SLOTS).mapNotNull { slot ->
        val dir = slotDir(slot)
        if (!keyFile(dir).isFile) {
            null
        } else {
            SetAsideVault(slot, readTime(dir), dir.walkTopDown().filter { it.isFile }.sumOf { it.length() })
        }
    }.sortedByDescending { it.atMillis }

    fun count(): Int = list().size

    fun isDeletable(vault: SetAsideVault): Boolean = clock() - vault.atMillis >= DELETE_AFTER_MILLIS

    /** Moves the current vault into a free slot. False when there is no room or the move failed. */
    fun setAside(): Boolean {
        if (!File(liveKeyDir, KEY_NAME).isFile) return false
        val slot = (1..MAX_SLOTS).firstOrNull { !slotDir(it).exists() } ?: return false
        val dir = slotDir(slot)
        if (!dir.mkdirs()) return false
        dropFingerprintCopy(liveKeyDir)
        val done = moveVault(liveKeyDir, liveDataDir, dir)
        if (!done) {
            dir.deleteRecursively()
            return false
        }
        writeTime(dir)
        return true
    }

    /**
     * Tries [password] against every set-aside vault, newest first. Returns the one it opens,
     * or null. Each attempt costs one key derivation, so this is only called after the
     * current vault has already rejected the password.
     */
    fun find(password: CharArray): EarlierVaultMatch? {
        for (vault in list()) {
            val repository = FileVaultKeyRepository(keyFile(slotDir(vault.slot)), cipher, deriver, parameters)
            try {
                val key = repository.unlock(password.copyOf())
                return EarlierVaultMatch(vault.slot, key)
            } catch (_: Exception) {
                // Wrong password for this one, or an unreadable key file. Try the next.
            }
        }
        return null
    }

    /**
     * Makes the vault in [slot] the live vault. The vault that was live, if any, takes its place
     * in the slot, so nothing is lost either way. False if the files could not be moved,
     * in which case everything is put back.
     */
    fun makeLive(slot: Int): Boolean {
        val dir = slotDir(slot)
        if (!keyFile(dir).isFile) return false
        val holding = File(base, "swap-${clock()}")
        if (!holding.mkdirs()) return false
        // A fingerprint copy belongs to the vault that was live when it was made, so it is dropped on a switch.
        dropFingerprintCopy(File(dir, KEY_DIR))
        dropFingerprintCopy(liveKeyDir)
        // 1. The chosen vault steps out of its slot.
        if (!moveVault(File(dir, KEY_DIR), File(dir, DATA_DIR), holding)) {
            holding.deleteRecursively()
            return false
        }
        // 2. The live vault, if there is one, takes the slot.
        val hadLive = File(liveKeyDir, KEY_NAME).isFile
        if (hadLive && !moveVault(liveKeyDir, liveDataDir, dir)) {
            moveVault(File(holding, KEY_DIR), File(holding, DATA_DIR), dir)
            holding.deleteRecursively()
            return false
        }
        if (!hadLive) {
            // Leftovers with no key file can't be opened by anything, so they only get in the way.
            liveDataDir.deleteRecursively()
            liveKeyDir.deleteRecursively()
        }
        // 3. The chosen vault becomes the live one.
        if (!moveVault(File(holding, KEY_DIR), File(holding, DATA_DIR), liveKeyDir.parentFile!!, liveKeyDir.name, liveDataDir.name)) {
            if (hadLive) moveVault(File(dir, KEY_DIR), File(dir, DATA_DIR), liveKeyDir.parentFile!!, liveKeyDir.name, liveDataDir.name)
            moveVault(File(holding, KEY_DIR), File(holding, DATA_DIR), dir)
            holding.deleteRecursively()
            return false
        }
        holding.deleteRecursively()
        if (hadLive) writeTime(dir) else dir.deleteRecursively()
        return true
    }

    /** Permanently deletes a set-aside vault once it is old enough. */
    fun delete(slot: Int): Boolean {
        val vault = list().firstOrNull { it.slot == slot } ?: return false
        if (!isDeletable(vault)) return false
        return slotDir(slot).deleteRecursively()
    }

    private fun dropFingerprintCopy(keyDir: File) {
        File(keyDir, "biometric-key.bin").delete()
    }

    private fun slotDir(slot: Int) = File(base, "slot-$slot")

    private fun keyFile(dir: File) = File(File(dir, KEY_DIR), KEY_NAME)

    private fun readTime(dir: File): Long =
        runCatching { File(dir, TIME_NAME).readText().trim().toLong() }.getOrDefault(0L)

    private fun writeTime(dir: File) {
        runCatching { File(dir, TIME_NAME).writeText(clock().toString()) }
    }

    /** Moves a key directory and a data directory into [target]. Both move, or neither does. */
    private fun moveVault(
        keyFrom: File,
        dataFrom: File,
        target: File,
        keyName: String = KEY_DIR,
        dataName: String = DATA_DIR,
    ): Boolean {
        val keyTo = File(target, keyName)
        val dataTo = File(target, dataName)
        if (!keyFrom.renameTo(keyTo)) return false
        if (dataFrom.exists() && !dataFrom.renameTo(dataTo)) {
            keyTo.renameTo(keyFrom)
            return false
        }
        return true
    }

    companion object {
        const val MAX_SLOTS = 5
        const val DELETE_AFTER_MILLIS = 7L * 24 * 60 * 60 * 1000
        private const val KEY_DIR = "vault-key"
        private const val DATA_DIR = "vault-data"
        private const val KEY_NAME = "vault-key.bin"
        private const val TIME_NAME = "set-aside-at.txt"
    }
}
