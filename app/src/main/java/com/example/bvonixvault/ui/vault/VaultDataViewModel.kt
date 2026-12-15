package com.example.bvonixvault.ui.vault

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.data.preferences.VaultPreferences
import com.example.bvonixvault.data.vault.DocumentImporter
import com.example.bvonixvault.data.vault.ImportOutcome
import com.example.bvonixvault.data.vault.MediaDecoding
import com.example.bvonixvault.data.vault.VaultImporter
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.ui.gate.AutoLockGuard
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Result of opening a stored document: whether it decrypted cleanly, plus an image if it is one,
 * or a still frame and the length if it is a video.
 */
data class DocumentPreview(
    val verified: Boolean,
    val image: ImageBitmap?,
    val videoDurationMs: Long? = null,
)

/**
 * Read access to the open vault plus the actions shared by several screens.
 * Screens derive their own lists from [state]. Every write goes through
 * [VaultRepository], which encrypts before it publishes.
 */
@HiltViewModel
class VaultDataViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: VaultRepository,
    private val importer: VaultImporter,
    preferences: VaultPreferences,
    private val guard: AutoLockGuard,
) : ViewModel() {
    val state: StateFlow<VaultDataState> = repository.state

    val clearClipboard: StateFlow<Boolean> = preferences.clearClipboard.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    fun expectExternalScreen() = guard.expectExternalScreen()

    fun retryLoad() {
        viewModelScope.launch { repository.reload() }
    }

    fun deleteRecord(id: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                // Details written for a photo or video must not take the photo or video with them.
                val isMedia = (repository.state.value as? VaultDataState.Ready)
                    ?.snapshot?.records?.firstOrNull { it.id == id }?.categoryId == DefaultCategoryIds.MEDIA
                repository.deleteRecord(id, keepDocuments = isMedia)
            } catch (_: Exception) {
                // The screen re-reads the vault, so a failed delete simply stays listed.
            }
            onDone()
        }
    }

    fun deleteDocument(id: String, onDone: () -> Unit = {}) = deleteDocuments(setOf(id), onDone)

    fun deleteDocuments(ids: Set<String>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.deleteDocuments(ids)
            } catch (_: Exception) {
                // Same as above: documents that were not removed stay listed.
            }
            onDone()
        }
    }

    /** Reads [uri], encrypts it, and adds it to the vault. [onResult] gets a message for the user. */
    fun importDocument(uri: Uri, recordId: String? = null, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val limit = DocumentImporter.MAX_BYTES / (1024 * 1024)
            val message = when (val outcome = importer.import(uri, recordId)) {
                is ImportOutcome.Added -> "Added ${outcome.document.name}. It is stored encrypted."
                ImportOutcome.TooLarge -> "That file is over $limit MB, or too big for your phone's memory. Nothing was saved."
                ImportOutcome.Failed -> "The file could not be added. Nothing was saved."
            }
            onResult(message)
        }
    }

    /** Decrypts [document] and writes a readable copy to [uri]. */
    fun exportDocument(document: VaultDocument, uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val message = try {
                val bytes = repository.readDocument(document)
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                            ?: throw IllegalStateException("No output stream")
                    }
                } finally {
                    bytes.wipe()
                }
                "Saved a readable copy. It is not encrypted."
            } catch (_: Exception) {
                "The copy could not be saved."
            }
            onResult(message)
        }
    }

    /**
     * Decrypts the document to check it, and decodes it when it is a photo or video.
     * Photos are scaled down so a large one cannot exhaust memory.
     */
    suspend fun loadPreview(document: VaultDocument): DocumentPreview = withContext(Dispatchers.IO) {
        try {
            val bytes = repository.readDocument(document)
            try {
                when {
                    document.isImage -> DocumentPreview(
                        verified = true,
                        image = MediaDecoding.decodeUpright(bytes, PREVIEW_SIDE)?.asImageBitmap(),
                    )
                    document.isVideo -> {
                        val (frame, duration) = MediaDecoding.videoFrame(bytes)
                        DocumentPreview(verified = true, image = frame?.asImageBitmap(), videoDurationMs = duration)
                    }
                    else -> DocumentPreview(verified = true, image = null)
                }
            } finally {
                bytes.wipe()
            }
        } catch (_: OutOfMemoryError) {
            DocumentPreview(verified = false, image = null)
        } catch (_: Exception) {
            DocumentPreview(verified = false, image = null)
        }
    }

    /** Decrypted bytes for a player. The caller wipes them when it is done. Null if unreadable. */
    suspend fun readBytes(document: VaultDocument): ByteArray? = try {
        repository.readDocument(document)
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val PREVIEW_SIDE = 1600
    }
}

/** Convenience for screens that only render when the vault is open. */
fun VaultDataState.readySnapshot() = (this as? VaultDataState.Ready)?.snapshot
