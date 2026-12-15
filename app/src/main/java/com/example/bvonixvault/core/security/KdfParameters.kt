package com.example.bvonixvault.core.security

/**
 * Argon2id parameters stored with the wrapped vault key so a later change
 * does not make existing vaults unreadable.
 *
 * [PRODUCTION] follows the OWASP Password Storage Cheat Sheet minimum for
 * Argon2id: 19 MiB of memory, 2 iterations, and parallelism 1. The higher
 * OWASP profile (46 MiB, 1 iteration) is more likely to fail on low-RAM
 * phones. Parameters are authenticated as AES-GCM associated data.
 */
data class KdfParameters(
    val memoryKiB: Int,
    val iterations: Int,
    val parallelism: Int,
) {
    init {
        require(memoryKiB in MIN_MEMORY_KIB..MAX_MEMORY_KIB) { "Rejected Argon2 memory parameter" }
        require(iterations in 1..MAX_ITERATIONS) { "Rejected Argon2 iteration parameter" }
        require(parallelism in 1..MAX_PARALLELISM) { "Rejected Argon2 parallelism parameter" }
    }

    companion object {
        const val MIN_MEMORY_KIB = 32
        const val MAX_MEMORY_KIB = 262_144
        const val MAX_ITERATIONS = 20
        const val MAX_PARALLELISM = 4

        val PRODUCTION = KdfParameters(
            memoryKiB = 19 * 1024,
            iterations = 2,
            parallelism = 1,
        )
    }
}
