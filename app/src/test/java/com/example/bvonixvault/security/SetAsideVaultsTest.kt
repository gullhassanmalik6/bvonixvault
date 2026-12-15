package com.example.bvonixvault.security

import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.KdfParameters
import com.example.bvonixvault.data.local.FileVaultKeyRepository
import com.example.bvonixvault.data.local.SetAsideVaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SetAsideVaultsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val parameters = KdfParameters(memoryKiB = 128, iterations = 2, parallelism = 1)
    private val cipher = AesGcmCipher()
    private val deriver = Argon2idDeriver()
    private var now = 1_000_000L

    private lateinit var keyDir: File
    private lateinit var dataDir: File
    private lateinit var vaults: SetAsideVaults

    @Before
    fun setUp() {
        keyDir = File(folder.root, "vault-key")
        dataDir = File(folder.root, "vault-data")
        vaults = SetAsideVaults(keyDir, dataDir, File(folder.root, "set-aside"), cipher, deriver, parameters) { now }
    }

    private fun live() = FileVaultKeyRepository(File(keyDir, "vault-key.bin"), cipher, deriver, parameters)

    private fun createLive(password: String, marker: String): ByteArray {
        val key = live().create(password.toCharArray())
        File(dataDir, "documents").mkdirs()
        File(dataDir, "documents/$marker").writeText(marker)
        return key
    }

    @Test
    fun settingAside_keepsEverythingAndLeavesNoLiveVault() {
        createLive("first password here", "one")
        assertTrue(vaults.setAside())
        assertFalse(live().exists())
        assertFalse(dataDir.exists())
        assertEquals(1, vaults.count())
        assertEquals("one", File(folder.root, "set-aside/slot-1/vault-data/documents/one").readText())
    }

    @Test
    fun settingAside_withNoVault_doesNothing() {
        assertFalse(vaults.setAside())
        assertEquals(0, vaults.count())
    }

    @Test
    fun theOldPassword_stillFindsTheSetAsideVault_andOnlyThatPassword() {
        val original = createLive("first password here", "one")
        vaults.setAside()
        val match = vaults.find("first password here".toCharArray())
        assertNotNull(match)
        assertTrue(original.contentEquals(match!!.key))
        assertNull(vaults.find("some other password".toCharArray()))
    }

    @Test
    fun makingASetAsideVaultLive_swapsAndLosesNothing() {
        createLive("first password here", "one")
        vaults.setAside()
        createLive("second password here", "two")

        val match = vaults.find("first password here".toCharArray())!!
        assertTrue(vaults.makeLive(match.slot))

        // The first vault is live again with its own data...
        live().unlock("first password here".toCharArray())
        assertEquals("one", File(dataDir, "documents/one").readText())
        // ...and the second is the one set aside.
        assertEquals(1, vaults.count())
        assertNotNull(vaults.find("second password here".toCharArray()))
    }

    @Test
    fun makingASetAsideVaultLive_whenNothingIsLive_justMovesItBack() {
        createLive("first password here", "one")
        vaults.setAside()
        val match = vaults.find("first password here".toCharArray())!!
        assertTrue(vaults.makeLive(match.slot))
        assertTrue(live().exists())
        assertEquals(0, vaults.count())
    }

    @Test
    fun deleting_isRefusedUntilAWeekHasPassed() {
        createLive("first password here", "one")
        vaults.setAside()
        val slot = vaults.list().single().slot
        assertFalse(vaults.delete(slot))
        assertEquals(1, vaults.count())
        now += SetAsideVaults.DELETE_AFTER_MILLIS
        assertTrue(vaults.delete(slot))
        assertEquals(0, vaults.count())
    }

    @Test
    fun theNumberOfSetAsideVaults_isLimited() {
        repeat(SetAsideVaults.MAX_SLOTS) { index ->
            createLive("password number $index", "m$index")
            assertTrue(vaults.setAside())
        }
        createLive("one password too many", "last")
        assertFalse(vaults.setAside())
        assertTrue(live().exists())
        assertEquals(SetAsideVaults.MAX_SLOTS, vaults.count())
    }
}
