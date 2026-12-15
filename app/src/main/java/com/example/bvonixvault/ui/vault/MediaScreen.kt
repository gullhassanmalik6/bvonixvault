package com.example.bvonixvault.ui.vault

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.ui.components.ChipRow
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.EmptyState
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultFilterChip
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.VaultTextButton
import com.example.bvonixvault.ui.components.VaultToast
import com.example.bvonixvault.ui.components.VaultTopBar
import com.example.bvonixvault.ui.components.formatSize

/** The permission Android needs before an app can list the phone's photos or videos. */
private fun galleryPermission(video: Boolean): String = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
        if (video) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_MEDIA_IMAGES
    else -> Manifest.permission.READ_EXTERNAL_STORAGE
}

private enum class MediaFilter(val label: String) {
    All("All"),
    Photos("Photos"),
    Videos("Videos"),
}

private fun VaultDocument.matches(filter: MediaFilter) = when (filter) {
    MediaFilter.All -> true
    MediaFilter.Photos -> isImage
    MediaFilter.Videos -> isVideo
}

/**
 * The photo and video library. "Add photos" and "Add videos" show the phone's gallery inside the
 * app, where several can be chosen at once. Everything chosen is encrypted straight
 * into the vault, then the app offers to remove the originals from the gallery.
 */
@Composable
fun MediaScreen(
    onBack: () -> Unit,
    onOpenMedia: (String) -> Unit,
    viewModel: MediaViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(MediaFilter.All) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }

    // "Add photos" / "Add videos" show the phone's gallery inside the app. That needs the photo or
    // video permission, and it is what lets Android offer to delete the originals afterwards.
    val context = LocalContext.current
    var picking by rememberSaveable { mutableStateOf<String?>(null) } // "photos", "videos" or null
    var wantedVideo by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) picking = if (wantedVideo) "videos" else "photos" else permissionDenied = true
    }
    val openGallery = { video: Boolean ->
        wantedVideo = video
        val permission = galleryPermission(video)
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            picking = if (video) "videos" else "photos"
        } else {
            viewModel.expectExternalScreen()
            permissionLauncher.launch(permission)
        }
    }
    val addPhotos = { openGallery(false) }
    val addVideos = { openGallery(true) }
    // The Photo Picker is the other way in. It needs no permission, but Android usually won't let
    // the app remove the originals afterwards.
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        viewModel.importMedia(uris)
    }
    val addFromPhotoPicker = {
        viewModel.expectExternalScreen()
        galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }
    val removeOriginals = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onDeleteResult(result.resultCode == Activity.RESULT_OK)
    }
    val offer by viewModel.offer.collectAsStateWithLifecycle()

    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            VaultTopBar(
                title = if (selecting) "${selected.size} selected" else "Photos & Videos",
                onBack = if (selecting) ({ selected = emptySet() }) else onBack,
                actions = {
                    if (selecting) {
                        IconButton(onClick = { confirmDelete = true }) {
                            VaultIcon(VaultIcons.Trash, contentDescription = "Delete selected")
                        }
                    }
                },
            )
            val ready = state.readySnapshot()
            if (ready == null) {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    VaultDataBoundary(state = state, onRetry = viewModel::retryLoad) {}
                }
            } else {
                val all = ready.documents.filter { it.isMedia }.sortedByDescending { it.addedAt }
                if (all.isEmpty()) {
                    EmptyLibrary(
                        busy = progress != null,
                        onAddPhotos = addPhotos,
                        onAddVideos = addVideos,
                        onAddFromFiles = addFromPhotoPicker,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    val shown = all.filter { it.matches(filter) }
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        ChipRow {
                            MediaFilter.entries.forEach { option ->
                                VaultFilterChip(
                                    label = "${option.label} ${all.count { it.matches(option) }}",
                                    selected = filter == option,
                                    onClick = { filter = option },
                                )
                            }
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(104.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                "${countLabel(all.size, "item")} \u00b7 ${formatSize(all.sumOf { it.sizeBytes })} " +
                                    "stored encrypted. Originals stay in your phone's gallery until you delete them there.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        items(shown, key = { it.id }) { document ->
                            MediaCell(
                                document = document,
                                selected = document.id in selected,
                                selecting = selecting,
                                loadThumbnail = { viewModel.thumbnail(document) },
                                onClick = {
                                    if (selecting) {
                                        selected = if (document.id in selected) selected - document.id else selected + document.id
                                    } else {
                                        onOpenMedia(document.id)
                                    }
                                },
                                onLongClick = { selected = selected + document.id },
                            )
                        }
                    }
                    if (shown.isEmpty()) {
                        Text(
                            "Nothing in this filter yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                AddBar(
                    progress = progress,
                    onAddPhotos = addPhotos,
                    onAddVideos = addVideos,
                        onAddFromFiles = addFromPhotoPicker,
                    visible = all.isNotEmpty() && !selecting,
                )
            }
        }
        VaultToast(
            message = message,
            onDismiss = viewModel::clearMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 96.dp),
        )
        picking?.let { kind ->
            GalleryPicker(
                video = kind == "videos",
                onCancel = { picking = null },
                onChosen = { uris ->
                    picking = null
                    viewModel.importMedia(uris)
                },
            )
        }
    }

    if (permissionDenied) {
        VaultDialog(
            title = "Gallery access is off",
            onDismiss = { permissionDenied = false },
            dismissLabel = "Not now",
            confirmLabel = "Use the Photo Picker",
            onConfirm = {
                permissionDenied = false
                addFromPhotoPicker()
            },
        ) {
            DialogText(
                "Without access the app can't show your gallery or offer to remove the originals after they are in the vault. " +
                    "You can allow it in your phone's settings for this app, or use the Photo Picker, which needs no access but leaves the originals in the gallery.",
            )
        }
    }

    offer?.let { pending ->
        VaultDialog(
            title = "Remove the originals from your gallery?",
            onDismiss = viewModel::dismissOffer,
            dismissLabel = "Keep them",
            confirmLabel = "Remove originals",
            destructive = true,
            onConfirm = {
                val sender = viewModel.deleteRequest()
                if (sender != null) {
                    viewModel.expectExternalScreen()
                    removeOriginals.launch(IntentSenderRequest.Builder(sender).build())
                }
            },
        ) {
            DialogText(
                "${countLabel(pending.uris.size, "item")} ${if (pending.uris.size == 1) "is" else "are"} now encrypted in the vault. " +
                    "Android will ask you to confirm before anything is deleted from your gallery, " +
                    "and deleted items can't be brought back from here.",
            )
        }
    }

    if (confirmDelete) {
        VaultDialog(
            title = "Delete ${countLabel(selected.size, "item")}?",
            onDismiss = { confirmDelete = false },
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                viewModel.delete(selected) { selected = emptySet() }
            },
        ) {
            DialogText(
                "They will be removed from the vault and can't be recovered from here. " +
                    "Copies in your phone's gallery are not affected.",
            )
        }
    }
}

