package com.example.bvonixvault.data

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.KdfParameters
import com.example.bvonixvault.data.vault.BackupCodec
import com.example.bvonixvault.data.vault.BackupDamagedException
import com.example.bvonixvault.data.vault.BackupUnsupportedVersionException
import com.example.bvonixvault.data.vault.EncryptedDocumentStore
import com.example.bvonixvault.data.vault.EncryptedVaultFile
import com.example.bvonixvault.data.vault.ExportFormat
import com.example.bvonixvault.data.vault.ReadableExport
import com.example.bvonixvault.data.vault.VaultDataCorruptException
import com.example.bvonixvault.data.vault.VaultSnapshotCodec
import com.example.bvonixvault.domain.model.BackupEntry
import com.example.bvonixvault.domain.model.DefaultCategories
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.domain.model.VaultField
import com.example.bvonixvault.domain.model.VaultRecord
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.domain.policy.MasterPasswordPolicy
import com.example.bvonixvault.domain.repository.InvalidCredentialException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

private val sample = VaultSnapshot(
    categories = DefaultCategories.all,
    records = listOf(
        VaultRecord(
            id = "r1",
            categoryId = DefaultCategoryIds.PASSWORDS,
            title = "Example login",
            fields = listOf(
                VaultField("f1", "Username", FieldType.Text, "someone@example.com"),
                VaultField("f2", "Password", FieldType.Password, "p\u00e4ss, \"quoted\"\nline"),
            ),
            pinned = true,
            createdAt = 1_000L,
            updatedAt = 2_000L,
        ),
    ),
    documents = listOf(
        VaultDocument("d1", "scan.pdf", "application/pdf", 1234L, "a".repeat(32), 3_000L, "r1"),
    ),
    backups = listOf(BackupEntry("b1", 4_000L, "Chosen", "x.svbackup", 99L, true)),
)

class DefaultCategoriesTest {
    @Test
    fun idsAreUnique_andPhotosAndVideosIsIncluded() {
        val ids = DefaultCategories.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(DefaultCategoryIds.MEDIA in ids)
    }

    @Test
    fun photosAndVideos_hasFieldsForDateLocationPeopleAndNotes() {
        val media = DefaultCategories.all.first { it.id == DefaultCategoryIds.MEDIA }
        assertEquals("Photos & Videos", media.name)
        assertEquals(
            listOf("Date taken", "Location", "People or album", "Notes"),
            media.templates.map { it.label },
        )
        assertEquals(FieldType.Date, media.templates.first().type)
    }

    @Test
    fun photosAndVideos_sitsRightAfterDocuments() {
        val ordered = DefaultCategories.all.sortedBy { it.sortOrder }.map { it.id }
        assertEquals(
            ordered.indexOf(DefaultCategoryIds.DOCUMENTS) + 1,
            ordered.indexOf(DefaultCategoryIds.MEDIA),
        )
    }
}

class VaultSnapshotCodecTest {
    @Test
    fun roundTrip_keepsEverything() {
        val decoded = VaultSnapshotCodec.decode(VaultSnapshotCodec.encode(sample))
        assertEquals(sample, decoded)
    }

    @Test
    fun photoAndVideoDetails_surviveARoundTrip() {
        val withMedia = sample.copy(
            documents = sample.documents + listOf(
                VaultDocument("p1", "IMG_1.jpg", "image/jpeg", 2_000L, "b".repeat(32), 5_000L, null, "c".repeat(32), 0L),
                VaultDocument("v1", "clip.mp4", "video/mp4", 9_000L, "d".repeat(32), 6_000L, null, null, 83_500L),
            ),
        )
        val decoded = VaultSnapshotCodec.decode(VaultSnapshotCodec.encode(withMedia))
        assertEquals(withMedia.documents, decoded.documents)
        assertTrue(decoded.documents.first { it.id == "p1" }.isImage)
        assertTrue(decoded.documents.first { it.id == "v1" }.isVideo)
    }

    @Test
    fun version1Data_stillOpens() {
        val oneFile = sample.copy(
            documents = listOf(VaultDocument("d1", "scan.pdf", "application/pdf", 1234L, "a".repeat(32), 3_000L, "r1")),
        )
        val v2 = VaultSnapshotCodec.encode(oneFile, includeBackups = false)
        // Version 1 had no thumbnail flag (1 byte) or length (8 bytes) after the file's record link.
        // They sit just before the final backup count (4 bytes).
        val v1 = v2.copyOfRange(0, v2.size - 4 - 9) + v2.copyOfRange(v2.size - 4, v2.size)
        v1[3] = 1
        assertEquals(oneFile.documents, VaultSnapshotCodec.decode(v1).documents)
    }

    @Test
    fun withoutDocumentsAndBackups_theyAreLeftOut() {
        val decoded = VaultSnapshotCodec.decode(
            VaultSnapshotCodec.encode(sample, includeDocuments = false, includeBackups = false),
        )
        assertEquals(sample.records, decoded.records)
        assertEquals(sample.categories, decoded.categories)
        assertTrue(decoded.documents.isEmpty())
        assertTrue(decoded.backups.isEmpty())
    }

