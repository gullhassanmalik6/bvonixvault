package com.example.bvonixvault.ui.vault

import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.data.vault.BytesMediaDataSource
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.EmptyState
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.VaultToast
import com.example.bvonixvault.ui.components.VaultTopBar
import com.example.bvonixvault.ui.components.formatDateTime
import com.example.bvonixvault.ui.components.formatSize

/**
 * Full-screen viewer for the photos and videos in the vault. Swipe sideways to move between
 * them. Files are decrypted into memory only while they are on screen, never to disk.
 */
@Composable
fun MediaViewerScreen(
    documentId: String,
    onBack: () -> Unit,
    onEditDetails: (recordId: String?, documentId: String) -> Unit,
    viewModel: VaultDataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snapshot = state.readySnapshot()
    if (snapshot == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            VaultTopBar(title = "Photos & Videos", onBack = onBack)
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                VaultDataBoundary(state = state, onRetry = viewModel::retryLoad) {}
            }
        }
        return
    }
    val media = remember(snapshot) { snapshot.documents.filter { it.isMedia }.sortedByDescending { it.addedAt } }
    if (media.isEmpty()) {
        Column(modifier = Modifier.fillMaxSize()) {
            VaultTopBar(title = "Photos & Videos", onBack = onBack)
            EmptyState(
                icon = VaultIcons.Info,
                title = "This item no longer exists",
                body = "It may have been deleted.",
                actionLabel = "Go back",
                onAction = onBack,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = media.indexOfFirst { it.id == documentId }.coerceAtLeast(0),
        pageCount = { media.size },
    )
    val current = media[pagerState.currentPage.coerceIn(0, media.lastIndex)]
    val record = current.recordId?.let { id -> snapshot.records.firstOrNull { it.id == id } }

    var toast by remember { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<VaultDocument?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val document = exporting
        exporting = null
        if (uri != null && document != null) viewModel.exportDocument(document, uri) { toast = it }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            VaultTopBar(
                title = current.name,
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            exporting = current
                            viewModel.expectExternalScreen()
                            exporter.launch(current.name)
                        },
                    ) { VaultIcon(VaultIcons.Download, contentDescription = "Save a readable copy") }
                    IconButton(onClick = { confirmDelete = true }) {
                        VaultIcon(VaultIcons.Trash, contentDescription = "Delete")
                    }
                },
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                key = { media[it.coerceIn(0, media.lastIndex)].id },
            ) { page ->
                val document = media[page.coerceIn(0, media.lastIndex)]
                MediaPage(
                    document = document,
                    isCurrent = page == pagerState.currentPage,
                    viewModel = viewModel,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "${pagerState.currentPage + 1} of ${media.size} \u00b7 ${formatSize(current.sizeBytes)} \u00b7 " +
                        "added ${formatDateTime(current.addedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                record?.fields?.filter { it.value.isNotBlank() }?.forEach { field ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            field.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(0.4f),
                        )
                        Text(
                            if (field.type == FieldType.Password) "\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022" else field.value,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(0.6f),
                        )
                    }
                }
                VaultSecondaryButton(
                    text = if (record == null) "Add details" else "Edit details",
                    icon = VaultIcons.Edit,
                    onClick = { onEditDetails(record?.id, current.id) },
                )
            }
        }
        VaultToast(
            message = toast,
            onDismiss = { toast = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        )
    }

    if (confirmDelete) {
        VaultDialog(
            title = "Delete this ${if (current.isVideo) "video" else "photo"}?",
            onDismiss = { confirmDelete = false },
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                viewModel.deleteDocument(current.id)
            },
        ) {
            DialogText(
                "\u201c${current.name}\u201d will be removed from the vault and can't be recovered from here. " +
                    "A copy in your phone's gallery is not affected.",
            )
        }
    }
}

