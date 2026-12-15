package com.example.bvonixvault.security

import com.example.bvonixvault.core.security.BiometricBlob
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BiometricBlobTest {
    @Test
    fun packAndUnpack_roundTrip() {
        val iv = ByteArray(12) { it.toByte() }
        val ciphertext = ByteArray(48) { (it + 100).toByte() }
        val (readIv, readCiphertext) = BiometricBlob.unpack(BiometricBlob.pack(iv, ciphertext))!!
        assertArrayEquals(iv, readIv)
        assertArrayEquals(ciphertext, readCiphertext)
    }

    @Test
    fun unpack_rejectsDamagedBlobs() {
        assertNull(BiometricBlob.unpack(ByteArray(0)))
        assertNull(BiometricBlob.unpack(byteArrayOf(0, 1, 2, 3)))
        assertNull(BiometricBlob.unpack(byteArrayOf(12, 1, 2, 3)))
        assertNull(BiometricBlob.unpack(ByteArray(13).also { it[0] = 12 }))
    }
}
