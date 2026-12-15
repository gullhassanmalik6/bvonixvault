package com.example.bvonixvault.ui.vault

import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.data.vault.DocumentImporter
import com.example.bvonixvault.data.vault.ImportOutcome
import com.example.bvonixvault.data.vault.MediaThumbnailer
import com.example.bvonixvault.data.vault.VaultImporter
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.ui.gate.AutoLockGuard
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Gallery originals of files that were just stored in the vault. */
class OriginalsOffer(val uris: List<Uri>)

/** How far a multi-file import has got. */
data class ImportProgress(val done: Int, val total: Int)

/**
 * The photo and video library: imports what the user picked in the gallery, hands out
 * thumbnails, and deletes. Thumbnails are decrypted into memory only and dropped when
 * the vault locks or this screen closes.
 */
@HiltViewModel
class MediaViewModel @Inject constructor(
    private val repository: VaultRepository,
    private val importer: VaultImporter,
    private val thumbnailer: MediaThumbnailer,
    private val guard: AutoLockGuard,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {
    val state: StateFlow<VaultDataState> = repository.state

    private val _progress = MutableStateFlow<ImportProgress?>(null)
    val progress: StateFlow<ImportProgress?> = _progress.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _offer = MutableStateFlow<OriginalsOffer?>(null)

    /** Set after an import when the originals in the gallery can be removed with the user's say-so. */
    val offer: StateFlow<OriginalsOffer?> = _offer.asStateFlow()

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    init {
        viewModelScope.launch {
            repository.state.collect { if (it !is VaultDataState.Ready) cache.evictAll() }
        }
    }

    fun expectExternalScreen() = guard.expectExternalScreen()

    fun clearMessage() {
        _message.value = null
    }

    fun retryLoad() {
        viewModelScope.launch { repository.reload() }
    }

    /** Encrypts every picked file into the vault, one at a time so memory use stays low. */
    fun importMedia(uris: List<Uri>) {
        if (uris.isEmpty() || _progress.value != null) return
        viewModelScope.launch {
            val stored = mutableListOf<Uri>()
            var tooLarge = 0
            var failed = 0
            try {
                uris.forEachIndexed { index, uri ->
                    _progress.value = ImportProgress(done = index, total = uris.size)
                    when (importer.import(uri)) {
                        is ImportOutcome.Added -> stored += uri
                        ImportOutcome.TooLarge -> tooLarge++
                        ImportOutcome.Failed -> failed++
                    }
                }
            } finally {
                _progress.value = null
            }
            // Only files that are safely in the vault are ever offered for removal from the gallery.
            val canOffer = stored.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            if (canOffer) _offer.value = OriginalsOffer(stored.toList())
            _message.value = summary(stored.size, tooLarge, failed, originalsHandledNext = canOffer)
        }
    }

    fun dismissOffer() {
        _offer.value = null
    }

    /**
     * Asks Android to delete the originals of what was just imported. Android always shows its own
     * confirmation, so nothing leaves the gallery unless the user agrees. Returns null if the
     * request can't be made, and says why.
     */
    fun deleteRequest(): IntentSender? {
        val pending = _offer.value ?: return null
        _offer.value = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val mediaUris = pending.uris.mapNotNull { uri ->
            try {
                when {
                    uri.authority == MediaStore.AUTHORITY -> uri
                    DocumentsContract.isDocumentUri(context, uri) -> MediaStore.getMediaUri(context, uri)
                    else -> null
                }
            } catch (_: Exception) {
                null
            }
        }
        if (mediaUris.isEmpty()) {
            _message.value = "Android wouldn't let this app remove those originals. Delete them in your gallery app, or next time use Add photos or Add videos instead of the Photo Picker option, which needs gallery access."
            return null
        }
        return try {
            MediaStore.createDeleteRequest(context.contentResolver, mediaUris).intentSender
        } catch (_: Exception) {
            _message.value = "Android wouldn't let this app remove those originals. Delete them in your gallery app, or next time use Add photos or Add videos instead of the Photo Picker option, which needs gallery access."
            null
        }
    }

    fun onDeleteResult(removed: Boolean) {
        _message.value = if (removed) {
            "The originals were removed from your gallery."
        } else {
            "The originals were kept in your gallery."
        }
    }

    private fun summary(added: Int, tooLarge: Int, failed: Int, originalsHandledNext: Boolean): String {
        val limit = DocumentImporter.MAX_BYTES / (1024 * 1024)
        val parts = mutableListOf<String>()
        if (added > 0) {
            parts += if (originalsHandledNext) {
                "Added ${countLabel(added, "item")} to the vault."
            } else {
                "Added ${countLabel(added, "item")} to the vault. The originals are still in your gallery. " +
                    "Delete them there if you don't want copies outside the vault."
            }
        }
        if (tooLarge > 0) {
            parts += "${countLabel(tooLarge, "file")} skipped: over $limit MB, or too big for your phone's memory."
        }
        if (failed > 0) parts += "${countLabel(failed, "file")} could not be added."
        return parts.joinToString(" ")
    }

    fun delete(ids: Set<String>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.deleteDocuments(ids)
                ids.forEach { cache.remove(it) }
            } catch (_: Exception) {
                // The grid re-reads the vault, so anything not removed stays listed.
            }
            onDone()
        }
    }

    /** A small image for the grid, or null if there is none to show. */
    suspend fun thumbnail(document: VaultDocument): ImageBitmap? {
        cache.get(document.id)?.let { return it.asImageBitmap() }
        val bitmap = withContext(Dispatchers.IO) { load(document) } ?: return null
        cache.put(document.id, bitmap)
        return bitmap.asImageBitmap()
    }

    private suspend fun load(document: VaultDocument): Bitmap? = try {
        val stored = repository.readThumbnail(document)
        if (stored != null) {
            try {
                BitmapFactory.decodeByteArray(stored, 0, stored.size)
            } finally {
                stored.wipe()
            }
        } else {
            fromOriginal(document)
        }
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }

    /** Items added before previews were stored: make one from the file, for this session only. */
    private suspend fun fromOriginal(document: VaultDocument): Bitmap? {
        val bytes = repository.readDocument(document)
        return try {
            val jpeg = thumbnailer.create(document.mimeType, bytes)?.jpeg ?: return null
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        } finally {
            bytes.wipe()
        }
    }

    private companion object {
        const val CACHE_BYTES = 24 * 1024 * 1024
    }
}
