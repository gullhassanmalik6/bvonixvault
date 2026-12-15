package com.example.bvonixvault.core.security

import java.security.SecureRandom

/**
 * Cryptographically secure random bytes from the platform [SecureRandom].
 * A new instance is used per call. On Android this is seeded from the system
 * CSPRNG. This is not a custom random-number generator.
 */
object SecureBytes {
    fun next(size: Int): ByteArray {
        require(size > 0) { "Random size must be positive" }
        val bytes = ByteArray(size)
        SecureRandom().nextBytes(bytes)
        return bytes
    }
}
