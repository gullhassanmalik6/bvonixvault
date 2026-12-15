package com.example.bvonixvault.domain.repository

interface VaultKeyRepository {
    fun exists(): Boolean

    /**
     * Creates the wrapped database key. Clears [password] before returning.
     * The returned key is a copy the caller must wipe after installing it
     * into the session.
     */
    fun create(password: CharArray): ByteArray

    /**
     * Unwraps the database key. Clears [password] before returning.
     * Authentication failure and tampering both surface as [InvalidCredentialException].
     */
    fun unlock(password: CharArray): ByteArray

    /** True when a recovery key has been created for this vault. */
    fun hasRecovery(): Boolean

    /**
     * Wraps the same database key a second time under a recovery code. Replaces any earlier
     * recovery code, which stops working. Clears [code]; [databaseKey] stays the caller's to wipe.
     */
    fun setRecovery(databaseKey: ByteArray, code: CharArray)

    /** Unwraps the database key with the recovery code. Clears [code]. */
    fun unlockWithRecovery(code: CharArray): ByteArray

    /** Re-wraps the database key under a new master password, replacing the old one. Clears [newPassword]. */
    fun replacePassword(databaseKey: ByteArray, newPassword: CharArray)

    /** Deletes the wrapped key file. Without it the vault data can no longer be opened. */
    fun destroy()
}

class VaultAlreadyExistsException : Exception()

class VaultNotFoundException : Exception()

class VaultKeyDamagedException : Exception()

/** Wrong passphrase or a failed authentication tag. No detail is attached. */
class InvalidCredentialException : Exception()
