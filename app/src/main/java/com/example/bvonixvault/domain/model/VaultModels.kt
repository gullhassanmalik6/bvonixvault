package com.example.bvonixvault.domain.model

sealed interface VaultGate {
    data object Loading : VaultGate
    data object NeedsSetup : VaultGate
    data object Locked : VaultGate
    data object Unlocked : VaultGate
}

sealed interface VaultSetupResult {
    data object Created : VaultSetupResult
    data class Rejected(val reason: PasswordRejection) : VaultSetupResult
    data object AlreadyExists : VaultSetupResult
    data object Failed : VaultSetupResult
}

sealed interface UnlockResult {
    data object Unlocked : UnlockResult
    data object Rejected : UnlockResult
    data object NotFound : UnlockResult
    data object Damaged : UnlockResult
    data object Failed : UnlockResult
}

enum class PasswordRejection {
    TooShort,
    TooLong,
    TooRepetitive,
    Blocklisted,
    ConfirmationMismatch,
}

enum class PasswordStrength {
    Weak,
    Fair,
    Strong,
}

enum class ThemeMode {
    System,
    Light,
    Dark,
}
