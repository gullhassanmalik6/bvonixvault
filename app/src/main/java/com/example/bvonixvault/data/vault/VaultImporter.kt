package com.example.bvonixvault.data.vault

import android.net.Uri
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.domain.model.VaultDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface ImportOutcome {
    data class Added(val document: VaultDocument) : ImportOutcome

    /** Over the size limit, or too big for the phone's memory to encrypt in one piece. */
    data object TooLarge : ImportOutcome

    data object Failed : ImportOutcome
}

/**
 * Reads a picked file, makes a preview if it is a photo or video, and stores it encrypted.
 * One place for every way a file can enter the vault, so each gets the same checks.
 */
class VaultImporter @Inject constructor(
    private val reader: DocumentImporter,
    private val thumbnailer: MediaThumbnailer,
    private val repository: VaultRepository,
) {
    suspend fun import(uri: Uri, recordId: String? = null): ImportOutcome = withContext(Dispatchers.IO) {
        try {
            val loaded = reader.read(uri) ?: return@withContext ImportOutcome.TooLarge
            try {
                val thumbnail = try {
                    thumbnailer.create(loaded.mimeType, loaded.bytes)
                } catch (_: Exception) {
                    // A preview is a convenience. A file Android can't decode is still worth keeping.
                    null
                } catch (_: OutOfMemoryError) {
                    null
                }
                val document = repository.addDocument(
                    name = loaded.name,
                    mimeType = loaded.mimeType,
                    bytes = loaded.bytes,
                    recordId = recordId,
                    thumbnail = thumbnail?.jpeg,
                    durationMs = thumbnail?.durationMs ?: 0L,
                )
                ImportOutcome.Added(document)
            } finally {
                loaded.bytes.wipe()
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: OutOfMemoryError) {
            ImportOutcome.TooLarge
        } catch (_: Exception) {
            ImportOutcome.Failed
        }
    }
}
