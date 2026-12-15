package com.example.bvonixvault.security

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.CryptoAuthenticationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AesGcmCipherTest {
    private val cipher = AesGcmCipher()

    @Test
    fun roundTrip_returnsOriginalPlaintext() {
        val key = ByteArray(AesGcmCipher.KEY_SIZE_BYTES) { index -> index.toByte() }
        val plaintext = "passport-number".encodeToByteArray()
        val associated = "record-field".encodeToByteArray()
        val payload = cipher.encrypt(key, plaintext, associated)
        val opened = cipher.decrypt(key, payload, associated)
        assertTrue(opened.contentEquals(plaintext))
        key.fill(0)
        opened.fill(0)
    }

    @Test
    fun ciphertext_doesNotContainPlaintext() {
        val key = ByteArray(AesGcmCipher.KEY_SIZE_BYTES) { 9 }
        val secret = "super-secret-value"
        val payload = cipher.encrypt(key, secret.encodeToByteArray())
        val encoded = payload.ciphertext.toString(Charsets.ISO_8859_1)
        assertFalse(encoded.contains(secret))
        key.fill(0)
    }

    @Test
    fun tamperedCiphertext_failsAuthentication() {
        val key = ByteArray(AesGcmCipher.KEY_SIZE_BYTES) { 3 }
        val payload = cipher.encrypt(key, "vault".encodeToByteArray(), "aad".encodeToByteArray())
        payload.ciphertext[0] = (payload.ciphertext[0].toInt() xor 0x01).toByte()
        assertThrows(CryptoAuthenticationException::class.java) {
            cipher.decrypt(key, payload, "aad".encodeToByteArray())
        }
        key.fill(0)
    }

    @Test
    fun wrongAssociatedData_failsAuthentication() {
        val key = ByteArray(AesGcmCipher.KEY_SIZE_BYTES) { 4 }
        val payload = cipher.encrypt(key, "vault".encodeToByteArray(), "expected".encodeToByteArray())
        assertThrows(CryptoAuthenticationException::class.java) {
            cipher.decrypt(key, payload, "changed".encodeToByteArray())
        }
        key.fill(0)
    }

    @Test
    fun wrongKey_failsAuthentication() {
        val key = ByteArray(AesGcmCipher.KEY_SIZE_BYTES) { 5 }
        val other = ByteArray(AesGcmCipher.KEY_SIZE_BYTES) { 6 }
        val payload = cipher.encrypt(key, "vault".encodeToByteArray())
        assertThrows(CryptoAuthenticationException::class.java) {
            cipher.decrypt(other, payload)
        }
        key.fill(0)
        other.fill(0)
    }

    @Test
    fun nonces_areUniqueAcrossEncryptions() {
        val key = ByteArray(AesGcmCipher.KEY_SIZE_BYTES) { 7 }
        val nonces = HashSet<String>()
        repeat(1000) {
            val payload = cipher.encrypt(key, byteArrayOf(1))
            assertTrue(nonces.add(payload.nonce.toList().toString()))
        }
        assertEquals(1000, nonces.size)
        key.fill(0)
    }

    @Test
    fun selfTest_passes() {
        assertTrue(cipher.selfTest())
    }
}
