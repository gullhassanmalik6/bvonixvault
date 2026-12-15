package com.example.bvonixvault.security

import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.KdfParameters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class Argon2idDeriverTest {
    private val deriver = Argon2idDeriver()
    private val fast = KdfParameters(memoryKiB = 128, iterations = 2, parallelism = 1)

    @Test
    fun samePasswordAndSalt_produceTheSameKey() {
        val salt = ByteArray(16) { it.toByte() }
        val first = deriver.derive("correct horse".toCharArray(), salt, fast)
        val second = deriver.derive("correct horse".toCharArray(), salt, fast)
        assertTrueContent(first, second)
        first.fill(0)
        second.fill(0)
    }

    @Test
    fun differentSalt_producesADifferentKey() {
        val password = "correct horse".toCharArray()
        val first = deriver.derive(password.copyOf(), ByteArray(16) { 1 }, fast)
        val second = deriver.derive(password.copyOf(), ByteArray(16) { 2 }, fast)
        assertFalse(first.contentEquals(second))
        first.fill(0)
        second.fill(0)
        password.fill('\u0000')
    }

    @Test
    fun productionParameters_matchTheChosenProfile() {
        assertEquals(19 * 1024, KdfParameters.PRODUCTION.memoryKiB)
        assertEquals(2, KdfParameters.PRODUCTION.iterations)
        assertEquals(1, KdfParameters.PRODUCTION.parallelism)
    }

    @Test
    fun productionParameters_deriveA32ByteKey() {
        val key = deriver.derive(
            password = "a-local-test-passphrase".toCharArray(),
            salt = ByteArray(16) { (it + 3).toByte() },
            parameters = KdfParameters.PRODUCTION,
        )
        assertEquals(32, key.size)
        assertFalse(key.all { it == 0.toByte() })
        key.fill(0)
    }

    private fun assertTrueContent(first: ByteArray, second: ByteArray) {
        org.junit.Assert.assertTrue(first.contentEquals(second))
    }
}
