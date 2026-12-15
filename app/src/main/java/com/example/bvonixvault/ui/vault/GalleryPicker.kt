package com.example.bvonixvault.ui.vault

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.data.vault.DeviceGallery
import com.example.bvonixvault.data.vault.GalleryItem
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The app's own gallery view: every photo or video on the phone in one grid, newest first,
 * with several selectable at once. What is chosen goes straight into the vault.
 */
@Composable
fun GalleryPicker(
    video: Boolean,
    onCancel: () -> Unit,
    onChosen: (List<Uri>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val items by produceState<List<GalleryItem>?>(null, video) {
        value = withContext(Dispatchers.IO) { DeviceGallery.query(context, video) }
    }
    var selected by remember { mutableStateOf(emptyList<Uri>()) }
    val label = if (video) "videos" else "photos"
    BackHandler(onBack = onCancel)

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        VaultTopBar(
            title = if (selected.isEmpty()) "Choose $label" else "${selected.size} selected",
            onBack = onCancel,
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val list = items
            when {
                list == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                list.isEmpty() -> Text(
                    "No $label found on this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                else -> {
                    val cache = remember { ThumbnailCache() }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(96.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(list, key = { it.uri.toString() }) { item ->
                            val isSelected = item.uri in selected
                            GalleryCell(
                                item = item,
                                selected = isSelected,
                                cache = cache,
                                onClick = {
                                    selected = if (isSelected) selected - item.uri else selected + item.uri
                                },
                            )
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            VaultPrimaryButton(
                text = if (selected.isEmpty()) "Select $label to add" else "Add ${selected.size} to the vault",
                icon = VaultIcons.Check,
                enabled = selected.isNotEmpty(),
                onClick = { onChosen(selected) },
            )
        }
    }
}

private class ThumbnailCache {
    private val cache = object : android.util.LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    operator fun get(key: String): ImageBitmap? = cache.get(key)
    operator fun set(key: String, value: ImageBitmap) {
        cache.put(key, value)
    }
}

@Composable
private fun GalleryCell(
    item: GalleryItem,
    selected: Boolean,
    cache: ThumbnailCache,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val key = item.uri.toString()
    val thumbnail by produceState(cache[key], key) {
        if (value == null) {
            val loaded = withContext(Dispatchers.IO) { DeviceGallery.thumbnail(context, item)?.asImageBitmap() }
            if (loaded != null) cache[key] = loaded
            value = loaded
        }
    }
    val kind = if (item.isVideo) "Video" else "Photo"
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = if (selected) "Deselect" else "Select", onClick = onClick)
            .semantics { contentDescription = kind + if (selected) ", selected" else "" },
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
                icon = if (item.isVideo) VaultIcons.Video else VaultIcons.Image,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 28.dp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        if (item.isVideo) {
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
                if (item.durationMs > 0) {
                    Text(formatDuration(item.durationMs), style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }
        if (selected) Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f))
                .border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) VaultIcon(VaultIcons.Check, tint = MaterialTheme.colorScheme.onPrimary, size = 13.dp)
        }
    }
}
