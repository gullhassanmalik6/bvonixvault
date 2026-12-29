package com.example.bvonixvault.data.drive

import android.content.Context
import android.util.Base64
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.bvonixvault.SecureVaultApplication
import com.example.bvonixvault.core.security.*
import com.example.bvonixvault.data.vault.*
import com.example.bvonixvault.domain.model.*
import com.example.bvonixvault.domain.session.VaultSession
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

data class BackupOptions(
    val ready: Boolean = false,
    val automatic: Boolean = false,
    val excluded: Set<String> = emptySet(),
    val status: String = "",
    val verifiedAt: Long = 0,
    val covered: Set<String> = emptySet(),
)

private fun ByteArray.b64() = Base64.encodeToString(this, Base64.NO_WRAP)
private fun String.bytes64() = Base64.decode(this, Base64.NO_WRAP)
private fun String.accountTag() = MessageDigest.getInstance("SHA-256").digest(toByteArray()).b64()
private fun JSONObject.ids(key: String): Set<String> {
    val items = optJSONArray(key) ?: return emptySet()
    return (0 until items.length()).mapTo(mutableSetOf()) { items.getString(it) }
}

internal fun VaultSnapshot.itemVersions() = buildSet {
    records.forEach { add("r:${it.id}:${it.updatedAt}") }
    documents.forEach { add("f:${it.id}:${it.storageName}:${it.recordId}") }
}

/** Prepare only during an unlocked session. WorkManager gets an opaque job ID, never a secret.
 * The encrypted settings move with a set-aside vault. The worker needs only sealed archive bytes. */