    @Test
    fun garbage_isRejectedWithoutCrashing() {
        try {
            VaultSnapshotCodec.decode(ByteArray(64) { 0x7F })
            fail("Expected a corrupt-data error")
        } catch (_: VaultDataCorruptException) {
            // expected
        }
    }

    @Test
    fun truncated_isRejected() {
        val bytes = VaultSnapshotCodec.encode(sample)
        try {
            VaultSnapshotCodec.decode(bytes.copyOf(bytes.size / 2))
            fail("Expected a corrupt-data error")
        } catch (_: VaultDataCorruptException) {
            // expected
        }
    }
}

class EncryptedStoresTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val cipher = AesGcmCipher()
    private val key = ByteArray(32) { (it * 3).toByte() }

    @Test
    fun vaultFile_roundTrips_andIsNotReadableAsPlainText() {
        val file = File(folder.root, "vault.svdb")
        val store = EncryptedVaultFile(file, cipher)
        assertFalse(store.exists())
        store.write(key, sample)
        assertTrue(store.exists())
        assertEquals(sample, store.read(key))
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("Example login"))
    }

    @Test
    fun vaultFile_withTheWrongKey_isRejected() {
        val store = EncryptedVaultFile(File(folder.root, "vault.svdb"), cipher)
        store.write(key, sample)
        try {
            store.read(ByteArray(32) { 9 })
            fail("Expected a corrupt-data error")
        } catch (_: VaultDataCorruptException) {
            // expected
        }
    }

    @Test
    fun vaultFile_withAFlippedByte_isRejected() {
        val file = File(folder.root, "vault.svdb")
        val store = EncryptedVaultFile(file, cipher)
        store.write(key, sample)
        val bytes = file.readBytes()
        bytes[bytes.size - 5] = (bytes[bytes.size - 5].toInt() xor 0x01).toByte()
        file.writeBytes(bytes)
        try {
            store.read(key)
            fail("Expected a corrupt-data error")
        } catch (_: VaultDataCorruptException) {
            // expected
        }
    }

    @Test
    fun vaultFile_overwrite_keepsOnlyTheLatest() {
        val store = EncryptedVaultFile(File(folder.root, "vault.svdb"), cipher)
        store.write(key, sample)
        val next = sample.copy(records = emptyList())
        store.write(key, next)
        assertEquals(next, store.read(key))
        assertEquals(listOf("vault.svdb"), folder.root.list()!!.toList())
    }

    @Test
    fun documents_roundTrip_andRenamedFilesDoNotOpen() {
        val directory = File(folder.root, "documents")
        val store = EncryptedDocumentStore(directory, cipher)
        val content = ByteArray(5000) { (it % 251).toByte() }
        val name = store.write(key, content)
        assertEquals(32, name.length)
        assertArrayEquals(content, store.read(key, name))
        assertTrue(store.totalBytes() > content.size)

        val other = "b".repeat(32)
        File(directory, "$name.bin").copyTo(File(directory, "$other.bin"))
        try {
            store.read(key, other)
            fail("A file under another name must not open")
        } catch (_: VaultDataCorruptException) {
            // expected
        }

        store.delete(name)
        store.deleteAll()
        assertEquals(0L, store.totalBytes())
    }

    @Test
    fun documentStore_refusesPathLikeNames() {
        val store = EncryptedDocumentStore(File(folder.root, "documents"), cipher)
        try {
            store.read(key, "../vault")
            fail("Expected a rejected name")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}

class BackupCodecTest {
    private val codec = BackupCodec(AesGcmCipher(), Argon2idDeriver())
    private val fast = KdfParameters(memoryKiB = 256, iterations = 2, parallelism = 1)
    private val passphrase = "a long backup passphrase".toCharArray()

    @Test
    fun roundTrip_keepsCategoriesAndRecords_butNotDocuments() {
        val bytes = codec.create(sample, passphrase.copyOf(), fast)
        val opened = codec.open(bytes, passphrase.copyOf())
        assertEquals(sample.categories, opened.categories)
        assertEquals(sample.records, opened.records)
        assertTrue(opened.documents.isEmpty())
        assertTrue(opened.backups.isEmpty())
    }

    @Test
    fun wrongPassphrase_isRejected() {
        val bytes = codec.create(sample, passphrase.copyOf(), fast)
        try {
            codec.open(bytes, "another passphrase!".toCharArray())
            fail("Expected an invalid-credential error")
        } catch (_: InvalidCredentialException) {
            // expected
        }
    }

    @Test
    fun alteredCiphertext_isRejected() {
        val bytes = codec.create(sample, passphrase.copyOf(), fast)
        bytes[bytes.size - 3] = (bytes[bytes.size - 3].toInt() xor 0x40).toByte()
        try {
            codec.open(bytes, passphrase.copyOf())
            fail("Expected a rejection")
        } catch (_: InvalidCredentialException) {
            // GCM cannot tell a changed file from a wrong passphrase.
        }
    }

    @Test
    fun alteredHeader_isRejected() {
        val bytes = codec.create(sample, passphrase.copyOf(), fast)
        // Flip a salt byte. The header is authenticated, so this must not decrypt.
        val saltStart = 4 + 1 + 1 + 4 + 4 + 4 + 1
        bytes[saltStart] = (bytes[saltStart].toInt() xor 0x01).toByte()
        try {
            codec.open(bytes, passphrase.copyOf())
            fail("Expected a rejection")
        } catch (_: InvalidCredentialException) {
            // expected
        }
    }

    @Test
    fun notABackup_isReportedAsDamaged() {
        try {
            codec.open(ByteArray(200) { 1 }, passphrase.copyOf())
            fail("Expected a damaged-file error")
        } catch (_: BackupDamagedException) {
            // expected
        }
        try {
            codec.open(ByteArray(3), passphrase.copyOf())
            fail("Expected a damaged-file error")
        } catch (_: BackupDamagedException) {
            // expected
        }
    }

    @Test
    fun newerVersion_isReportedAsUnsupported() {
        val bytes = codec.create(sample, passphrase.copyOf(), fast)
        bytes[4] = 2
        try {
            codec.open(bytes, passphrase.copyOf())
            fail("Expected an unsupported-version error")
        } catch (_: BackupUnsupportedVersionException) {
            // expected
        }
    }

    @Test
    fun twoBackupsOfTheSameData_differ() {
        val first = codec.create(sample, passphrase.copyOf(), fast)
        val second = codec.create(sample, passphrase.copyOf(), fast)
        assertFalse(first.contentEquals(second))
    }
}

class ReadableExportTest {
    private val ids = setOf(DefaultCategoryIds.PASSWORDS)

    @Test
    fun csv_escapesQuotesAndOnlyIncludesChosenCategories() {
        val csv = ReadableExport.build(sample, ExportFormat.Csv, ids, 0L)
        assertTrue(csv.startsWith("Category,Title,Field,Value"))
        assertTrue(csv.contains("\"Example login\""))
        assertTrue(csv.contains("\"\"quoted\"\""))
        val none = ReadableExport.build(sample, ExportFormat.Csv, setOf(DefaultCategoryIds.PERSONAL), 0L)
        assertFalse(none.contains("Example login"))
    }

    @Test
    fun text_listsRecords() {
        val text = ReadableExport.build(sample, ExportFormat.Text, ids, 0L)
        assertTrue(text.contains("== Passwords & Accounts =="))
        assertTrue(text.contains("Username: someone@example.com"))
    }

    @Test
    fun photosAndVideos_areListedByNameWithTheirDetails() {
        val withMedia = sample.copy(
            records = sample.records + VaultRecord(
                id = "m1",
                categoryId = DefaultCategoryIds.MEDIA,
                title = "Beach",
                fields = listOf(VaultField("lf", "Location", FieldType.Text, "Lisbon")),
                pinned = false,
                createdAt = 1L,
                updatedAt = 1L,
            ),
            documents = listOf(
                VaultDocument("p1", "IMG_1.jpg", "image/jpeg", 2_000L, "b".repeat(32), 5_000L, "m1"),
                VaultDocument("v1", "clip.mp4", "video/mp4", 9_000L, "d".repeat(32), 6_000L, null),
                VaultDocument("d1", "scan.pdf", "application/pdf", 1234L, "a".repeat(32), 3_000L, null),
            ),
        )
        val csv = ReadableExport.build(withMedia, ExportFormat.Csv, setOf(DefaultCategoryIds.MEDIA), 0L)
        assertTrue(csv.contains("\"IMG_1.jpg\""))
        assertTrue(csv.contains("\"Lisbon\""))
        assertTrue(csv.contains("\"clip.mp4\""))
        assertTrue(csv.contains("\"Video\""))
        assertFalse(csv.contains("scan.pdf"))
        // The details record is folded into its photo, not listed twice.
        assertFalse(csv.contains("\"Beach\""))
    }
}

class PasswordChecksTest {
    private val policy = MasterPasswordPolicy()

    @Test
    fun emptyPassword_passesNothing() {
        val checks = policy.checks(CharArray(0))
        assertFalse(checks.longEnough)
        assertFalse(checks.mixedCharacters)
        assertFalse(checks.notCommon)
    }

    @Test
    fun longMixedPassword_passesEverything() {
        val checks = policy.checks("Correct-horse-battery".toCharArray())
        assertTrue(checks.longEnough)
        assertTrue(checks.mixedCharacters)
        assertTrue(checks.notCommon)
    }

    @Test
    fun repeatedCharacter_isFlaggedAsCommon() {
        val checks = policy.checks("aaaaaaaaaaaaaaaa".toCharArray())
        assertTrue(checks.longEnough)
        assertFalse(checks.mixedCharacters)
        assertFalse(checks.notCommon)
    }
}
