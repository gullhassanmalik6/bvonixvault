package com.example.bvonixvault.data.vault

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.CryptoAuthenticationException
import com.example.bvonixvault.core.security.EncryptedPayload
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/**
 * Backup format version 2, which can carry photos and videos.
 *
 * The header is the same as version 1 (and is associated data for every chunk). After it come
 * chunks, each written as: kind (1 byte) | length (4 bytes) | nonce | ciphertext+tag.
 * A chunk's associated data is the header, its kind and its position, so chunks can't be
 * reordered, dropped or swapped without failing authentication.
 *
 * The first chunk is the snapshot: categories, records and the photo and video entries.
 * Then, for each entry in order, one FILE chunk and one THUMBNAIL chunk. An empty FILE chunk means
 * the file couldn't be read when the backup was made. An empty THUMBNAIL chunk means none.
 * The last chunk is END. A file without it was cut short and is rejected.
 *
 * Each chunk is encrypted on its own, so a backup of many large files never needs them all in memory.
 */
object BackupChunkKind {
    const val SNAPSHOT = 1
    const val FILE = 2
    const val THUMBNAIL = 3
    const val END = 255
}

class BackupChunk(val kind: Int, val bytes: ByteArray)

private const val MAX_CHUNK_BYTES = DocumentImporter.MAX_BYTES + 1024 * 1024

private fun chunkAssociatedData(header: ByteArray, kind: Int, index: Long): ByteArray =
    ByteBuffer.allocate(header.size + 1 + 8)
        .put(header)
        .put(kind.toByte())
        .putLong(index)
        .array()

internal fun InputStream.readExactlyOrDamaged(count: Int): ByteArray {
    val out = ByteArray(count)
    var read = 0
    while (read < count) {
        val n = read(out, read, count - read)
        if (n < 0) throw BackupDamagedException()
        read += n
    }
    return out
}

class BackupStreamWriter internal constructor(
    private val out: OutputStream,
    private val key: ByteArray,
    private val header: ByteArray,
    private val cipher: AesGcmCipher,
) : AutoCloseable {
    private var index = 0L
    private var finished = false

    fun addSnapshot(snapshot: VaultSnapshot) {
        val plaintext = VaultSnapshotCodec.encode(snapshot, includeDocuments = true, includeBackups = false)
        try {
            add(BackupChunkKind.SNAPSHOT, plaintext)
        } finally {
            plaintext.wipe()
        }
    }

    fun add(kind: Int, bytes: ByteArray) {
        check(!finished) { "The backup is already finished" }
        write(kind, bytes)
    }

    /** Writes the end marker. A backup without it is treated as cut short. */
    fun finish() {
        write(BackupChunkKind.END, ByteArray(0))
        finished = true
        out.flush()
    }

    private fun write(kind: Int, bytes: ByteArray) {
        val payload = cipher.encrypt(key, bytes, chunkAssociatedData(header, kind, index))
        out.write(kind)
        out.write(ByteBuffer.allocate(4).putInt(payload.ciphertext.size).array())
        out.write(payload.nonce)
        out.write(payload.ciphertext)
        index++
    }

    override fun close() {
        key.wipe()
    }
}

class BackupStreamReader internal constructor(
    private val input: InputStream,
    private val key: ByteArray,
    private val header: ByteArray,
    private val cipher: AesGcmCipher,
) : AutoCloseable {
    private var index = 0L
    private var done = false

    /** A copy of the key, so the same backup can be read again without asking for the passphrase. */
    fun keyCopy(): ByteArray = key.copyOf()

    /**
     * The next chunk, or null after the end marker. Throws [InvalidCredentialException] if the very
     * first chunk doesn't open (wrong passphrase, or the file was altered) and [BackupDamagedException]
     * for anything wrong after that, including a file that stops early.
     */
    fun next(): BackupChunk? {
        if (done) return null
        val kind = input.read()
        if (kind < 0) throw BackupDamagedException()
        val length = ByteBuffer.wrap(input.readExactlyOrDamaged(4)).int
        if (length < AesGcmCipher.TAG_SIZE_BYTES || length > MAX_CHUNK_BYTES + AesGcmCipher.TAG_SIZE_BYTES) {
            throw if (index == 0L) InvalidCredentialException() else BackupDamagedException()
        }
        val nonce = input.readExactlyOrDamaged(AesGcmCipher.NONCE_SIZE_BYTES)
        val ciphertext = input.readExactlyOrDamaged(length)
        val plaintext = try {
            cipher.decrypt(key, EncryptedPayload(nonce, ciphertext), chunkAssociatedData(header, kind, index))
        } catch (_: CryptoAuthenticationException) {
            throw if (index == 0L) InvalidCredentialException() else BackupDamagedException()
        }
        index++
        if (kind == BackupChunkKind.END) {
            if (plaintext.isNotEmpty() || input.read() >= 0) throw BackupDamagedException()
            done = true
            return null
        }
        return BackupChunk(kind, plaintext)
    }

    override fun close() {
        key.wipe()
    }
}