@Singleton
class AutoBackup @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val session: VaultSession,
    private val repository: VaultRepository,
    private val archive: DriveArchive,
    private val cipher: AesGcmCipher,
    private val drive: DriveBackupClient,
) {
    private val dir = File(context.noBackupFilesDir, "vault-data/drive")
    private val config = File(dir, "settings")
    private val aad = "bvonix-drive-settings-v1".toByteArray()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val revision = MutableStateFlow(0)
    private val state = MutableStateFlow(BackupOptions())
    val options = state.asStateFlow()
    private val work get() = WorkManager.getInstance(context)

    private fun read(): JSONObject {
        if (!config.exists()) return JSONObject()
        val data = config.readBytes()
        val n = AesGcmCipher.NONCE_SIZE_BYTES
        val plain = session.withKey {
            cipher.decrypt(it, EncryptedPayload(data.copyOf(n), data.copyOfRange(n, data.size)), aad)
        } ?: throw VaultLockedException()
        return try { JSONObject(plain.toString(Charsets.UTF_8)) } finally { plain.wipe() }
    }

    private fun save(json: JSONObject) {
        val bytes = json.toString().toByteArray()
        try {
            val sealed = session.withKey { cipher.encrypt(it, bytes, aad) } ?: throw VaultLockedException()
            writeAtomically(config, sealed.nonce + sealed.ciphertext)
        } finally { bytes.wipe() }
    }

    private fun invalidate(json: JSONObject) {
        val id = json.optString("job")
        if (id.isNotBlank()) {
            work.cancelUniqueWork("drive-$id")
            File(dir, "$id.queue").delete()
            File(dir, "$id.receipt").delete()
        }
        json.remove("job")
        json.remove("pending")
        json.remove("pendingItems")
    }

    private suspend fun configure(change: (JSONObject) -> Unit) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val json = read()
            invalidate(json)
            change(json)
            save(json)
            state.update { it.copy(excluded = json.ids("excluded"), automatic = json.has("credential")) }
            revision.update { it + 1 }
        }
    }

    suspend fun enable(token: String, credential: ByteArray) {
        val account = drive.accountId(token).accountTag()
        configure {
            it.put("account", account).put("credential", credential.b64())
            it.remove("snapshot")
            it.remove("remoteIds")
            it.remove("covered")
            it.remove("verifiedAt")
        }
    }

    suspend fun disable() = configure {
        it.remove("credential")
        it.remove("account")
    }

    suspend fun toggle(key: String) = configure {
        val excluded = it.ids("excluded").toMutableSet()
        if (!excluded.add(key)) excluded.remove(key)
        it.put("excluded", JSONArray(excluded.toList()))
    }

    suspend fun retry() = configure { it.remove("snapshot") }

    suspend fun forget(id: String) = configure {
        if (it.optString("last") == id) {
            it.remove("snapshot")
            it.remove("verifiedAt")
            it.remove("covered")
        }
    }

    fun start() {
        scope.launch {
            combine(repository.state, revision) { data, version -> (data as? VaultDataState.Ready)?.snapshot to version }
                .collectLatest { (full, version) ->
                    if (full == null) {
                        state.value = BackupOptions()
                        return@collectLatest
                    }
                    try {
                        val json = mutex.withLock {
                            val current = read()
                            // Files from an interrupted staging operation are ciphertext only.
                            val pending = current.optString("job")
                            dir.listFiles()?.filter { file ->
                                file.name.endsWith(".tmp") || (file.extension in setOf("queue", "receipt") &&
                                    file.nameWithoutExtension != pending)
                            }?.forEach { it.delete() }
                            current
                        }
                        val enabled = json.has("credential")
                        val excluded = json.ids("excluded")
                        state.value = BackupOptions(true, enabled, excluded,
                            if (enabled) "Checking for changes…" else "Automatic backup is off",
                            json.optLong("verifiedAt"), json.ids("covered"))
                        if (!enabled) return@collectLatest
                        if (!json.has("job")) delay(3000)
                        prepare(full.forDrive(excluded), json, version)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: OutOfMemoryError) {
                        state.update { it.copy(status = "Not enough memory. Exclude large files and retry.") }
                    } catch (_: Exception) {
                        state.update { it.copy(status = "Could not prepare backup. Check storage and retry.") }
                    }
                }
        }
    }

    private suspend fun prepare(snapshot: VaultSnapshot, json: JSONObject, version: Int) {
        val encoded = VaultSnapshotCodec.encode(snapshot)
        val stamp = try { MessageDigest.getInstance("SHA-256").digest(encoded).b64() }
            finally { encoded.wipe() }
        val old = json.optString("job")
        if (old.isNotBlank() && File(dir, "$old.receipt").exists()) {
            mutex.withLock {
                if (version != revision.value) return
                val receipt = JSONObject(File(dir, "$old.receipt").readText())
                val remote = receipt.getString("id")
                json.put("snapshot", json.getString("pending")).put("covered", json.getJSONArray("pendingItems"))
                    .put("verifiedAt", receipt.getLong("time")).put("last", remote)
                json.put("remoteIds", JSONArray((listOf(remote) + json.ids("remoteIds")).distinct().take(2)))
                json.remove("job")
                json.remove("pending")
                json.remove("pendingItems")
                save(json)
                File(dir, "$old.receipt").delete()
                File(dir, "$old.queue").delete()
                revision.update { it + 1 }
                repository.recordBackup(BackupEntry(remote, receipt.getLong("time"), "Automatic Drive",
                    receipt.getString("name"), receipt.getLong("size"), true))
            }
            return
        }
        if (version != revision.value) return
        if (stamp == json.optString("snapshot")) {
            if (old.isNotBlank()) configure { }
            state.update { it.copy(status = "Selected items verified on Drive") }
            return
        }
        if (old.isNotBlank() && stamp == json.optString("pending") && File(dir, "$old.queue").isFile) {
            enqueue(old, json)
            return
        }
        state.update { it.copy(status = "Preparing encrypted backup…") }
        val id = UUID.randomUUID().toString()
        val temp = File(dir, "$id.tmp")
        val key = json.getString("credential").bytes64()
        try {
            archive.prepare(temp, snapshot, key)
            currentCoroutineContext().ensureActive()
            mutex.withLock {
                if (version != revision.value || !session.isUnlocked.value) return
                invalidate(json)
                check(temp.renameTo(File(dir, "$id.queue")))
                json.put("pending", stamp).put("job", id).put("pendingItems", JSONArray(snapshot.itemVersions().toList()))
                save(json)
                enqueue(id, json)
            }
        } finally {
            key.wipe()
            temp.delete()
        }
    }

    private fun enqueue(id: String, json: JSONObject) {
        val request = OneTimeWorkRequestBuilder<DriveUploadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            .setInputData(workDataOf("id" to id, "account" to json.getString("account"),
                "oldest" to json.ids("remoteIds").elementAtOrNull(1)))
            .build()
        work.enqueueUniqueWork("drive-$id", ExistingWorkPolicy.KEEP, request)
        state.update { it.copy(status = "Queued for an unmetered connection") }
    }

    suspend fun upload(worker: DriveUploadWorker): Boolean = withContext(Dispatchers.IO) {
        val id = requireNotNull(worker.inputData.getString("id"))
        val file = File(dir, "$id.queue")
        val receipt = File(dir, "$id.receipt")
        fun active() = !worker.isStopped && file.isFile && !receipt.exists()
        if (!active()) return@withContext true
        val token = (drive.authorize() as? DriveAuthResult.Ready)?.accessToken
        if (token == null || drive.accountId(token).accountTag() != worker.inputData.getString("account")) {
            state.update { it.copy(status = "Reconnect the original Google account and retry.") }
            return@withContext false
        }
        state.update { it.copy(status = "Uploading encrypted backup…") }
        val remote = drive.upload(token, "Auto-$id.svbackup", file, ::active)
        mutex.withLock {
            if (!active()) return@withContext true
            val result = JSONObject().put("id", remote.id).put("time", System.currentTimeMillis())
                .put("name", remote.name).put("size", remote.sizeBytes)
            writeAtomically(receipt, result.toString().toByteArray())
            revision.update { it + 1 }
        }
        // Rotate only automatic backups from this opt-in, after a verified replacement.
        worker.inputData.getString("oldest")?.let { runCatching { drive.delete(token, it) } }
        true
    }

    fun reportFailure() {
        state.update { it.copy(status = "Upload interrupted. Check Drive space and connection, then retry.") }
    }
}

class DriveUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val auto = (applicationContext as SecureVaultApplication).automatic
        return try {
            if (auto.upload(this)) Result.success() else Result.failure()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            auto.reportFailure()
            if (runAttemptCount < 4) Result.retry() else Result.failure()
        }
    }
}
