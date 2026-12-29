package com.example.bvonixvault.data.vault

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.CryptoAuthenticationException
import com.example.bvonixvault.core.security.EncryptedPayload
import com.example.bvonixvault.core.security.KdfParameters
import com.example.bvonixvault.core.security.SecureBytes
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import javax.inject.Inject

/** The file is not a Secure Vault backup, or it is cut short or altered in its header. */
class BackupDamagedException : Exception()

/** The file is a Secure Vault backup from a format this build does not know. */
class BackupUnsupportedVersionException : Exception()

/**
 * Portable encrypted backup, `.svbackup`.
 *
 * Layout, version 1: magic "SVBK" | version | kdf id | memory KiB |
 * iterations | parallelism | salt length | salt | nonce | ciphertext+tag.
 * Everything before the nonce is AES-GCM associated data. The key comes
 * from the backup passphrase through Argon2id. It is not the vault key,
 * so a backup opens on another phone with the passphrase alone.
 *
 * This layout contains records and categories only. Version 2 (see [startStream]) can also carry
 * all file types. Backup history is excluded.
 */
class BackupCodec @Inject constructor(
    private val cipher: AesGcmCipher,
    private val deriver: Argon2idDeriver,
) {
    fun create(
        snapshot: VaultSnapshot,
        passphrase: CharArray,
        parameters: KdfParameters = KdfParameters.PRODUCTION,
    ): ByteArray {
        val salt = SecureBytes.next(SALT_LENGTH)
        var key: ByteArray? = null
        val plaintext = VaultSnapshotCodec.encode(snapshot, includeDocuments = false, includeBackups = false)
        try {
            key = deriver.derive(passphrase, salt, parameters)
            val header = header(parameters, salt)
            val payload = cipher.encrypt(key, plaintext, header)
            return ByteBuffer.allocate(header.size + payload.nonce.size + payload.ciphertext.size)
                .put(header)
                .put(payload.nonce)
                .put(payload.ciphertext)
                .array()
        } finally {
            plaintext.wipe()
            key?.wipe()
            salt.wipe()
        }
    }

    fun open(bytes: ByteArray, passphrase: CharArray): VaultSnapshot {
        val minimum = FIXED_HEADER + SALT_LENGTH + AesGcmCipher.NONCE_SIZE_BYTES + AesGcmCipher.TAG_SIZE_BYTES
        if (bytes.size < minimum || bytes.size > MAX_BYTES) throw BackupDamagedException()
        val buffer = ByteBuffer.wrap(bytes)
        val magic = ByteArray(MAGIC.size)
        buffer.get(magic)
        if (!magic.contentEquals(MAGIC)) throw BackupDamagedException()
        val version = buffer.get().toInt() and 0xFF
        if (version != VERSION) throw BackupUnsupportedVersionException()
        val kdf = buffer.get().toInt() and 0xFF
        if (kdf != KDF_ARGON2ID) throw BackupUnsupportedVersionException()
        val memory = buffer.int
        val iterations = buffer.int
        val parallelism = buffer.int
        val saltLength = buffer.get().toInt() and 0xFF
        if (saltLength !in SALT_LENGTH..MAX_SALT_LENGTH) throw BackupDamagedException()
        if (buffer.remaining() < saltLength + AesGcmCipher.NONCE_SIZE_BYTES + AesGcmCipher.TAG_SIZE_BYTES) {
            throw BackupDamagedException()
        }
        val parameters = try {
            KdfParameters(memory, iterations, parallelism)
        } catch (_: IllegalArgumentException) {
            throw BackupDamagedException()
        }
        val salt = ByteArray(saltLength)
        buffer.get(salt)
        val associated = bytes.copyOfRange(0, buffer.position())
        val nonce = ByteArray(AesGcmCipher.NONCE_SIZE_BYTES)
        buffer.get(nonce)
        val ciphertext = ByteArray(buffer.remaining())
        buffer.get(ciphertext)
        var key: ByteArray? = null
        var plaintext: ByteArray? = null
        try {
            key = deriver.derive(passphrase, salt, parameters)
            plaintext = try {
                cipher.decrypt(key, EncryptedPayload(nonce, ciphertext), associated)
            } catch (_: CryptoAuthenticationException) {
                // AES-GCM cannot tell a wrong passphrase from altered data.
                throw InvalidCredentialException()
            }
            return try {
                VaultSnapshotCodec.decode(plaintext)
            } catch (_: VaultDataCorruptException) {
                throw BackupDamagedException()
            }
        } finally {
            key?.wipe()
            plaintext?.wipe()
            salt.wipe()
        }
    }

    /**
     * Starts a version 2 backup that is written to [out] piece by piece, so it can carry photos
     * and videos. Add the snapshot first, then each file, then call finish on the writer.
     */
    fun startStream(
        out: OutputStream,
        passphrase: CharArray,
        parameters: KdfParameters = KdfParameters.PRODUCTION,
    ): BackupStreamWriter {
        val salt = SecureBytes.next(SALT_LENGTH)
        var key: ByteArray? = null
        try {
            key = deriver.derive(passphrase, salt, parameters)
            val header = header(parameters, salt, STREAM_VERSION)
            out.write(header)
            val writer = BackupStreamWriter(out, key, header, cipher)
            key = null
            return writer
        } finally {
            key?.wipe()
            salt.wipe()
        }
    }

    /** Reuse the password-derived credential for scheduled v2 snapshots. Each chunk
     * still gets a fresh random nonce. The caller seals the credential with the vault key. */
    internal fun scheduleCredential(passphrase: CharArray, parameters: KdfParameters = KdfParameters.PRODUCTION): ByteArray {
        val salt = SecureBytes.next(SALT_LENGTH)
        val key = deriver.derive(passphrase, salt, parameters)
        return try { header(parameters, salt, STREAM_VERSION) + key } finally { key.wipe() }
    }

    internal fun scheduledWriter(out: OutputStream, credential: ByteArray): BackupStreamWriter {
        val input = credential.inputStream()
        val parsed = readStreamHeader(input)
        require(input.available() == AesGcmCipher.KEY_SIZE_BYTES)
        out.write(parsed.header)
        return BackupStreamWriter(out, input.readBytes(), parsed.header, cipher)
    }

    internal fun scheduledReader(input: InputStream, credential: ByteArray): BackupStreamReader {
        val parsed = readStreamHeader(credential.inputStream())
        val key = credential.copyOfRange(parsed.header.size, credential.size)
        return try { openStreamWithKey(input, key) } finally { key.wipe() }
    }

    /** Opens a version 2 backup for reading, deriving the key from [passphrase] (which the caller wipes). */
    fun openStream(input: InputStream, passphrase: CharArray): BackupStreamReader {
        val parsed = readStreamHeader(input)
        val key = deriver.derive(passphrase, parsed.salt, parsed.parameters)
        return BackupStreamReader(input, key, parsed.header, cipher)
    }

    /** Opens a version 2 backup again with a key from an earlier [BackupStreamReader.keyCopy]. */
    fun openStreamWithKey(input: InputStream, key: ByteArray): BackupStreamReader {
        val parsed = readStreamHeader(input)
        return BackupStreamReader(input, key.copyOf(), parsed.header, cipher)
    }

    private class StreamHeader(val parameters: KdfParameters, val salt: ByteArray, val header: ByteArray)

    private fun readStreamHeader(input: InputStream): StreamHeader {
        val fixed = input.readExactlyOrDamaged(FIXED_HEADER)
        val buffer = ByteBuffer.wrap(fixed)
        val magic = ByteArray(MAGIC.size)
        buffer.get(magic)
        if (!magic.contentEquals(MAGIC)) throw BackupDamagedException()
        val version = buffer.get().toInt() and 0xFF
        if (version != STREAM_VERSION) throw BackupUnsupportedVersionException()
        val kdf = buffer.get().toInt() and 0xFF
        if (kdf != KDF_ARGON2ID) throw BackupUnsupportedVersionException()
        val memory = buffer.int
        val iterations = buffer.int
        val parallelism = buffer.int
        val saltLength = buffer.get().toInt() and 0xFF
        if (saltLength !in SALT_LENGTH..MAX_SALT_LENGTH) throw BackupDamagedException()
        val parameters = try {
            KdfParameters(memory, iterations, parallelism)
        } catch (_: IllegalArgumentException) {
            throw BackupDamagedException()
        }
        val salt = input.readExactlyOrDamaged(saltLength)
        return StreamHeader(parameters, salt, fixed + salt)
    }

    private fun header(parameters: KdfParameters, salt: ByteArray, version: Int = VERSION): ByteArray =
        ByteBuffer.allocate(FIXED_HEADER + salt.size)
            .put(MAGIC)
            .put(version.toByte())
            .put(KDF_ARGON2ID.toByte())
            .putInt(parameters.memoryKiB)
            .putInt(parameters.iterations)
            .putInt(parameters.parallelism)
            .put(salt.size.toByte())
            .put(salt)
            .array()

    companion object {
        val MAGIC = byteArrayOf('S'.code.toByte(), 'V'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
        const val VERSION = 1

        /** The streamed layout that can carry photos and videos. See [BackupStreamWriter]. */
        const val STREAM_VERSION = 2
        const val KDF_ARGON2ID = 1
        const val SALT_LENGTH = 16
        const val MAX_SALT_LENGTH = 32
        const val MAX_BYTES = 64 * 1024 * 1024
        private const val FIXED_HEADER = 4 + 1 + 1 + 4 + 4 + 4 + 1
    }
}
