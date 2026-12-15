package com.example.bvonixvault.data.vault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/** A small JPEG preview, and the length if the file is a video. */
class Thumbnail(val jpeg: ByteArray?, val durationMs: Long)

/** Lets Android's media classes read a decrypted video straight from memory, never from disk. */
class BytesMediaDataSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= bytes.size) return -1
        val count = minOf(size.toLong(), bytes.size - position).toInt()
        System.arraycopy(bytes, position.toInt(), buffer, offset, count)
        return count
    }

    override fun getSize(): Long = bytes.size.toLong()

    override fun close() = Unit
}

object MediaDecoding {
    /**
     * Decodes a photo no larger than about twice [maxSide] on its longest edge, turned the
     * right way up using its EXIF orientation. Camera photos are often stored sideways.
     */
    fun decodeUpright(bytes: ByteArray, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= maxSide) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        val matrix = orientationMatrix(bytes) ?: return decoded
        val turned = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (turned !== decoded) decoded.recycle()
        return turned
    }

    /** Scales so the longest edge is at most [maxSide]. Never enlarges. */
    fun fit(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val scale = maxSide / longest.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun orientationMatrix(bytes: ByteArray): Matrix? {
        val orientation = try {
            ExifInterface(ByteArrayInputStream(bytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            else -> return null
        }
        return matrix
    }

    /** One frame near the start and the length, read from memory. Either may be missing. */
    fun videoFrame(bytes: ByteArray): Pair<Bitmap?, Long> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(BytesMediaDataSource(bytes))
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            frame to duration
        } catch (_: Exception) {
            null to 0L
        } finally {
            retriever.release()
        }
    }
}

/** Makes the small previews the gallery grid draws. */
class MediaThumbnailer @Inject constructor() {
    fun create(mimeType: String, bytes: ByteArray): Thumbnail? = when {
        mimeType.startsWith("image/") -> image(bytes)
        mimeType.startsWith("video/") -> video(bytes)
        else -> null
    }

    private fun image(bytes: ByteArray): Thumbnail? {
        val bitmap = MediaDecoding.decodeUpright(bytes, SIDE) ?: return null
        return Thumbnail(toJpeg(MediaDecoding.fit(bitmap, SIDE)), 0L)
    }

    private fun video(bytes: ByteArray): Thumbnail {
        val (frame, duration) = MediaDecoding.videoFrame(bytes)
        return Thumbnail(frame?.let { toJpeg(MediaDecoding.fit(it, SIDE)) }, duration)
    }

    private fun toJpeg(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    private companion object {
        const val SIDE = 320
    }
}
