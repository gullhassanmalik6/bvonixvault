package com.example.bvonixvault.domain.policy

import com.example.bvonixvault.domain.model.PasswordRejection
import com.example.bvonixvault.domain.model.PasswordStrength
import javax.inject.Inject

/**
 * Local master-password rules. Length is the acceptance gate so a long
 * lowercase passphrase is allowed. The strength label is an estimate for
 * the screen, not a measurement of resistance to attack.
 */
class MasterPasswordPolicy @Inject constructor() {
    fun rejection(password: CharArray, confirmation: CharArray): PasswordRejection? {
        val reason = rejectionOf(password)
        if (reason != null) return reason
        if (!password.contentEquals(confirmation)) return PasswordRejection.ConfirmationMismatch
        return null
    }

    fun strength(password: CharArray): PasswordStrength {
        if (rejectionOf(password) != null) return PasswordStrength.Weak
        val classes = characterClasses(password)
        return when {
            password.size >= 16 && classes >= 3 -> PasswordStrength.Strong
            password.size >= 12 && classes >= 2 -> PasswordStrength.Fair
            else -> PasswordStrength.Weak
        }
    }

    /** Live checklist for the setup screen. Nothing is shown as passed for an empty field. */
    fun checks(password: CharArray): PasswordChecks {
        if (password.isEmpty()) return PasswordChecks(false, false, false)
        val common = password.all { it == password[0] } || BLOCKLIST.contains(String(password).lowercase())
        return PasswordChecks(
            longEnough = password.size >= MIN_LENGTH,
            mixedCharacters = characterClasses(password) >= 2,
            notCommon = !common,
        )
    }

    private fun rejectionOf(password: CharArray): PasswordRejection? {
        if (password.size < MIN_LENGTH) return PasswordRejection.TooShort
        if (password.size > MAX_LENGTH) return PasswordRejection.TooLong
        if (password.all { it == password[0] }) return PasswordRejection.TooRepetitive
        val normalized = String(password).lowercase()
        if (BLOCKLIST.contains(normalized)) return PasswordRejection.Blocklisted
        return null
    }

    private fun characterClasses(password: CharArray): Int {
        var lower = false
        var upper = false
        var digit = false
        var other = false
        password.forEach { character ->
            when {
                character.isLowerCase() -> lower = true
                character.isUpperCase() -> upper = true
                character.isDigit() -> digit = true
                else -> other = true
            }
        }
        return listOf(lower, upper, digit, other).count { it }
    }

    private companion object {
        const val MIN_LENGTH = 12
        const val MAX_LENGTH = 128
        val BLOCKLIST = setOf(
            "passwordpassword",
            "password1234",
            "123456789012",
            "qwertyuiopas",
            "letmeinplease",
            "changeme1234",
            "securevault1",
        )
    }
}

data class PasswordChecks(
    val longEnough: Boolean,
    val mixedCharacters: Boolean,
    val notCommon: Boolean,
)