@Composable
private fun MediaPage(
    document: VaultDocument,
    isCurrent: Boolean,
    viewModel: VaultDataViewModel,
) {
    val preview by produceState<DocumentPreview?>(null, document.id) { value = viewModel.loadPreview(document) }
    var playing by remember(document.id) { mutableStateOf(false) }
    var playbackFailed by remember(document.id) { mutableStateOf(false) }
    LaunchedEffect(isCurrent) { if (!isCurrent) playing = false }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = preview
        when {
            document.isVideo && playing -> InlineVideoPlayer(
                document = document,
                viewModel = viewModel,
                onStop = { playing = false },
                onFailed = {
                    playing = false
                    playbackFailed = true
                },
            )
            loaded?.image != null -> Image(
                bitmap = loaded.image,
                contentDescription = if (document.isVideo) "First frame of ${document.name}" else document.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            loaded == null -> Text("Decrypting\u2026", color = Color.White)
            !loaded.verified -> Text("This file can't be shown. It may be damaged.", color = Color.White)
            else -> VaultIcon(
                if (document.isVideo) VaultIcons.Video else VaultIcons.Image,
                tint = Color.White,
                size = 56.dp,
            )
        }
        if (document.isVideo && !playing && loaded?.verified == true) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClickLabel = "Play video") {
                        playbackFailed = false
                        playing = true
                    },
                contentAlignment = Alignment.Center,
            ) {
                VaultIcon(VaultIcons.Play, contentDescription = "Play video", tint = Color.White, size = 36.dp)
            }
        }
        if (playbackFailed) {
            Text(
                "This video can't be played here. Save a copy to watch it in another app.",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
        }
    }
}

/**
 * Holds one decrypted video and the player reading from it. The bytes are wiped as soon as the
 * player is released, so a video is never left in memory after it stops.
 */
private class VideoSession {
    private var bytes: ByteArray? = null
    private var holder: SurfaceHolder? = null
    private var player: MediaPlayer? = null
    private var closed = false

    var onSize: (Int, Int) -> Unit = { _, _ -> }
    var onDone: () -> Unit = {}
    var onError: () -> Unit = {}

    fun accept(decrypted: ByteArray) {
        if (closed) {
            decrypted.wipe()
            return
        }
        bytes = decrypted
        startIfReady()
    }

    fun surfaceReady(surface: SurfaceHolder) {
        holder = surface
        startIfReady()
    }

    private fun startIfReady() {
        val data = bytes ?: return
        val surface = holder ?: return
        if (player != null || closed) return
        val created = MediaPlayer()
        try {
            created.setDataSource(BytesMediaDataSource(data))
            created.setDisplay(surface)
            created.setOnVideoSizeChangedListener { _, width, height ->
                if (width > 0 && height > 0) onSize(width, height)
            }
            created.setOnPreparedListener { it.start() }
            created.setOnCompletionListener { onDone() }
            created.setOnErrorListener { _, _, _ ->
                onError()
                true
            }
            created.prepareAsync()
            player = created
        } catch (_: Exception) {
            created.release()
            onError()
        }
    }

    fun togglePause() {
        val active = player ?: return
        try {
            if (active.isPlaying) active.pause() else active.start()
        } catch (_: IllegalStateException) {
            // Not prepared yet, so there is nothing to pause.
        }
    }

    fun release() {
        closed = true
        holder = null
        player?.release()
        player = null
        bytes?.wipe()
        bytes = null
    }
}

@Composable
private fun InlineVideoPlayer(
    document: VaultDocument,
    viewModel: VaultDataViewModel,
    onStop: () -> Unit,
    onFailed: () -> Unit,
) {
    val stop by rememberUpdatedState(onStop)
    val failed by rememberUpdatedState(onFailed)
    var aspect by remember(document.id) { mutableFloatStateOf(16f / 9f) }
    val session = remember(document.id) { VideoSession() }
    session.onSize = { width, height -> aspect = width / height.toFloat() }
    session.onDone = { stop() }
    session.onError = { failed() }

    DisposableEffect(session) { onDispose { session.release() } }
    LaunchedEffect(session) {
        val bytes = viewModel.readBytes(document)
        if (bytes == null) failed() else session.accept(bytes)
    }

    AndroidView(
        factory = { context ->
            SurfaceView(context).apply {
                holder.addCallback(
                    object : SurfaceHolder.Callback {
                        override fun surfaceCreated(surface: SurfaceHolder) = session.surfaceReady(surface)

                        override fun surfaceChanged(surface: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

                        override fun surfaceDestroyed(surface: SurfaceHolder) {
                            session.release()
                            stop()
                        }
                    },
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clickable(onClickLabel = "Pause or resume") { session.togglePause() },
    )
}
