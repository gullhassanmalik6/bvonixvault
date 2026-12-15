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
import java.util.Calendar
import java.util.concurrent.TimeUnit

class HomeActions(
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
private fun HomeHeader(onLock: () -> Unit) {
    val hour = remember24Hour()
    val greeting = when {
        hour < 12 -> "Good morning"
        hour < 18 -> "Good afternoon"
        else -> "Good evening"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LogoTile(size = 40.dp, container = MaterialTheme.colorScheme.onBackground, tint = MaterialTheme.colorScheme.background)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                greeting,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Your vault",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        OutlinedButton(
            onClick = onLock,
            shape = CircleShape,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            VaultIcon(VaultIcons.Lock, size = 18.dp)
            Spacer(Modifier.width(8.dp))
            Text("Lock now", style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun remember24Hour(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

@Composable
private fun HomeContent(state: HomeUiState, actions: HomeActions) {
    SecurityOverviewCard(state = state, actions = actions)
    BackupNudge(state = state, onCreateBackup = actions.onOpenBackup)
    if (state.recordCount == 0 && state.documentCount == 0) {
        InfoBanner(
            tone = Tone.Primary,
            title = "Your vault is empty",
            text = "Add your first record, note or document. Everything you add is encrypted on this device.",
            icon = VaultIcons.Vault,
        )
        VaultPrimaryButton(text = "Add your first record", onClick = actions.onOpenVault)
    }
    SectionHeader("Quick access")
    QuickAccessGrid(state = state, actions = actions)
    SectionHeader("Vault summary")
    VaultCard(contentPadding = PaddingValues(vertical = 16.dp, horizontal = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SummaryStat(VaultIcons.Grid, state.recordCount, "Records", Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.vault.divider),
            )
            SummaryStat(VaultIcons.File, state.documentCount, "Documents", Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.vault.divider),
            )
            SummaryStat(VaultIcons.Folder, state.categoryCount, "Categories", Modifier.weight(1f))
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VaultIcon(VaultIcons.Lock, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 16.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            "Stored only on this device. No account needed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SecurityOverviewCard(state: HomeUiState, actions: HomeActions) {
    val colors = MaterialTheme.vault
    VaultCard(
        container = colors.hero,
        borderColor = colors.hero,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Security overview",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onHero,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colors.heroAccent),
                )
                Text(
                    "Unlocked \u00b7 Encrypted on device",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onHero,
                )
            }
        }
        Text(
            text = autoLockText(state.autoLockMinutes),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onHeroVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        val selfTestOk = state.selfTestPassed
        OverviewRow(
            icon = VaultIcons.ShieldCheck,
            title = "Encryption",
            value = when (selfTestOk) {
                true -> "AES-256-GCM \u00b7 self-test passed"
                false -> "AES-256-GCM self-test failed"
                null -> "AES-256-GCM \u00b7 checking\u2026"
            },
            onClick = actions.onOpenSecurity,
            trailingCheck = selfTestOk == true,
        )
        OverviewDivider()
        OverviewRow(
            icon = VaultIcons.Fingerprint,
            title = "Protection",
            value = if (state.screenProtected) {
                "Master password \u00b7 Screenshots blocked"
            } else {
                "Master password \u00b7 Screenshots allowed"
            },
            onClick = actions.onOpenSecurity,
        )
        OverviewDivider()
        val backup = state.lastBackup
        OverviewRow(
            icon = VaultIcons.CloudCheck,
            title = "Last backup",
            value = when {
                backup == null -> "No backup yet"
                backup.verified -> "${formatDateTime(backup.createdAt)} \u00b7 Verified"
                else -> "${formatDateTime(backup.createdAt)} \u00b7 Not verified"
            },
            onClick = actions.onOpenBackup,
            trailingCheck = backup?.verified == true,
        )
        OverviewDivider()
        OverviewRow(
            icon = VaultIcons.Storage,
            title = "Storage",
            value = "${formatSize(state.storageBytes)} used on this device",
            onClick = actions.onOpenStorage,
        )
    }
}

private fun autoLockText(minutes: Int): String = when {
    minutes < 0 -> "Auto-lock is off"
    minutes == 0 -> "Locks as soon as you leave the app"
    minutes == 1 -> "Auto-locks after 1 min away"
    else -> "Auto-locks after $minutes min away"
}

@Composable
private fun OverviewDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.12f)),
    )
}

@Composable
private fun OverviewRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
    trailingCheck: Boolean = false,
) {
    val colors = MaterialTheme.vault
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        VaultIcon(icon, tint = colors.onHero, size = 24.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onHero)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.onHeroVariant)
        }
        if (trailingCheck) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(colors.heroAccent),
                contentAlignment = Alignment.Center,
            ) {
                VaultIcon(VaultIcons.Check, tint = colors.hero, size = 16.dp)
            }
        }
        VaultIcon(VaultIcons.ChevronRight, tint = colors.onHeroVariant, size = 20.dp)
    }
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

@Composable
private fun QuickAccessGrid(state: HomeUiState, actions: HomeActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            QuickCard(
                icon = VaultIcons.Vault,
                title = "My Vault",
                subtitle = countText(state.recordCount, "record"),
                onClick = actions.onOpenVault,
                modifier = Modifier.weight(1f),
            )
            QuickCard(
                icon = VaultIcons.File,
                title = "Documents",
                subtitle = countText(state.documentCount, "file"),
                onClick = actions.onOpenDocuments,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            QuickCard(
                icon = VaultIcons.CloudCheck,
                title = "Backup & Restore",
                subtitle = "Encrypted",
                onClick = actions.onOpenBackup,
                modifier = Modifier.weight(1f),
            )
            QuickCard(
                icon = VaultIcons.Swap,
                title = "Import / Export",
                subtitle = "Readable or encrypted",
                onClick = actions.onOpenImportExport,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun countText(count: Int, noun: String): String =
    if (count == 1) "1 $noun" else "$count ${noun}s"

@Composable
private fun QuickCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    VaultCard(
        modifier = modifier.fillMaxHeight(),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconTile(icon = icon, size = 40.dp)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryStat(icon: ImageVector, value: Int, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VaultIcon(icon, tint = MaterialTheme.colorScheme.primary, size = 24.dp)
        Text(
            value.toString(),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
