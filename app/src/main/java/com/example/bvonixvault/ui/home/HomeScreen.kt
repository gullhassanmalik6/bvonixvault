package com.example.bvonixvault.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.ui.components.ErrorState
import com.example.bvonixvault.ui.components.IconTile
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.LogoTile
import com.example.bvonixvault.ui.components.ScreenColumn
import com.example.bvonixvault.ui.components.SectionHeader
import com.example.bvonixvault.ui.components.SkeletonBlocks
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.formatDateTime
import com.example.bvonixvault.ui.components.formatSize
import com.example.bvonixvault.ui.theme.vault
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import com.example.bvonixvault.ui.components.SettingRow
import com.example.bvonixvault.ui.components.VaultDivider
import com.example.bvonixvault.ui.components.vaultDial
import java.util.concurrent.TimeUnit

class HomeActions(
    val onAddPassword: () -> Unit,
    val onOpenMedia: () -> Unit,
    val onOpenNote: (String?) -> Unit,
    val onOpenRecord: (String) -> Unit,
    val onLock: () -> Unit,
    val onOpenVault: () -> Unit,
    val onOpenDocuments: () -> Unit,
    val onOpenBackup: () -> Unit,
    val onOpenImportExport: () -> Unit,
    val onOpenSecurity: () -> Unit,
    val onOpenStorage: () -> Unit,
)

@Composable
fun HomeScreen(
    actions: HomeActions,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ScreenColumn {
        HomeHeader(onLock = actions.onLock)
        when {
            state.loading -> SkeletonBlocks(rows = 4, rowHeight = 96.dp)
            state.errorMessage != null -> ErrorState(
                title = "Your vault couldn't be opened",
                body = state.errorMessage.orEmpty(),
                actionLabel = "Try again",
                onAction = viewModel::retry,
            )
            else -> HomeContent(state = state, actions = actions)
        }
    }
}

