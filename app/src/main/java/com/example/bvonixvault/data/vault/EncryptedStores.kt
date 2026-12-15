package com.example.bvonixvault.data.vault

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.CryptoAuthenticationException
import com.example.bvonixvault.core.security.EncryptedPayload
import com.example.bvonixvault.core.security.SecureBytes
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.domain.model.VaultSnapshot
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The vault's records, categories, and metadata as one AES-256-GCM file.
 *
 * Layout: magic "SVDB" | version | nonce | ciphertext+tag. Magic and
 * version are authenticated as associated data. A write goes to a temporary
 * file, is synced, then replaces the old file. A failed write leaves the
 * previous file untouched.
 */
class EncryptedVaultFile(
    private val file: File,
    private val cipher: AesGcmCipher,
) {
    fun exists(): Boolean = file.isFile && file.length() > 0L

    fun sizeBytes(): Long = if (file.isFile) file.length() else 0L

    fun read(key: ByteArray): VaultSnapshot {
        val length = file.length()
        if (length < HEADER_SIZE + AesGcmCipher.NONCE_SIZE_BYTES + AesGcmCipher.TAG_SIZE_BYTES || length > MAX_BYTES) {
            throw VaultDataCorruptException()
        }
        val bytes = file.readBytes()
        var plaintext: ByteArray? = null
        try {
            val buffer = ByteBuffer.wrap(bytes)
            val magic = ByteArray(MAGIC.size)
            buffer.get(magic)
            if (!magic.contentEquals(MAGIC)) throw VaultDataCorruptException()
            val version = buffer.get().toInt() and 0xFF
            if (version != VERSION) throw VaultDataCorruptException("Unsupported data version")
            val nonce = ByteArray(AesGcmCipher.NONCE_SIZE_BYTES)
            buffer.get(nonce)
            val ciphertext = ByteArray(buffer.remaining())
            buffer.get(ciphertext)
            plaintext = try {
                cipher.decrypt(key, EncryptedPayload(nonce, ciphertext), associatedData())
            } catch (_: CryptoAuthenticationException) {
                throw VaultDataCorruptException()
            }
            return VaultSnapshotCodec.decode(plaintext)
        } finally {
            plaintext?.wipe()
            bytes.wipe()
        }
    }

    fun write(key: ByteArray, snapshot: VaultSnapshot) {
        val plaintext = VaultSnapshotCodec.encode(snapshot)
        try {
            val payload = cipher.encrypt(key, plaintext, associatedData())
            val encoded = ByteBuffer.allocate(HEADER_SIZE + payload.nonce.size + payload.ciphertext.size)
                .put(MAGIC)
                .put(VERSION.toByte())
                .put(payload.nonce)
                .put(payload.ciphertext)
                .array()
            writeAtomically(file, encoded)
        } finally {
            plaintext.wipe()
        }
    }

    fun delete() {
        file.delete()
    }

    private fun associatedData(): ByteArray = MAGIC + byteArrayOf(VERSION.toByte())

    private companion object {
        val MAGIC = byteArrayOf('S'.code.toByte(), 'V'.code.toByte(), 'D'.code.toByte(), 'B'.code.toByte())
        const val VERSION = 1
        const val HEADER_SIZE = 5
        const val MAX_BYTES = 128L * 1024 * 1024
    }
}

/**
 * Each document is its own AES-256-GCM file with a random name. The name is
 * authenticated as associated data, so a file copied under another name
 * does not open.
 */
class EncryptedDocumentStore(
    private val directory: File,
    private val cipher: AesGcmCipher,
) {
    fun write(key: ByteArray, bytes: ByteArray): String {
        val name = SecureBytes.next(16).joinToString("") { "%02x".format(it) }
        val payload = cipher.encrypt(key, bytes, name.encodeToByteArray())
        val encoded = ByteBuffer.allocate(payload.nonce.size + payload.ciphertext.size)
            .put(payload.nonce)
            .put(payload.ciphertext)
            .array()
        writeAtomically(fileFor(name), encoded)
        return name
    }

    fun read(key: ByteArray, name: String): ByteArray {
        val file = fileFor(name)
        if (!file.isFile) throw VaultDataCorruptException("Document file is missing")
        val bytes = file.readBytes()
        if (bytes.size < AesGcmCipher.NONCE_SIZE_BYTES + AesGcmCipher.TAG_SIZE_BYTES) {
            throw VaultDataCorruptException()
        }
        val nonce = bytes.copyOfRange(0, AesGcmCipher.NONCE_SIZE_BYTES)
        val ciphertext = bytes.copyOfRange(AesGcmCipher.NONCE_SIZE_BYTES, bytes.size)
        return try {
            cipher.decrypt(key, EncryptedPayload(nonce, ciphertext), name.encodeToByteArray())
        } catch (_: CryptoAuthenticationException) {
            throw VaultDataCorruptException()
        }
    }

    fun delete(name: String) {
        fileFor(name).delete()
    }

    fun deleteAll() {
        directory.listFiles()?.forEach { it.delete() }
    }

    fun totalBytes(): Long = directory.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    private fun fileFor(name: String): File {
        require(name.length == 32 && name.all { it in '0'..'9' || it in 'a'..'f' }) {
            "Unexpected document storage name"
        }
        return File(directory, "$name.bin")
    }
}

internal fun writeAtomically(target: File, bytes: ByteArray) {
    val parent = target.parentFile ?: throw java.io.IOException("No parent directory")
    if (!parent.exists() && !parent.mkdirs()) throw java.io.IOException("Could not create directory")
    val temporary = File(parent, target.name + ".tmp")
    try {
        temporary.outputStream().use { stream ->
            stream.write(bytes)
            stream.fd.sync()
        }
        Files.move(
            temporary.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    } finally {
        if (temporary.exists()) temporary.delete()
    }
}