@Composable
private fun EmptyLibrary(
    busy: Boolean,
    onAddPhotos: () -> Unit,
    onAddVideos: () -> Unit,
    onAddFromFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        EmptyState(
            icon = VaultIcons.Image,
            title = "No photos or videos yet",
            body = "Open your gallery, choose as many as you like, and they are encrypted straight into the vault.",
        )
        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        VaultPrimaryButton(text = "Add photos", icon = VaultIcons.Image, onClick = onAddPhotos, enabled = !busy)
        VaultSecondaryButton(text = "Add videos", icon = VaultIcons.Video, onClick = onAddVideos, enabled = !busy)
        VaultTextButton(text = "Use the Photo Picker instead (originals stay)", onClick = onAddFromFiles, enabled = !busy)
    }
}

@Composable
private fun AddBar(
    progress: ImportProgress?,
    onAddPhotos: () -> Unit,
    onAddVideos: () -> Unit,
    onAddFromFiles: () -> Unit,
    visible: Boolean,
) {
    if (!visible && progress == null) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (progress != null) {
            Text(
                "Encrypting ${progress.done + 1} of ${progress.total}\u2026",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            LinearProgressIndicator(
                progress = { progress.done / progress.total.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VaultPrimaryButton(
                text = "Add photos",
                icon = VaultIcons.Image,
                onClick = onAddPhotos,
                enabled = progress == null,
                modifier = Modifier.weight(1f),
            )
            VaultSecondaryButton(
                text = "Add videos",
                icon = VaultIcons.Video,
                onClick = onAddVideos,
                enabled = progress == null,
                modifier = Modifier.weight(1f),
            )
        }
        VaultTextButton(
            text = "Use the Photo Picker instead (originals stay)",
            onClick = onAddFromFiles,
            enabled = progress == null,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaCell(
    document: VaultDocument,
    selected: Boolean,
    selecting: Boolean,
    loadThumbnail: suspend () -> ImageBitmap?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val thumbnail by produceState<ImageBitmap?>(null, document.id) { value = loadThumbnail() }
    val kind = if (document.isVideo) "Video" else "Photo"
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(
                onClickLabel = if (selecting) "Select" else "Open",
                onLongClickLabel = "Select",
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics { contentDescription = "$kind ${document.name}" + if (selected) ", selected" else "" },
    ) {
        val image = thumbnail
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            VaultIcon(
                icon = if (document.isVideo) VaultIcons.Video else VaultIcons.Image,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 28.dp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        if (document.isVideo) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                VaultIcon(VaultIcons.Video, tint = Color.White, size = 12.dp)
                if (document.durationMs > 0) {
                    Text(
                        formatDuration(document.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }
        if (selected) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        }
        if (selecting) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f))
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) VaultIcon(VaultIcons.Check, tint = MaterialTheme.colorScheme.onPrimary, size = 14.dp)
            }
        }
    }
}