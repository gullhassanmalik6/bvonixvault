package com.example.bvonixvault.core.security

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import javax.inject.Inject

/**
 * Argon2id via Bouncy Castle's lightweight API (bcprov 1.87).
 *
 * The provider is not installed into the JCA, so Android's Conscrypt
 * provider remains the default for AES. Bouncy Castle is maintained by the
 * Legion of the Bouncy Castle. This class does not implement Argon2 itself.
 */
class Argon2idDeriver @Inject constructor() {
    fun derive(
        password: CharArray,
        salt: ByteArray,
        parameters: KdfParameters,
        outputSizeBytes: Int = AesGcmCipher.KEY_SIZE_BYTES,
    ): ByteArray {
        require(salt.size >= MIN_SALT_BYTES) { "Argon2 salt is too short" }
        require(outputSizeBytes == AesGcmCipher.KEY_SIZE_BYTES) { "Unexpected derived-key length" }
        val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withMemoryAsKB(parameters.memoryKiB)
            .withIterations(parameters.iterations)
            .withParallelism(parameters.parallelism)
        val generator = Argon2BytesGenerator()
        generator.init(builder.build())
        val output = ByteArray(outputSizeBytes)
        generator.generateBytes(password, output)
        return output
    }

    private companion object {
        const val MIN_SALT_BYTES = 16
    }
}
