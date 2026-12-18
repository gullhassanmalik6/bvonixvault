package com.example.bvonixvault.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultSecureField

/** Step one: confirm the master password before a recovery key is made or replaced. */
@Composable
fun RecoveryPasswordDialog(
    replacing: Boolean,
    busy: Boolean,
    error: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val passwordState = rememberTextFieldState()
    val text = passwordState.text.toString()
    var revealed by remember { mutableStateOf(false) }
    VaultDialog(
        title = if (replacing) "Make a new recovery key?" else "Make a recovery key",
        onDismiss = onDismiss,
        confirmLabel = if (busy) "Working\u2026" else "Make key",
        confirmEnabled = text.isNotEmpty() && !busy,
        onConfirm = { onConfirm(text) },
    ) {
        DialogText(
            "A recovery key is a long random code. If you ever forget your master password, " +
                "it lets you set a new one without losing anything. Anyone who has the key can open your vault, " +
                "so keep it on paper somewhere safe, away from this phone.",
        )
        if (replacing) {
            InfoBanner(
                tone = Tone.Warning,
                text = "Your current recovery key will stop working as soon as the new one is made.",
            )
        }
        DialogText("Enter your master password to continue.")
        VaultSecureField(
            state = passwordState,
            label = "Master password",
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
            isError = error != null,
            supportingText = error,
        )
    }
}

/** Step two: the key, shown once. The user must confirm they have stored it before closing. */
@Composable
fun RecoveryCodeDialog(code: String, onDone: () -> Unit) {
    var stored by remember { mutableStateOf(false) }
    VaultDialog(
        title = "Your recovery key",
        onDismiss = {},
        confirmLabel = "Done",
        confirmEnabled = stored,
        dismissLabel = null,
        onConfirm = onDone,
    ) {
        Text(
            text = code,
            style = MaterialTheme.typography.titleLarge,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        DialogText(
            "Write it down now. It is shown only once and the app doesn't keep a readable copy, " +
                "so if you lose it, make a new one from this screen. It can't be shown again.",
        )
        InfoBanner(
            tone = Tone.Warning,
            text = "Keep it private. Don't photograph it, and don't save it in notes or messages on this phone.",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(checked = stored, onCheckedChange = { stored = it })
            Text("I have written it down and stored it safely.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Change the master password: current password, then the new one twice. */
@Composable
fun ChangePasswordDialog(
    busy: Boolean,
    error: String?,
    onConfirm: (current: String, next: String, confirmation: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentState = rememberTextFieldState()
    val nextState = rememberTextFieldState()
    val confirmState = rememberTextFieldState()
    val current = currentState.text.toString()
    val next = nextState.text.toString()
    val confirmation = confirmState.text.toString()
    var revealed by remember { mutableStateOf(false) }
    VaultDialog(
        title = "Change master password",
        onDismiss = onDismiss,
        confirmLabel = if (busy) "Working\u2026" else "Update password",
        confirmEnabled = current.isNotEmpty() && next.isNotEmpty() && confirmation.isNotEmpty() && !busy,
        onConfirm = { onConfirm(current, next, confirmation) },
    ) {
        DialogText(
            "Your records stay as they are. Fingerprint unlock is turned off and must be set up again. " +
                "Your recovery key still works.",
        )
        VaultSecureField(
            state = currentState,
            label = "Current master password",
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
        )
        VaultSecureField(
            state = nextState,
            label = "New master password",
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
        )
        VaultSecureField(
            state = confirmState,
            label = "Confirm new password",
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
            isError = error != null,
            supportingText = error,
        )
    }
}

/** Asks for the master password before fingerprint unlock is turned on. */
@Composable
fun FingerprintPasswordDialog(
    busy: Boolean,
    error: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val passwordState = rememberTextFieldState()
    val text = passwordState.text.toString()
    var revealed by remember { mutableStateOf(false) }
    VaultDialog(
        title = "Turn on fingerprint unlock",
        onDismiss = onDismiss,
        confirmLabel = if (busy) "Working\u2026" else "Continue",
        confirmEnabled = text.isNotEmpty() && !busy,
        onConfirm = { onConfirm(text) },
    ) {
        DialogText(
            "You'll open the vault by touching the fingerprint sensor. Any fingerprint saved on this phone will work, " +
                "so only turn this on if every fingerprint on it is yours. Your master password keeps working too.",
        )
        DialogText("Enter your master password to continue.")
        VaultSecureField(
            state = passwordState,
            label = "Master password",
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
            isError = error != null,
            supportingText = error,
        )
    }
}
