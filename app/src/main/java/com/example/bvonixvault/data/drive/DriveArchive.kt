package com.example.bvonixvault.data.drive

import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.data.vault.*
import com.example.bvonixvault.domain.model.VaultSnapshot
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One encrypted file on disk. Never buffer the whole library or silently skip a file. */
class DriveArchive @Inject constructor(
    private val repository: VaultRepository,
    private val codec: BackupCodec,
) {
    suspend fun prepare(target: File, snapshot: VaultSnapshot, credential: ByteArray, progress: (Int, Int) -> Unit = { _, _ -> }) {
        target.outputStream().buffered().use { out ->
            codec.scheduledWriter(out, credential).use { writer ->
                writer.addSnapshot(snapshot)
                snapshot.documents.forEachIndexed { index, doc ->
                    currentCoroutineContext().ensureActive()
                    progress(index, snapshot.documents.size)
                    val bytes = repository.readDocument(doc)
                    try {
                        check(bytes.size.toLong() == doc.sizeBytes)
                        writer.add(BackupChunkKind.FILE, bytes)
                    } finally { bytes.wipe() }
                    val thumbnail = repository.readThumbnail(doc)
                    try { writer.add(BackupChunkKind.THUMBNAIL, thumbnail ?: ByteArray(0)) }
                    finally { thumbnail?.wipe() }
                }
                writer.finish()
            }
        }
        target.inputStream().buffered().use { stream ->
            codec.scheduledReader(stream, credential).use { reader ->
                val first = checkNotNull(reader.next())
                try {
                    check(first.kind == BackupChunkKind.SNAPSHOT && VaultSnapshotCodec.decode(first.bytes) == snapshot)
                } finally { first.bytes.wipe() }
                for (file in snapshot.documents) {
                    currentCoroutineContext().ensureActive()
                    val data = checkNotNull(reader.next())
                    try { check(data.kind == BackupChunkKind.FILE && data.bytes.size.toLong() == file.sizeBytes) }
                    finally { data.bytes.wipe() }
                    val preview = checkNotNull(reader.next())
                    preview.bytes.wipe()
                    check(preview.kind == BackupChunkKind.THUMBNAIL)
                }
                check(reader.next() == null)
            }
        }
    }
}
