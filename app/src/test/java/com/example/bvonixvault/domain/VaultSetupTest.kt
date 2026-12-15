package com.example.bvonixvault.domain

import com.example.bvonixvault.domain.model.PasswordRejection
import com.example.bvonixvault.domain.model.PasswordStrength
import com.example.bvonixvault.domain.model.VaultSetupResult
import com.example.bvonixvault.domain.policy.MasterPasswordPolicy
import com.example.bvonixvault.domain.repository.VaultKeyRepository
import com.example.bvonixvault.domain.session.VaultSession
import com.example.bvonixvault.domain.usecase.CreateVaultUseCase
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterPasswordPolicyTest {
    private val policy = MasterPasswordPolicy()

    @Test
    fun shortPassword_isRejected() {
        val password = "short-pass".toCharArray()
        assertEquals(PasswordRejection.TooShort, policy.rejection(password, password.copyOf()))
        assertEquals(PasswordStrength.Weak, policy.strength(password))
    }

    @Test
    fun mismatchedConfirmation_isRejected() {
        val password = "correct horse battery".toCharArray()
        val confirmation = "correct horse batterx".toCharArray()
        assertEquals(PasswordRejection.ConfirmationMismatch, policy.rejection(password, confirmation))
    }

    @Test
    fun longMixedPassphrase_isStrong() {
        val password = "Correct-horse-battery".toCharArray()
        assertEquals(null, policy.rejection(password, password.copyOf()))
        assertEquals(PasswordStrength.Strong, policy.strength(password))
    }
}

class CreateVaultUseCaseTest {
    @Test
    fun mismatch_doesNotCreateAKey() = runTest {
        val repository = mockk<VaultKeyRepository>()
        val useCase = CreateVaultUseCase(repository, VaultSession(), MasterPasswordPolicy())
        val result = useCase("correct horse battery".toCharArray(), "different passphrase".toCharArray())
        assertTrue(result is VaultSetupResult.Rejected)
        verify(exactly = 0) { repository.create(any()) }
        confirmVerified(repository)
    }

    @Test
    fun acceptedPassword_unlocksTheSession() = runTest {
        val repository = mockk<VaultKeyRepository>()
        val session = VaultSession()
        val key = ByteArray(32) { 7 }
        every { repository.exists() } returns false
        every { repository.create(any()) } returns key
        val useCase = CreateVaultUseCase(repository, session, MasterPasswordPolicy())
        val result = useCase("Correct-horse-battery".toCharArray(), "Correct-horse-battery".toCharArray())
        assertEquals(VaultSetupResult.Created, result)
        assertTrue(session.isUnlocked.value)
        session.lock()
    }
}
