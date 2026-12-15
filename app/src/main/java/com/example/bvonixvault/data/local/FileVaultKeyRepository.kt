package com.example.bvonixvault.data.local

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.CryptoAuthenticationException
import com.example.bvonixvault.core.security.EncryptedPayload
import com.example.bvonixvault.core.security.KdfParameters
import com.example.bvonixvault.core.security.SecureBytes
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import com.example.bvonixvault.domain.repository.VaultAlreadyExistsException
import com.example.bvonixvault.domain.repository.VaultKeyDamagedException
import com.example.bvonixvault.domain.repository.VaultKeyRepository
import com.example.bvonixvault.domain.repository.VaultNotFoundException
import java.io.File
import java.nio.ByteBuffer

/**
 * Stores the random database key wrapped by a key derived from the master
 * password. The Android Keystore key is not in this file, so the file can
 * be unwrapped on another device with the same password and parameters.
 *
 * File layout, version 1:
 * magic "SVLT" | version | kdf id | memory KiB | iterations | parallelism |
 * salt length | salt | nonce | ciphertext+tag
 *
 * Everything before the nonce is AES-GCM associated data.
 */
class FileVaultKeyRepository(
    private val keyFile: File,
    private val cipher: AesGcmCipher,
    private val deriver: Argon2idDeriver,
    private val parameters: KdfParameters,
) : VaultKeyRepository {
    override fun exists(): Boolean = keyFile.isFile && keyFile.length() > 0L

    override fun create(password: CharArray): ByteArray {
        val salt = SecureBytes.next(SALT_LENGTH)
        var masterKey: ByteArray? = null
        val databaseKey = SecureBytes.next(AesGcmCipher.KEY_SIZE_BYTES)
        try {
            if (keyFile.isFile && keyFile.length() > 0L) throw VaultAlreadyExistsException()
            masterKey = deriver.derive(password, salt, parameters)
            val associated = header(parameters, salt)
            val payload = cipher.encrypt(masterKey, databaseKey, associated)
            val encoded = encode(associated, payload)
            try {
                writeAtomically(encoded)
            } finally {
                encoded.wipe()
            }
            return databaseKey.copyOf()
        } catch (exception: VaultAlreadyExistsException) {
            databaseKey.wipe()
            throw exception
        } catch (exception: Exception) {
            databaseKey.wipe()
            throw exception
        } finally {
            password.wipe()
            salt.wipe()
            masterKey?.wipe()
            databaseKey.wipe()
        }
    }

    override fun unlock(password: CharArray): ByteArray = unwrap(keyFile, password)

    override fun hasRecovery(): Boolean = recoveryFile.isFile && recoveryFile.length() > 0L

    override fun setRecovery(databaseKey: ByteArray, code: CharArray) =
        wrap(recoveryFile, code, databaseKey)

    override fun unlockWithRecovery(code: CharArray): ByteArray = unwrap(recoveryFile, code)

    override fun replacePassword(databaseKey: ByteArray, newPassword: CharArray) =
        wrap(keyFile, newPassword, databaseKey)

    private val recoveryFile: File
        get() = File(keyFile.parentFile, RECOVERY_NAME)

    /** Wraps [databaseKey] under a key derived from [secret], replacing [target] atomically. Wipes [secret]. */
    private fun wrap(target: File, secret: CharArray, databaseKey: ByteArray) {
        val salt = SecureBytes.next(SALT_LENGTH)
        var masterKey: ByteArray? = null
        try {
            masterKey = deriver.derive(secret, salt, parameters)
            val associated = header(parameters, salt)
            val payload = cipher.encrypt(masterKey, databaseKey, associated)
            val encoded = encode(associated, payload)
            try {
                writeAtomically(encoded, target, overwrite = true)
            } finally {
                encoded.wipe()
            }
        } finally {
            secret.wipe()
            salt.wipe()
            masterKey?.wipe()
        }
    }

    private fun unwrap(file: File, password: CharArray): ByteArray {
        var masterKey: ByteArray? = null
        try {
            if (!file.isFile) throw VaultNotFoundException()
            val encoded = readBounded(file)
            val parsed = try {
                parse(encoded)
            } finally {
                encoded.wipe()
            }
            masterKey = deriver.derive(password, parsed.salt, parsed.parameters)
            return cipher.decrypt(masterKey, parsed.payload, parsed.associatedData)
        } catch (_: CryptoAuthenticationException) {
            throw InvalidCredentialException()
        } catch (exception: VaultNotFoundException) {
            throw exception
        } catch (_: VaultKeyDamagedException) {
            throw VaultKeyDamagedException()
        } finally {
            password.wipe()
            masterKey?.wipe()
        }
    }

    override fun destroy() {
        keyFile.delete()
        recoveryFile.delete()
        keyFile.parentFile?.let {
            File(it, keyFile.name + ".tmp").delete()
            File(it, RECOVERY_NAME + ".tmp").delete()
        }
    }

    private fun writeAtomically(encoded: ByteArray, target: File = keyFile, overwrite: Boolean = false) {
        val parent = target.parentFile ?: throw VaultKeyDamagedException()
        if (!parent.exists() && !parent.mkdirs()) {
            throw VaultKeyDamagedException()
        }
        val temporary = File(parent, target.name + ".tmp")
        try {
            temporary.outputStream().use { stream ->
                stream.write(encoded)
                stream.fd.sync()
            }
            if (overwrite) {
                try {
                    java.nio.file.Files.move(
                        temporary.toPath(), target.toPath(),
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    )
                } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                    java.nio.file.Files.move(
                        temporary.toPath(), target.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    )
                }
                return
            }
            if (target.isFile && target.length() > 0L) throw VaultAlreadyExistsException()
            if (target.exists() && !target.delete()) throw VaultKeyDamagedException()
            if (!temporary.renameTo(target)) throw VaultKeyDamagedException()
        } catch (exception: VaultAlreadyExistsException) {
            throw exception
        } catch (_: VaultKeyDamagedException) {
            throw VaultKeyDamagedException()
        } catch (_: Exception) {
            throw VaultKeyDamagedException()
        } finally {
            if (temporary.exists()) {
                temporary.delete()
            }
        }
    }

    private fun readBounded(file: File): ByteArray {
        val length = file.length()
        if (length <= 0L || length > MAX_FILE_BYTES) throw VaultKeyDamagedException()
        val bytes = file.readBytes()
        if (bytes.size > MAX_FILE_BYTES) {
            bytes.wipe()
            throw VaultKeyDamagedException()
        }
        return bytes
    }

    private fun header(parameters: KdfParameters, salt: ByteArray): ByteArray {
        val buffer = ByteBuffer.allocate(HEADER_WITHOUT_SALT + salt.size)
        buffer.put(MAGIC)
        buffer.put(VERSION.toByte())
        buffer.put(KDF_ARGON2ID.toByte())
        buffer.putInt(parameters.memoryKiB)
        buffer.putInt(parameters.iterations)
        buffer.putInt(parameters.parallelism)
        buffer.put(salt.size.toByte())
        buffer.put(salt)
        return buffer.array()
    }

    private fun encode(associated: ByteArray, payload: EncryptedPayload): ByteArray {
        val buffer = ByteBuffer.allocate(associated.size + payload.nonce.size + payload.ciphertext.size)
        buffer.put(associated)
        buffer.put(payload.nonce)
        buffer.put(payload.ciphertext)
        return buffer.array()
    }

    private fun parse(encoded: ByteArray): ParsedKeyFile {
        if (encoded.size < HEADER_WITHOUT_SALT + SALT_LENGTH + AesGcmCipher.NONCE_SIZE_BYTES + AesGcmCipher.TAG_SIZE_BYTES) {
            throw VaultKeyDamagedException()
        }
        val buffer = ByteBuffer.wrap(encoded)
        val magic = ByteArray(MAGIC.size)
        buffer.get(magic)
        if (!magic.contentEquals(MAGIC)) throw VaultKeyDamagedException()
        val version = buffer.get().toInt() and 0xFF
        if (version != VERSION) throw VaultKeyDamagedException()
        val kdf = buffer.get().toInt() and 0xFF
        if (kdf != KDF_ARGON2ID) throw VaultKeyDamagedException()
        val memoryKiB = buffer.int
        val iterations = buffer.int
        val parallelism = buffer.int
        val saltLength = buffer.get().toInt() and 0xFF
        if (saltLength !in SALT_LENGTH..MAX_SALT_LENGTH) throw VaultKeyDamagedException()
        if (buffer.remaining() < saltLength + AesGcmCipher.NONCE_SIZE_BYTES + AesGcmCipher.TAG_SIZE_BYTES) {
            throw VaultKeyDamagedException()
        }
        val salt = ByteArray(saltLength)
        buffer.get(salt)
        val parameters = try {
            KdfParameters(memoryKiB, iterations, parallelism)
        } catch (_: IllegalArgumentException) {
            throw VaultKeyDamagedException()
        }
        val associatedLength = buffer.position()
        val associated = encoded.copyOfRange(0, associatedLength)
        val nonce = ByteArray(AesGcmCipher.NONCE_SIZE_BYTES)
        buffer.get(nonce)
        val ciphertext = ByteArray(buffer.remaining())
        buffer.get(ciphertext)
        if (ciphertext.size != AesGcmCipher.KEY_SIZE_BYTES + AesGcmCipher.TAG_SIZE_BYTES) {
            throw VaultKeyDamagedException()
        }
        return ParsedKeyFile(
            parameters = parameters,
            salt = salt,
            associatedData = associated,
            payload = EncryptedPayload(nonce, ciphertext),
        )
    }

    private data class ParsedKeyFile(
        val parameters: KdfParameters,
        val salt: ByteArray,
        val associatedData: ByteArray,
        val payload: EncryptedPayload,
    )

    companion object {
        val MAGIC: ByteArray = byteArrayOf('S'.code.toByte(), 'V'.code.toByte(), 'L'.code.toByte(), 'T'.code.toByte())
        const val VERSION = 1
        const val KDF_ARGON2ID = 1
        const val SALT_LENGTH = 16
        const val MAX_SALT_LENGTH = 32
        const val MAX_FILE_BYTES = 4096
        const val RECOVERY_NAME = "recovery-key.bin"
        private const val HEADER_WITHOUT_SALT = 4 + 1 + 1 + 4 + 4 + 4 + 1
    }
}
