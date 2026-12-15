package com.example.bvonixvault.core.security

/**
 * AES-GCM ciphertext. [ciphertext] includes the authentication tag appended
 * by the JCA provider. The nonce is stored beside it and is not secret.
 */
data class EncryptedPayload(
    val nonce: ByteArray,
    val ciphertext: ByteArray,
) {
    init {
        require(nonce.size == AesGcmCipher.NONCE_SIZE_BYTES) {
            "GCM nonce must be ${AesGcmCipher.NONCE_SIZE_BYTES} bytes"
        }
        require(ciphertext.size >= AesGcmCipher.TAG_SIZE_BYTES) {
            "Ciphertext is missing an authentication tag"
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncryptedPayload) return false
        return nonce.contentEquals(other.nonce) && ciphertext.contentEquals(other.ciphertext)
    }

    override fun hashCode(): Int {
        var result = nonce.contentHashCode()
        result = 31 * result + ciphertext.contentHashCode()
        return result
    }
}
