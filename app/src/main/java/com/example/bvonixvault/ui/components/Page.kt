package com.example.bvonixvault.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * A sub-page: top bar, scrolling body, optional floating action and toast.
 * Pass `title = null` for a top-level tab that draws its own header.
 */
@Composable
fun Page(
    modifier: Modifier = Modifier,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    fab: (@Composable () -> Unit)? = null,
    toast: String? = null,
    onToastDismiss: () -> Unit = {},
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (title != null) VaultTopBar(title = title, onBack = onBack, actions = actions)
            ScreenColumn(scroll = scroll) {
                content()
                if (scroll) Spacer(Modifier.height(if (fab != null) 96.dp else 24.dp))
            }
        }
        VaultToast(
            message = toast,
            onDismiss = onToastDismiss,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = if (fab != null) 88.dp else 16.dp),
        )
        if (fab != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            ) { fab() }
        }
    }
}

@Composable
fun VaultFab(text: String, icon: ImageVector, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
        icon = { VaultIcon(icon, size = 22.dp) },
        text = { Text(text, style = MaterialTheme.typography.labelLarge) },
    )
}

/** A dashed outline card for "add something" actions. */
@Composable
fun DashedActionCard(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val border = MaterialTheme.colorScheme.primary.copy(alpha = .65f)
    val radius = 16.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .drawBehind {
                drawRoundRect(
                    color = border,
                    cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                    ),
                )
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(PaddingValues(horizontal = 16.dp, vertical = 14.dp)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VaultIcon(icon, tint = MaterialTheme.colorScheme.primary, size = 22.dp)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
}

/** Short label for a file ("PDF", "JPG", ...). */
fun fileTypeLabel(mimeType: String, name: String): String {
    val ext = name.substringAfterLast('.', "").uppercase().take(5)
    return when {
        mimeType == "application/pdf" -> "PDF"
        mimeType.startsWith("image/") -> ext.ifBlank { "IMG" }
        ext.isNotBlank() -> ext
        else -> "FILE"
    }
}
