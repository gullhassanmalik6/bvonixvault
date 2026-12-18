package com.example.bvonixvault.core.security

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

enum class BiometricStatus {
    Available,
    NeedsNewerAndroid,
    NoHardware,
    NotEnrolled,
    TemporarilyUnavailable,
}

/** The file format for the wrapped database key: iv length (1 byte) | iv | ciphertext+tag. */
object BiometricBlob {
    fun pack(iv: ByteArray, ciphertext: ByteArray): ByteArray {
        require(iv.size in 1..255)
        return byteArrayOf(iv.size.toByte()) + iv + ciphertext
    }

    /** Returns iv to ciphertext, or null if the bytes are not a well-formed blob. */
    fun unpack(bytes: ByteArray): Pair<ByteArray, ByteArray>? {
        if (bytes.isEmpty()) return null
        val ivLength = bytes[0].toInt() and 0xFF
        if (ivLength == 0 || bytes.size <= 1 + ivLength) return null
        return bytes.copyOfRange(1, 1 + ivLength) to bytes.copyOfRange(1 + ivLength, bytes.size)
    }
}

/**
 * Fingerprint (and other strong biometric) unlock.
 *
 * A key in the Android Keystore wraps the vault's database key. That Keystore key can only be used
 * right after a successful strong biometric check, and Android discards it if a new fingerprint is
 * added to the phone. The password still works and still opens everything. A copy of the wrapped
 * key lives in the vault key folder, so it moves with the vault when one is set aside.
 *
 * Needs Android 11 or newer, where the system lets a key demand a strong biometric for every use.
 */
@Singleton
class BiometricVaultKey @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val file = File(File(context.noBackupFilesDir, "vault-key"), FILE_NAME)

    fun status(): BiometricStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return BiometricStatus.NeedsNewerAndroid
        val manager = context.getSystemService(BiometricManager::class.java)
            ?: return BiometricStatus.NoHardware
        return when (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.Available
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NotEnrolled
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus.TemporarilyUnavailable
            else -> BiometricStatus.NoHardware
        }
    }

    /** True when a wrapped key is stored and the phone can still check a strong biometric. */
    fun isEnabled(): Boolean = file.isFile && file.length() > 0L

    /** True when the lock screen should offer the fingerprint. */
    fun canUnlock(): Boolean = isEnabled() && status() == BiometricStatus.Available

    /** Makes a new Keystore key (replacing any old one) and returns a cipher ready to wrap the database key. */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    fun newEncryptCipher(): Cipher {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) { "Fingerprint unlock needs Android 11 or newer." }
        deleteKey()
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            .setInvalidatedByBiometricEnrollment(true)
            .build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(spec)
        val key = generator.generateKey()
        return Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    /** Stores [databaseKey], wrapped with the [cipher] a biometric check just unlocked. */
    fun store(cipher: Cipher, databaseKey: ByteArray) {
        val ciphertext = cipher.doFinal(databaseKey)
        val blob = BiometricBlob.pack(cipher.iv, ciphertext)
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "$FILE_NAME.tmp")
        try {
            temporary.writeBytes(blob)
            if (file.exists()) file.delete()
            if (!temporary.renameTo(file)) throw java.io.IOException("Could not save the fingerprint key")
        } finally {
            blob.wipe()
            temporary.delete()
        }
    }

    /**
     * A cipher the biometric prompt can unlock to read the database key back, or null when the
     * stored key is no longer usable (a new fingerprint was added, or the file is damaged). In
     * that case fingerprint unlock is switched off and the password is needed.
     */
    fun newDecryptCipher(): Cipher? {
        val blob = runCatching { file.readBytes() }.getOrNull() ?: return null
        val parts = BiometricBlob.unpack(blob)
        blob.wipe()
        if (parts == null) {
            disable()
            return null
        }
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
            val key = keyStore.getKey(ALIAS, null) as? SecretKey
            if (key == null) {
                disable()
                null
            } else {
                Cipher.getInstance(TRANSFORMATION).apply {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, parts.first))
                }
            }
        } catch (_: KeyPermanentlyInvalidatedException) {
            disable()
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Reads the database key with a [cipher] that a biometric check unlocked. Null if it doesn't decrypt. */
    fun unwrap(cipher: Cipher): ByteArray? {
        val blob = runCatching { file.readBytes() }.getOrNull() ?: return null
        val parts = BiometricBlob.unpack(blob)
        blob.wipe()
        return parts?.let { runCatching { cipher.doFinal(it.second) }.getOrNull() }
    }

    /** Turns fingerprint unlock off: deletes the wrapped key and the Keystore key. */
    fun disable() {
        file.delete()
        File(file.parentFile, "$FILE_NAME.tmp").delete()
        deleteKey()
    }

    /** Removes only the stored copy, leaving the Keystore key alone. Used when a vault is set aside. */
    fun forgetStoredKeyOnly() {
        file.delete()
    }

    private fun deleteKey() {
        runCatching {
            KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(ALIAS)
        }
    }

    companion object {
        const val FILE_NAME = "biometric-key.bin"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "secure_vault_biometric_wrap"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }
}
