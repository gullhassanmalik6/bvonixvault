package com.example.bvonixvault.ui.backup

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.domain.model.PasswordRejection
import com.example.bvonixvault.domain.model.PasswordStrength
import com.example.bvonixvault.ui.components.StrengthMeter
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultSecureField
import com.example.bvonixvault.ui.components.userMessage

internal fun TextFieldState.toChars(): CharArray {
    val value = text
    return CharArray(value.length) { value[it] }
}

/**
 * Asks for a new backup passphrase twice. The passphrase never leaves this dialog
 * except as a CharArray handed to [onConfirm], which the caller must wipe.
 */
@Composable
fun NewPassphraseDialog(
    title: String,
    confirmLabel: String,
    rejection: (CharArray, CharArray) -> PasswordRejection?,
    strength: (CharArray) -> PasswordStrength,
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit,
) {
    val first = remember { androidx.compose.foundation.text.input.TextFieldState() }
    val second = remember { androidx.compose.foundation.text.input.TextFieldState() }
    var revealed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val meter = remember(first.text) {
        val chars = first.toChars()
        try {
            strength(chars)
        } finally {
            chars.wipe()
        }
    }

    VaultDialog(
        title = title,
        onDismiss = onDismiss,
        confirmLabel = confirmLabel,
        confirmEnabled = first.text.isNotEmpty() && second.text.isNotEmpty(),
        onConfirm = {
            val a = first.toChars()
            val b = second.toChars()
            val reason = rejection(a, b)
            b.wipe()
            if (reason != null) {
                a.wipe()
                error = reason.userMessage()
            } else {
                onConfirm(a)
            }
        },
    ) {
        Text(
            "Keep this separate passphrase somewhere safe. You need it to restore on a new phone. Your master password and recovery key cannot replace it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        VaultSecureField(
            state = first,
            label = "Backup passphrase",
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
        )
        if (first.text.isNotEmpty()) {
            StrengthMeter(strength = meter, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(12.dp))
        VaultSecureField(
            state = second,
            label = "Repeat passphrase",
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
            isError = error != null,
            supportingText = error,
        )
        Spacer(Modifier.height(12.dp))
        InfoBanner(
            tone = Tone.Warning,
            text = "If you forget it, nobody can open this backup, including us. Keep it somewhere safe.",
            icon = VaultIcons.Warning,
        )
    }
}