@Composable
internal fun HomeHeader(onLock: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        VaultIcon(VaultIcons.Brand, tint = MaterialTheme.colorScheme.primary, size = 38.dp)
        Text("Bvonix Vault", style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() })
        IconButton(onClick = onLock, modifier = Modifier.background(MaterialTheme.colorScheme.surface, CircleShape)) {
            VaultIcon(VaultIcons.Lock, contentDescription = "Lock now", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun HomeContent(state: HomeUiState, actions: HomeActions) {
    val total = state.recordCount + state.documentCount
    val colors = MaterialTheme.vault
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).vaultDial()
            .clickable(role = Role.Button, onClick = actions.onOpenStorage)
            .heightIn(min = 156.dp).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Row(Modifier.fillMaxWidth(.61f), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VaultIcon(if (state.selfTestPassed == true) VaultIcons.ShieldCheck else VaultIcons.Shield,
                tint = colors.heroAccent, size = 22.dp)
            Text(when (state.selfTestPassed) {
                true -> "Encrypted"
                false -> "Check failed"
                null -> "Checking…"
            }, style = MaterialTheme.typography.labelLarge, color = colors.onHero)
        }
        Text(if (total == 1) "1 item" else "$total items", Modifier.fillMaxWidth(.61f),
            style = MaterialTheme.typography.headlineMedium, color = colors.onHero)
        Text(formatSize(state.storageBytes) + " stored", Modifier.fillMaxWidth(.61f),
            style = MaterialTheme.typography.bodyMedium, color = colors.onHero)
    }
    if (state.selfTestPassed == false) {
        ErrorState(title = "Encryption self-test failed", body = "Check your security settings before adding items.",
            actionLabel = "Security", onAction = actions.onOpenSecurity)
    }
    SectionHeader("Quick actions")
    val shortcuts = listOf(
        Triple("Password", VaultIcons.Key, actions.onAddPassword),
        Triple("Document", VaultIcons.File, actions.onOpenDocuments),
        Triple("Photo", VaultIcons.Image, actions.onOpenMedia),
        Triple("Note", VaultIcons.Edit, { actions.onOpenNote(null) }),
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 310.dp * LocalDensity.current.fontScale) 2 else 4
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            shortcuts.chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { (label, icon, action) ->
                        Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small)
                            .clickable(role = Role.Button, onClick = action),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.fillMaxWidth().height(56.dp)
                                .background(colors.iconTile, MaterialTheme.shapes.small), Alignment.Center) {
                                VaultIcon(icon, tint = colors.onIconTile, size = 28.dp)
                            }
                            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
    if (total == 0) {
        InfoBanner(tone = Tone.Primary, title = "Your vault is empty",
            text = "Choose a shortcut above or open My Vault to add your first record.", icon = VaultIcons.Vault)
        VaultPrimaryButton(text = "Open My Vault", onClick = actions.onOpenVault)
    } else {
        var expanded by rememberSaveable { mutableStateOf(false) }
        SectionHeader("Pinned", action = when {
            state.pinned.size <= 3 -> "My Vault"
            expanded -> "Show less"
            else -> "View all"
        }, onAction = {
            if (state.pinned.size <= 3) actions.onOpenVault() else expanded = !expanded
        })
        VaultCard(contentPadding = PaddingValues(horizontal = 14.dp), verticalArrangement = Arrangement.Top) {
            if (state.pinned.isEmpty()) {
                SettingRow(title = "Star a note to pin it here", leading = VaultIcons.Star,
                    onClick = { actions.onOpenNote(null) })
            }
            (if (expanded) state.pinned else state.pinned.take(3)).forEachIndexed { index, item ->
                if (index > 0) VaultDivider()
                SettingRow(title = item.title, subtitle = item.category, leading = VaultIcons.forKey(item.icon),
                    onClick = { if (item.note) actions.onOpenNote(item.id) else actions.onOpenRecord(item.id) })
            }
        }
    }
    val backup = state.lastBackup
    if (backup != null || total == 0) {
        VaultCard(container = colors.hero, contentPadding = PaddingValues(horizontal = 14.dp)) {
            SettingRow(title = when (backup?.verified) {
                true -> "Backup verified"
                false -> "Backup not verified"
                null -> "Backup & Restore"
            }, subtitle = backup?.let { formatDateTime(it.createdAt) } ?: "No backup yet",
                leading = if (backup?.verified == true) VaultIcons.CloudCheck else VaultIcons.CloudUpload,
                onClick = actions.onOpenBackup)
        }
    }
    BackupNudge(state, actions.onOpenBackup)
    SectionHeader("Vault details")
    VaultCard(contentPadding = PaddingValues(horizontal = 14.dp), verticalArrangement = Arrangement.Top) {
        SettingRow(title = "Security", leading = VaultIcons.Fingerprint,
            subtitle = autoLockText(state.autoLockMinutes) + if (state.screenProtected) " · Screenshots blocked" else " · Screenshots allowed",
            onClick = actions.onOpenSecurity)
        VaultDivider()
        SettingRow(title = "Storage", leading = VaultIcons.Storage,
            subtitle = "${state.recordCount} records · ${state.documentCount} documents · ${state.categoryCount} categories",
            onClick = actions.onOpenStorage)
        VaultDivider()
        SettingRow(title = "Import / Export", leading = VaultIcons.Swap, onClick = actions.onOpenImportExport)
    }
    Spacer(Modifier.height(12.dp))
}

private fun autoLockText(minutes: Int): String = when {
    minutes < 0 -> "Auto-lock is off"
    minutes == 0 -> "Locks as soon as you leave the app"
    minutes == 1 -> "Auto-locks after 1 min away"
    else -> "Auto-locks after $minutes min away"
}

@Composable
private fun BackupNudge(state: HomeUiState, onCreateBackup: () -> Unit) {
    val backup = state.lastBackup
    val ageDays = backup?.let { TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - it.createdAt) }
    val empty = state.recordCount == 0 && state.documentCount == 0
    when {
        backup == null && !empty -> {
            InfoBanner(
                tone = Tone.Warning,
                title = "No backup yet",
                text = "If this phone is lost or reset, your vault can't be recovered. Make an encrypted backup you control.",
            )
            VaultPrimaryButton(text = "Create backup", onClick = onCreateBackup, icon = VaultIcons.CloudUpload)
        }
        ageDays != null && ageDays >= 30 -> {
            InfoBanner(
                tone = Tone.Warning,
                title = "Your last backup is $ageDays days old",
                text = "Records you added since then are not in it.",
            )
            VaultPrimaryButton(text = "Create backup", onClick = onCreateBackup, icon = VaultIcons.CloudUpload)
        }
    }
}
