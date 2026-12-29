package com.example.bvonixvault.ui.gate

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.ui.components.IconTile
import com.example.bvonixvault.ui.components.ScreenColumn
import com.example.bvonixvault.ui.components.VaultCard
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultTopBar
import androidx.compose.ui.graphics.vector.ImageVector

enum class SecurityInfoKind { Security, Privacy }

private data class InfoSection(val icon: ImageVector, val title: String, val body: String)

private fun sectionsFor(kind: SecurityInfoKind): List<InfoSection> = when (kind) {
    SecurityInfoKind.Security -> listOf(
        InfoSection(
            VaultIcons.ShieldCheck,
            "What is protected",
            "Your records, notes and documents are encrypted with AES-256-GCM. The encryption key is itself locked by a key derived from your master password with Argon2id. The password is not stored.",
        ),
        InfoSection(
            VaultIcons.CloudUpload,
            "Encrypted backups",
            "A backup file is encrypted with its own passphrase. Anyone who has the file and the passphrase can open it, so keep both safe and keep them apart.",
        ),
        InfoSection(
            VaultIcons.Key,
            "If you forget your password",
            "There is no password reset and no recovery key in this version. An encrypted backup with a passphrase you remember is your way back in.",
        ),
        InfoSection(
            VaultIcons.Warning,
            "What this does not mean",
            "Encryption does not protect against a compromised Android system, malware with enough privilege, a weak password, or someone you unlock the vault for. Nothing here is hack-proof.",
        ),
    )
    SecurityInfoKind.Privacy -> listOf(
        InfoSection(
            VaultIcons.Phone,
            "Stored on this device",
            "Your vault is kept in this app's private storage. No account is needed, and the app runs no server of its own.",
        ),
        InfoSection(
            VaultIcons.Lock,
            "Internet only for Drive backups",
            "Optional Google Drive backups are encrypted here first. Choose items separately for Drive. Automatic backup keeps a backup credential encrypted by the vault key on this device. Uploads can finish while locked. Turn it off to remove the credential. Existing copies stay on Drive.",
        ),
        InfoSection(
            VaultIcons.Folder,
            "You choose where files go",
            "Backups and exports are written only to the place you pick with Android's file picker. Readable exports are not encrypted, and the app warns you before it creates one.",
        ),
        InfoSection(
            VaultIcons.Swap,
            "Android backup is off",
            "Android's automatic cloud backup and phone-to-phone transfer are turned off for this app. To move to a new phone, make an encrypted backup and restore it there.",
        ),
    )
}

/** Plain-language explanation reachable from onboarding, setup, and Settings. */
@Composable
fun SecurityInfoScreen(
    kind: SecurityInfoKind,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    standalone: Boolean = true,
) {
    Column(modifier = if (standalone) modifier.safeDrawingPadding() else modifier) {
        VaultTopBar(
            title = if (kind == SecurityInfoKind.Security) "How your data is protected" else "Privacy overview",
            onBack = onBack,
        )
        ScreenColumn {
            sectionsFor(kind).forEach { section ->
                VaultCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconTile(icon = section.icon)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(section.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                section.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
