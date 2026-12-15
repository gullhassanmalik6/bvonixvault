package com.example.bvonixvault.data.vault

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size

/** One photo or video in the phone's own gallery (the MediaStore). */
data class GalleryItem(
    val uri: Uri,
    val isVideo: Boolean,
    val durationMs: Long,
)

/**
 * Reads the list of photos or videos on the phone so the app can show its own picker.
 * This needs the photo or video permission. The items it returns are real MediaStore items,
 * which is what lets Android offer to delete the originals after they are in the vault.
 */
object DeviceGallery {

    fun query(context: Context, video: Boolean): List<GalleryItem> {
        val collection = if (video) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = if (video) {
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.Video.VideoColumns.DURATION)
        } else {
            arrayOf(MediaStore.MediaColumns._ID)
        }
        val items = ArrayList<GalleryItem>()
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    items += GalleryItem(
                        uri = ContentUris.withAppendedId(collection, cursor.getLong(0)),
                        isVideo = video,
                        durationMs = if (video) cursor.getLong(1) else 0L,
                    )
                }
            }
        }
        return items
    }

    /** A small preview of [item], or null when the phone can't make one. */
    @Suppress("DEPRECATION")
    fun thumbnail(context: Context, item: GalleryItem): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(item.uri, Size(256, 256), null)
        } else {
            val id = ContentUris.parseId(item.uri)
            if (item.isVideo) {
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null,
                )
            } else {
                MediaStore.Images.Thumbnails.getThumbnail(
                    context.contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null,
                )
            }
        }
    }.getOrNull()
}
