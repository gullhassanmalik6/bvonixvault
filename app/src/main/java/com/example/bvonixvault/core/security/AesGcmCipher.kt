package com.example.bvonixvault.core.security

import java.security.GeneralSecurityException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject

/**
 * AES-256-GCM using the platform JCA provider (Conscrypt on Android, the
 * default JCE provider in JVM unit tests). No custom cipher is implemented.
 *
 * Each [encrypt] call draws a new 96-bit random nonce. NIST SP 800-38D
 * recommends staying far below 2^32 messages per key when nonces are random.
 * A personal vault does not approach that limit. Callers must still never
 * reuse a nonce with the same key.
 */
class AesGcmCipher @Inject constructor() {
    fun encrypt(
        key: ByteArray,
        plaintext: ByteArray,
        associatedData: ByteArray = ByteArray(0),
    ): EncryptedPayload {
        requireAes256(key)
        val nonce = SecureBytes.next(NONCE_SIZE_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey(key), GCMParameterSpec(TAG_SIZE_BITS, nonce))
        if (associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData)
        }
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedPayload(nonce, ciphertext)
    }

    fun decrypt(
        key: ByteArray,
        payload: EncryptedPayload,
        associatedData: ByteArray = ByteArray(0),
    ): ByteArray {
        requireAes256(key)
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(key),
                GCMParameterSpec(TAG_SIZE_BITS, payload.nonce),
            )
            if (associatedData.isNotEmpty()) {
                cipher.updateAAD(associatedData)
            }
            return cipher.doFinal(payload.ciphertext)
        } catch (exception: AEADBadTagException) {
            throw CryptoAuthenticationException()
        } catch (exception: GeneralSecurityException) {
            throw CryptoAuthenticationException()
        }
    }

    /**
     * Encrypts and decrypts a fixed string with a throwaway key.
     * A passing result means this process can use AES-256-GCM. It does not
     * certify the device, the password, or the vault contents.
     */
    fun selfTest(): Boolean {
        val key = SecureBytes.next(KEY_SIZE_BYTES)
        val plaintext = SELF_TEST_PLAINTEXT.encodeToByteArray()
        val associated = SELF_TEST_AAD.encodeToByteArray()
        return try {
            val payload = encrypt(key, plaintext, associated)
            val opened = decrypt(key, payload, associated)
            opened.contentEquals(plaintext)
        } catch (_: Exception) {
            false
        } finally {
            key.wipe()
        }
    }

    private fun secretKey(key: ByteArray): SecretKey = SecretKeySpec(key, "AES")

    private fun requireAes256(key: ByteArray) {
        require(key.size == KEY_SIZE_BYTES) { "AES-256 key must be $KEY_SIZE_BYTES bytes" }
    }

    companion object {
        const val KEY_SIZE_BYTES = 32
        const val NONCE_SIZE_BYTES = 12
        const val TAG_SIZE_BITS = 128
        const val TAG_SIZE_BYTES = TAG_SIZE_BITS / 8
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val SELF_TEST_PLAINTEXT = "secure-vault-self-test"
        private const val SELF_TEST_AAD = "secure-vault-aad"
    }
}
