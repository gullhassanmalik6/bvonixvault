package com.example.bvonixvault.security

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.KdfParameters
import com.example.bvonixvault.data.local.FileVaultKeyRepository
import com.example.bvonixvault.domain.policy.RecoveryCode
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RecoveryKeyTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val parameters = KdfParameters(memoryKiB = 128, iterations = 2, parallelism = 1)

    private fun repository() = FileVaultKeyRepository(
        keyFile = File(folder.root, "vault-key/vault-key.bin"),
        cipher = AesGcmCipher(),
        deriver = Argon2idDeriver(),
        parameters = parameters,
    )

    @Test
    fun generatedCodes_haveTheRightShapeAndDiffer() {
        val a = RecoveryCode.generate()
        val b = RecoveryCode.generate()
        assertEquals(RecoveryCode.LENGTH, a.size)
        assertNotEquals(a.concatToString(), b.concatToString())
        val shown = RecoveryCode.display(a)
        assertEquals(5, shown.split("-").size)
        assertTrue(shown.split("-").all { it.length == 5 })
        assertTrue(a.none { it in "01OI" })
    }

    @Test
    fun normalize_ignoresCaseSpacesAndDashes_andRejectsBadInput() {
        val code = RecoveryCode.generate()
        val typed = RecoveryCode.display(code).lowercase().replace("-", " - ")
        assertEquals(code.concatToString(), RecoveryCode.normalize(typed)!!.concatToString())
        assertNull(RecoveryCode.normalize("too short"))
        assertNull(RecoveryCode.normalize(RecoveryCode.display(code) + "A"))
        assertNull(RecoveryCode.normalize("0".repeat(RecoveryCode.LENGTH)))
    }

    @Test
    fun theRecoveryKey_unlocksTheSameDatabaseKeyAsThePassword() {
        val repository = repository()
        val databaseKey = repository.create("original password here".toCharArray())
        assertFalse(repository.hasRecovery())
        val code = RecoveryCode.generate()
        repository.setRecovery(databaseKey, code.copyOf())
        assertTrue(repository.hasRecovery())

        val viaCode = repository.unlockWithRecovery(code.copyOf())
        val viaPassword = repository.unlock("original password here".toCharArray())
        assertTrue(viaCode.contentEquals(databaseKey))
        assertTrue(viaPassword.contentEquals(databaseKey))
    }

    @Test
    fun aWrongRecoveryKey_isRejected() {
        val repository = repository()
        val databaseKey = repository.create("original password here".toCharArray())
        repository.setRecovery(databaseKey, RecoveryCode.generate())
        assertThrows(InvalidCredentialException::class.java) {
            repository.unlockWithRecovery(RecoveryCode.generate())
        }
    }

    @Test
    fun resettingThePassword_keepsTheSameDatabaseKey_andRetiresTheOldPassword() {
        val repository = repository()
        val databaseKey = repository.create("original password here".toCharArray())
        val code = RecoveryCode.generate()
        repository.setRecovery(databaseKey, code.copyOf())

        val recovered = repository.unlockWithRecovery(code.copyOf())
        repository.replacePassword(recovered, "a brand new password".toCharArray())

        assertThrows(InvalidCredentialException::class.java) {
            repository.unlock("original password here".toCharArray())
        }
        assertTrue(repository.unlock("a brand new password".toCharArray()).contentEquals(databaseKey))
        // The recovery key still works afterwards.
        assertTrue(repository.unlockWithRecovery(code.copyOf()).contentEquals(databaseKey))
    }

    @Test
    fun aNewRecoveryKey_replacesTheOldOne() {
        val repository = repository()
        val databaseKey = repository.create("original password here".toCharArray())
        val first = RecoveryCode.generate()
        val second = RecoveryCode.generate()
        repository.setRecovery(databaseKey, first.copyOf())
        repository.setRecovery(databaseKey, second.copyOf())
        assertThrows(InvalidCredentialException::class.java) { repository.unlockWithRecovery(first.copyOf()) }
        assertNotNull(repository.unlockWithRecovery(second.copyOf()))
    }

    @Test
    fun theRecoveryFile_doesNotContainTheKeyOrCode() {
        val repository = repository()
        val databaseKey = repository.create("original password here".toCharArray())
        val code = RecoveryCode.generate()
        repository.setRecovery(databaseKey, code.copyOf())
        val bytes = File(folder.root, "vault-key/recovery-key.bin").readBytes()
        assertFalse(bytes.toString(Charsets.ISO_8859_1).contains(code.concatToString()))
        assertFalse(bytes.toList().windowed(databaseKey.size).any { it.toByteArray().contentEquals(databaseKey) })
    }

    @Test
    fun destroy_removesTheRecoveryKeyToo() {
        val repository = repository()
        val databaseKey = repository.create("original password here".toCharArray())
        repository.setRecovery(databaseKey, RecoveryCode.generate())
        repository.destroy()
        assertFalse(repository.exists())
        assertFalse(repository.hasRecovery())
    }
}

