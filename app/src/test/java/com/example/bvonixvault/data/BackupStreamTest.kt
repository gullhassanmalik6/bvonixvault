package com.example.bvonixvault.data

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.KdfParameters
import com.example.bvonixvault.data.vault.BackupChunkKind
import com.example.bvonixvault.data.vault.BackupCodec
import com.example.bvonixvault.data.vault.BackupDamagedException
import com.example.bvonixvault.data.vault.BackupUnsupportedVersionException
import com.example.bvonixvault.data.vault.VaultSnapshotCodec
import com.example.bvonixvault.domain.model.DefaultCategories
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BackupStreamTest {
    private val codec = BackupCodec(AesGcmCipher(), Argon2idDeriver())
    private val fast = KdfParameters(memoryKiB = 256, iterations = 2, parallelism = 1)
    private val passphrase = "a long backup passphrase".toCharArray()

    private val photo = ByteArray(3_000) { (it % 251).toByte() }
    private val video = ByteArray(5_000) { (it % 241).toByte() }
    private val thumbnail = ByteArray(200) { (it % 13).toByte() }

    private val snapshot = VaultSnapshot(
        categories = DefaultCategories.all,
        records = emptyList(),
        backups = emptyList(),
        documents = listOf(
            VaultDocument("p1", "IMG_1.jpg", "image/jpeg", photo.size.toLong(), "a".repeat(32), 1_000L, null, "b".repeat(32), 0L),
            VaultDocument("v1", "clip.mp4", "video/mp4", video.size.toLong(), "c".repeat(32), 2_000L, null, null, 61_000L),
        ),
    )

    private fun write(): ByteArray {
        val out = ByteArrayOutputStream()
        codec.startStream(out, passphrase.copyOf(), fast).use { writer ->
            writer.addSnapshot(snapshot)
            writer.add(BackupChunkKind.FILE, photo)
            writer.add(BackupChunkKind.THUMBNAIL, thumbnail)
            writer.add(BackupChunkKind.FILE, video)
            writer.add(BackupChunkKind.THUMBNAIL, ByteArray(0))
            writer.finish()
        }
        return out.toByteArray()
    }

    private fun readAll(bytes: ByteArray, pass: CharArray = passphrase.copyOf()) =
        codec.openStream(ByteArrayInputStream(bytes), pass).use { reader ->
            buildList {
                while (true) add(reader.next() ?: break)
            }
        }

    @Test
    fun roundTrip_returnsEveryFileInOrder() {
        val chunks = readAll(write())
        assertEquals(
            listOf(
                BackupChunkKind.SNAPSHOT,
                BackupChunkKind.FILE,
                BackupChunkKind.THUMBNAIL,
                BackupChunkKind.FILE,
                BackupChunkKind.THUMBNAIL,
            ),
            chunks.map { it.kind },
        )
        assertEquals(snapshot.documents, VaultSnapshotCodec.decode(chunks[0].bytes).documents)
        assertArrayEquals(photo, chunks[1].bytes)
        assertArrayEquals(thumbnail, chunks[2].bytes)
        assertArrayEquals(video, chunks[3].bytes)
        assertEquals(0, chunks[4].bytes.size)
    }

    @Test
    fun wrongPassphrase_isRejected() {
        try {
            readAll(write(), "another passphrase!".toCharArray())
            fail("Expected an invalid-credential error")
        } catch (_: InvalidCredentialException) {
            // expected
        }
    }

    @Test
    fun savedKey_opensTheSameBackupAgain() {
        val bytes = write()
        val key = codec.openStream(ByteArrayInputStream(bytes), passphrase.copyOf()).use { it.keyCopy() }
        val again = codec.openStreamWithKey(ByteArrayInputStream(bytes), key).use { reader ->
            buildList { while (true) add(reader.next() ?: break) }
        }
        assertEquals(5, again.size)
        assertArrayEquals(video, again[3].bytes)
    }

    @Test
    fun aBackupCutShort_isDamagedNotQuietlyShorter() {
        val bytes = write()
        // Dropping the end marker, and also stopping inside a chunk.
        for (cut in listOf(60, 400, 2_000)) {
            try {
                readAll(bytes.copyOf(bytes.size - cut))
                fail("Expected the cut-short backup to be rejected")
            } catch (_: BackupDamagedException) {
                // expected
            }
        }
    }

    @Test
    fun aChangedByteInsideAFile_isDamaged() {
        val bytes = write()
        bytes[bytes.size - 400] = (bytes[bytes.size - 400].toInt() xor 0x20).toByte()
        try {
            readAll(bytes)
            fail("Expected a changed file to be rejected")
        } catch (_: BackupDamagedException) {
            // expected
        }
    }

    @Test
    fun aBackupWithoutPhotosAndVideos_stillUsesTheOlderFormat() {
        val plain = codec.create(snapshot, passphrase.copyOf(), fast)
        assertEquals(BackupCodec.VERSION, plain[BackupCodec.MAGIC.size].toInt())
        assertTrue(codec.open(plain, passphrase.copyOf()).documents.isEmpty())
    }

    @Test
    fun theOlderReader_saysVersion2IsNotSomethingItKnows() {
        try {
            codec.open(write(), passphrase.copyOf())
            fail("Expected an unsupported-version error")
        } catch (_: BackupUnsupportedVersionException) {
            // expected
        }
    }
}
