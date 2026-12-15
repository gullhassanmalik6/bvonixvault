package com.example.bvonixvault.security

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.KdfParameters
import com.example.bvonixvault.data.local.FileVaultKeyRepository
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import com.example.bvonixvault.domain.repository.VaultAlreadyExistsException
import com.example.bvonixvault.domain.repository.VaultKeyDamagedException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileVaultKeyRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val parameters = KdfParameters(memoryKiB = 128, iterations = 2, parallelism = 1)

    @Test
    fun createAndUnlock_roundTripTheDatabaseKey() {
        val file = keyFile()
        val repository = repository(file)
        val created = repository.create("correct horse battery".toCharArray())
        val unlocked = repository.unlock("correct horse battery".toCharArray())
        val stored = file.readBytes()
        assertTrue(created.contentEquals(unlocked))
        assertFalse(stored.toString(Charsets.ISO_8859_1).contains("correct horse"))
        assertFalse(containsRawKey(stored, created))
        created.fill(0)
        unlocked.fill(0)
    }

    @Test
    fun wrongPassword_doesNotChangeTheFile() {
        val file = keyFile()
        val repository = repository(file)
        repository.create("correct horse battery".toCharArray())
        val before = file.readBytes()
        assertThrows(InvalidCredentialException::class.java) {
            repository.unlock("wrong horse battery".toCharArray())
        }
        assertTrue(before.contentEquals(file.readBytes()))
    }

    @Test
    fun tamperedCiphertext_isRejected() {
        val file = keyFile()
        val repository = repository(file)
        repository.create("correct horse battery".toCharArray())
        val stored = file.readBytes()
        stored[stored.lastIndex] = (stored[stored.lastIndex].toInt() xor 0x01).toByte()
        file.writeBytes(stored)
        assertThrows(InvalidCredentialException::class.java) {
            repository.unlock("correct horse battery".toCharArray())
        }
    }

    @Test
    fun truncatedFile_isRejectedAndLeftInPlace() {
        val file = keyFile()
        val repository = repository(file)
        repository.create("correct horse battery".toCharArray())
        val truncated = file.readBytes().copyOf(8)
        file.writeBytes(truncated)
        assertThrows(VaultKeyDamagedException::class.java) {
            repository.unlock("correct horse battery".toCharArray())
        }
        assertTrue(truncated.contentEquals(file.readBytes()))
    }

    @Test
    fun secondCreate_doesNotOverwrite() {
        val file = keyFile()
        val repository = repository(file)
        val first = repository.create("correct horse battery".toCharArray())
        assertThrows(VaultAlreadyExistsException::class.java) {
            repository.create("another passphrase".toCharArray())
        }
        val unlocked = repository.unlock("correct horse battery".toCharArray())
        assertTrue(first.contentEquals(unlocked))
        first.fill(0)
        unlocked.fill(0)
    }

    private fun keyFile(): File = File(folder.root, "vault-key.bin")

    private fun repository(file: File): FileVaultKeyRepository {
        return FileVaultKeyRepository(
            keyFile = file,
            cipher = AesGcmCipher(),
            deriver = Argon2idDeriver(),
            parameters = parameters,
        )
    }

    private fun containsRawKey(stored: ByteArray, key: ByteArray): Boolean {
        if (key.isEmpty() || stored.size < key.size) return false
        for (index in 0..stored.size - key.size) {
            if (stored.copyOfRange(index, index + key.size).contentEquals(key)) return true
        }
        return false
    }
}
