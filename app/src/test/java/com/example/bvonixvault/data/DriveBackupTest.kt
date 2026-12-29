package com.example.bvonixvault.data

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.KdfParameters
import com.example.bvonixvault.data.drive.forDrive
import com.example.bvonixvault.data.drive.itemVersions
import com.example.bvonixvault.data.vault.*
import com.example.bvonixvault.domain.model.*
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class DriveBackupTest {
    private val codec = BackupCodec(AesGcmCipher(), Argon2idDeriver())
    private val pass = "backup test fixture only".toCharArray()
    private val fast = KdfParameters(memoryKiB = 256, iterations = 2, parallelism = 1)
    private val record = VaultRecord("1", DefaultCategoryIds.OTHER, "Paper", emptyList(), false, 1, 2)
    private val pdf = VaultDocument("1", "paper.pdf", "application/pdf", 3, "a".repeat(32), 3, "1")
    private val snapshot = VaultSnapshot(DefaultCategories.all, listOf(record), listOf(pdf),
        listOf(BackupEntry("old", 4, "Drive", "old", 0, true)))

    @Test fun recordAndFileWithSameIdHaveIndependentControls() {
        val filesOnly = snapshot.forDrive(setOf("r:1"))
        assertTrue(filesOnly.records.isEmpty())
        assertNull(filesOnly.documents.single().recordId)
        assertTrue(filesOnly.backups.isEmpty())
        assertTrue(snapshot.forDrive(setOf("f:1")).documents.isEmpty())
        assertEquals(record, snapshot.forDrive(setOf("f:1")).records.single())
        assertEquals("1", snapshot.forDrive(emptySet()).documents.single().recordId)
    }

    @Test fun editsInvalidateItemStatus() {
        val changed = snapshot.copy(records = listOf(record.copy(updatedAt = 3)))
        assertNotEquals(snapshot.itemVersions(), changed.itemVersions())
        assertEquals(snapshot.itemVersions(), snapshot.copy(backups = emptyList()).itemVersions())
    }

    private fun create(key: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        codec.scheduledWriter(out, key).use {
            it.addSnapshot(snapshot.forDrive(emptySet()))
            it.add(BackupChunkKind.FILE, byteArrayOf(1, 2, 3))
            it.add(BackupChunkKind.THUMBNAIL, byteArrayOf())
            it.finish()
        }
        return out.toByteArray()
    }

    @Test fun scheduledCopiesRestoreUsingOnlyTheOriginalPassword() {
        val key = codec.scheduleCredential(pass, fast)
        val first = create(key)
        val second = create(key)
        assertFalse(first.contentEquals(second))
        for (bytes in listOf(first, second)) {
            codec.openStream(bytes.inputStream(), pass).use {
                assertEquals(snapshot.forDrive(emptySet()), VaultSnapshotCodec.decode(it.next()!!.bytes))
                assertArrayEquals(byteArrayOf(1, 2, 3), it.next()!!.bytes)
                assertEquals(BackupChunkKind.THUMBNAIL, it.next()!!.kind)
                assertNull(it.next())
            }
        }
    }

    @Test(expected = InvalidCredentialException::class)
    fun wrongPassphraseCannotRestore() {
        val archive = create(codec.scheduleCredential(pass, fast))
        codec.openStream(archive.inputStream(), "different passphrase".toCharArray()).use { it.next() }
    }

    @Test(expected = BackupDamagedException::class)
    fun truncatedAutomaticCopyCannotVerify() {
        val key = codec.scheduleCredential(pass, fast)
        val archive = create(key)
        codec.scheduledReader(archive.copyOf(archive.size - 1).inputStream(), key).use {
            while (it.next() != null) Unit
        }
    }
}
