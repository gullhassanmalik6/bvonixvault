package com.example.bvonixvault.ui.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.domain.model.FieldType
import com.example.bvonixvault.domain.model.VaultCategory
import com.example.bvonixvault.domain.model.VaultDataState
import com.example.bvonixvault.domain.model.VaultDocument
import com.example.bvonixvault.domain.model.VaultRecord
import com.example.bvonixvault.domain.model.VaultSnapshot
import com.example.bvonixvault.ui.components.ErrorState
import com.example.bvonixvault.ui.components.IconTile
import com.example.bvonixvault.ui.components.LoadingState
import com.example.bvonixvault.ui.components.SkeletonBlocks
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.fileTypeLabel
import com.example.bvonixvault.ui.components.formatDate
import com.example.bvonixvault.ui.components.formatSize

/** Renders [content] once the vault has been opened and read, and a state for everything else. */
@Composable
fun VaultDataBoundary(
    state: VaultDataState,
    onRetry: () -> Unit,
    content: @Composable (VaultSnapshot) -> Unit,
) {
    when (state) {
        is VaultDataState.Ready -> content(state.snapshot)
        VaultDataState.Loading -> SkeletonBlocks(rows = 4)
        VaultDataState.Locked -> LoadingState(message = "Opening your vault\u2026")
        is VaultDataState.Failed -> ErrorState(
            title = "Your vault couldn't be read",
            body = state.message,
            actionLabel = "Try again",
            onAction = onRetry,
        )
    }
}

/** A short, non-sensitive line for list rows. Passwords and secrets are never shown here. */
fun recordSubtitle(record: VaultRecord): String {
    val first = record.fields.firstOrNull { it.type == FieldType.Text && it.value.isNotBlank() }
    return if (first != null) "${first.label}: ${first.value}" else "Updated ${formatDate(record.updatedAt)}"
}

/** "3 photos · 1 video", or the usual subtitle when a record has no attached media. */
fun mediaSubtitle(record: VaultRecord, documents: List<VaultDocument>): String {
    val attached = documents.filter { it.recordId == record.id }
    val photos = attached.count { it.mimeType.startsWith("image/") }
    val videos = attached.count { it.mimeType.startsWith("video/") }
    val parts = buildList {
        if (photos > 0) add(countLabel(photos, "photo"))
        if (videos > 0) add(countLabel(videos, "video"))
    }
    return if (parts.isEmpty()) recordSubtitle(record) else parts.joinToString(" \u00b7 ")
}

fun countLabel(count: Int, singular: String, plural: String = singular + "s"): String =
    "$count ${if (count == 1) singular else plural}"

@Composable
fun RecordRow(
    record: VaultRecord,
    category: VaultCategory?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = recordSubtitle(record),
) {
    VaultCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconTile(icon = VaultIcons.forKey(category?.iconKey.orEmpty()))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    record.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            VaultIcon(
                VaultIcons.ChevronRight,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun DocumentRow(
    document: VaultDocument,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    VaultCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconTile(
                icon = when {
                    document.mimeType.startsWith("image/") -> VaultIcons.Image
                    document.mimeType.startsWith("video/") -> VaultIcons.Video
                    else -> VaultIcons.File
                },
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    document.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${fileTypeLabel(document.mimeType, document.name)} \u00b7 " +
                        "${formatSize(document.sizeBytes)} \u00b7 Added ${formatDate(document.addedAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            VaultIcon(
                VaultIcons.ChevronRight,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
