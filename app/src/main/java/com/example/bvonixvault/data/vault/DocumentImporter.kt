package com.example.bvonixvault.data.vault

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.bvonixvault.core.security.wipe
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject

class ImportedDocument(val name: String, val mimeType: String, val bytes: ByteArray)

/** Reads a file the user picked with the system file picker. Blocking, so call it off the main thread. */
class DocumentImporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** Returns null if the file is larger than [MAX_BYTES]. Throws if it cannot be read. */
    fun read(uri: Uri): ImportedDocument? {
        val resolver = context.contentResolver
        var name = "Document"
        var declaredSize = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { name = it }
                    if (!cursor.isNull(1)) declaredSize = cursor.getLong(1)
                }
            }
        if (declaredSize > MAX_BYTES) return null
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val stream = resolver.openInputStream(uri) ?: throw IllegalStateException("Cannot open file")
        val bytes = stream.use { input ->
            if (declaredSize in 0..MAX_BYTES.toLong()) readExactly(input, declaredSize.toInt()) else readLimited(input)
        }
        return bytes?.let { ImportedDocument(name, mime, it) }
    }

    /**
     * Reads into one array of the declared size, so a large video is held in memory once
     * rather than two or three times. Falls back to [readLimited] if the size was wrong.
     */
    private fun readExactly(input: java.io.InputStream, size: Int): ByteArray? {
        val bytes = ByteArray(size)
        var filled = 0
        while (filled < size) {
            val read = input.read(bytes, filled, size - filled)
            if (read < 0) break
            filled += read
        }
        // If there is more data than declared, the size lied. Treat the file as too large.
        if (filled == size && input.read() >= 0) {
            bytes.wipe()
            return null
        }
        return if (filled == size) bytes else bytes.copyOf(filled).also { bytes.wipe() }
    }

    private fun readLimited(input: java.io.InputStream): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        try {
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (output.size() + read > MAX_BYTES) return null
                output.write(buffer, 0, read)
            }
        } finally {
            buffer.wipe()
        }
        return output.toByteArray()
    }

    companion object {
        const val MAX_BYTES = 50 * 1024 * 1024
    }
}
