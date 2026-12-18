package com.example.bvonixvault.ui.gate

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.ThemeMode
import com.example.bvonixvault.ui.components.DialogText
import com.example.bvonixvault.ui.components.ErrorState
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.LogoTile
import com.example.bvonixvault.ui.components.ScreenColumn
import com.example.bvonixvault.ui.components.StrengthMeter
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultDialog
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.rememberBiometricPrompter
import com.example.bvonixvault.ui.components.VaultSecureField
import com.example.bvonixvault.ui.components.VaultTextButton
import com.example.bvonixvault.ui.components.VaultTextField
import com.example.bvonixvault.ui.components.VaultTopBar
import com.example.bvonixvault.ui.theme.SecureVaultTheme
import com.example.bvonixvault.ui.theme.vault

@Composable
fun PasswordSetupScreen(
    onBack: () -> Unit,
    onHowItWorks: () -> Unit,
    restoring: Boolean = false,
    onRestore: () -> Unit = {},
    viewModel: PasswordSetupViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val passwordState = rememberTextFieldState()
    val confirmationState = rememberTextFieldState()
    val passwordText = passwordState.text.toString()
    val confirmationText = confirmationState.text.toString()
    var showEarlier by remember { mutableStateOf(false) }
    LaunchedEffect(passwordText) {
        viewModel.onPasswordChanged(passwordText)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        VaultTopBar(title = "", onBack = onBack)
        ScreenColumn {
            Text(
                text = "Create your master password",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = "This one password unlocks your vault. Make it long and memorable.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (restoring) {
                InfoBanner(
                    title = "Restoring from a backup",
                    text = "This starts a new vault on this phone. You can reuse your old master password or choose a new one. " +
                        "Next you'll pick your backup file and enter the passphrase you set when you made it.",
                )
            } else {
                InfoBanner(
                    title = "Reinstalled the app?",
                    text = "Your old vault was stored only inside the app, so uninstalling deleted it. " +
                        "Your old password has nothing left to unlock. If you saved a backup file, you can restore it.",
                )
                VaultTextButton(text = "I have a backup file", onClick = onRestore)
            }
            if (state.hasEarlier) {
                InfoBanner(
                    title = "An earlier vault is still on this phone",
                    text = "If you started over by mistake, or someone else did, nothing was deleted. " +
                        "Enter the old master password to open that vault again.",
                )
                VaultTextButton(text = "Open the earlier vault", onClick = { showEarlier = true })
            }
            VaultSecureField(
                state = passwordState,
                label = "Master password",
                revealed = state.revealed,
                onToggleReveal = viewModel::toggleReveal,
            )
            if (passwordText.isNotEmpty()) {
                StrengthMeter(strength = state.strength)
                Text(
                    text = "This is a rough estimate. A long, unique passphrase matters more than the label.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CheckLine("At least 12 characters", state.checks.longEnough)
                CheckLine("A mix of letters, numbers or symbols", state.checks.mixedCharacters)
                CheckLine("Not a common password", state.checks.notCommon)
            }
            val mismatch = confirmationText.isNotEmpty() && confirmationText != passwordText
            VaultSecureField(
                state = confirmationState,
                label = "Confirm password",
                revealed = state.revealed,
                onToggleReveal = viewModel::toggleReveal,
                isError = mismatch,
                supportingText = when {
                    confirmationText.isEmpty() -> null
                    mismatch -> "Passwords don't match yet"
                    else -> "Passwords match"
                },
            )
            InfoBanner(
                tone = Tone.Warning,
                title = "We can't reset this for you",
                text = "Your data is encrypted with this password. If you forget it, it can't be reset for you. Write it down and keep it somewhere safe. Once you're in, make a recovery key in Settings and an encrypted backup.",
            )
            if (state.loading) {
                Text(
                    text = "Creating your vault key. This can take a moment.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            state.errorMessage?.let { message ->
                ErrorState(title = "The vault was not created", body = message)
            }
            VaultPrimaryButton(
                text = "Create vault",
                loading = state.loading,
                onClick = { viewModel.create(passwordText, confirmationText) },
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                VaultTextButton(text = "How is my password protected?", onClick = onHowItWorks)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (showEarlier) {
        OpenEarlierVaultDialog(
            busy = state.openingEarlier,
            error = state.earlierError,
            onOpen = viewModel::openEarlier,
            onChanged = viewModel::clearEarlierError,
            onDismiss = { showEarlier = false },
        )
    }
}

@Composable
private fun OpenEarlierVaultDialog(
    busy: Boolean,
    error: String?,
    onOpen: (String) -> Unit,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val passwordState = rememberTextFieldState()
    val text = passwordState.text.toString()
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(text) { onChanged() }
    VaultDialog(
        title = "Open the earlier vault",
        onDismiss = onDismiss,
        confirmLabel = if (busy) "Opening\u2026" else "Open",
        confirmEnabled = text.isNotEmpty() && !busy,
        onConfirm = { onOpen(text) },
    ) {
        DialogText("Enter the master password of the vault that was set aside. It is checked on this phone only.")
        VaultSecureField(
            state = passwordState,
            label = "Earlier master password",
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
            isError = error != null,
            supportingText = error,
        )
    }
}

@Composable
private fun CheckLine(text: String, passed: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (passed) MaterialTheme.vault.success else MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (passed) VaultIcon(VaultIcons.Check, tint = MaterialTheme.colorScheme.surface, size = 14.dp)
        }
        Text(
            text = if (passed) "$text, done" else text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (passed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The lock screen is always dark, whichever theme the rest of the app uses. */
@Composable
fun UnlockScreen(viewModel: UnlockViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val passwordState = rememberTextFieldState()
    val passwordText = passwordState.text.toString()
    var showForgot by remember { mutableStateOf(false) }
    var showRecovery by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val prompter = rememberBiometricPrompter()
    val showFingerprint = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            viewModel.fingerprintCipher()?.let { cipher ->
                prompter.authenticate(
                    cipher = cipher,
                    title = "Unlock Secure Vault",
                    subtitle = null,
                    negativeLabel = "Use password",
                    onSuccess = viewModel::onFingerprintSuccess,
                    onFailure = viewModel::onFingerprintFailure,
                )
            }
        }
    }
    LaunchedEffect(state.canUseFingerprint) {
        if (state.canUseFingerprint) showFingerprint()
    }
    // Starting over asks for the phone's own screen lock first, so a stranger who picks up an
    // unlocked phone can't do it with a few taps.
    val confirmWithPhoneLock = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            showForgot = false
            viewModel.startOver()
        }
    }
    val requestStartOver = {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val intent = if (keyguard?.isDeviceSecure == true) {
            keyguard.createConfirmDeviceCredentialIntent(
                "Confirm it's you",
                "Enter your phone's screen lock to start a new vault. Your current vault is kept.",
            )
        } else {
            null
        }
        if (intent != null) {
            confirmWithPhoneLock.launch(intent)
        } else {
            showForgot = false
            viewModel.startOver()
        }
    }
    LaunchedEffect(passwordText) {
        viewModel.clearError()
    }
    SecureVaultTheme(themeMode = ThemeMode.Dark) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .safeDrawingPadding()
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                LogoTile(
                    size = 72.dp,
                    container = Color.White.copy(alpha = 0.10f),
                    tint = MaterialTheme.vault.heroAccent,
                )
                Text(
                    text = "Welcome back",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "Your vault is locked and encrypted.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                VaultSecureField(
                    state = passwordState,
                    label = "Master password",
                    revealed = state.revealed,
                    onToggleReveal = viewModel::toggleReveal,
                    isError = state.errorMessage != null,
                )
                state.errorMessage?.let { message ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Assertive },
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VaultIcon(VaultIcons.Warning, tint = MaterialTheme.colorScheme.error, size = 20.dp)
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                VaultPrimaryButton(
                    text = "Unlock",
                    loading = state.loading,
                    onClick = { viewModel.unlock(passwordText) },
                )
                if (state.canUseFingerprint) {
                    FingerprintPill(onClick = { showFingerprint() })
                }
                if (state.loading) {
                    Text(
                        text = "Checking your password\u2026",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                VaultTextButton(text = "Forgot password?", onClick = { showForgot = true })
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "AES-256-GCM \u00b7 Argon2id \u00b7 Works fully offline",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (showForgot) {
            ForgotPasswordDialog(
                busy = state.startingOver,
                hasRecovery = state.hasRecovery,
                onUseRecovery = {
                    showForgot = false
                    showRecovery = true
                },
                onDismiss = { showForgot = false },
                onStartOver = requestStartOver,
            )
        }
        if (showRecovery) {
            RecoveryResetDialog(
                busy = state.recoveryBusy,
                error = state.recoveryError,
                onReset = viewModel::resetWithRecoveryKey,
                onChanged = viewModel::clearRecoveryError,
                onDismiss = { showRecovery = false },
            )
        }
        if (state.earlierFound) {
            VaultDialog(
                title = "That password opens an earlier vault",
                onDismiss = viewModel::dismissEarlier,
                dismissLabel = "Not now",
                confirmLabel = "Open earlier vault",
                onConfirm = { viewModel.openEarlier(passwordText) },
            ) {
                DialogText(
                    "It isn't the password for the vault that is open on this phone now. " +
                        "It belongs to a vault that was set aside when someone chose Start over.",
                )
                DialogText(
                    "Opening it doesn't delete anything. The vault that is current now is kept, still encrypted, " +
                        "and opens again with its own password.",
                )
            }
        }
    }
}

@Composable
private fun ForgotPasswordDialog(
    busy: Boolean,
    hasRecovery: Boolean,
    onUseRecovery: () -> Unit,
    onDismiss: () -> Unit,
    onStartOver: () -> Unit,
) {
    var typed by remember { mutableStateOf("") }
    VaultDialog(
        title = "Forgot your password?",
        onDismiss = onDismiss,
        confirmLabel = if (busy) "Working\u2026" else "Start over",
        confirmEnabled = typed.trim().equals("START OVER", ignoreCase = true) && !busy,
        onConfirm = onStartOver,
        dismissLabel = "Keep trying",
    ) {
        if (hasRecovery) {
            DialogText(
                "You made a recovery key for this vault. Enter it to set a new master password. " +
                    "Nothing is erased and all your data stays as it is.",
            )
            VaultTextButton(text = "Use my recovery key", onClick = onUseRecovery)
            DialogText("No recovery key to hand? You can start over instead.")
        } else {
            DialogText(
                "Secure Vault can't reset your password, and no recovery key was made for this vault, " +
                    "so it can't be opened without the password.",
            )
        }
        DialogText(
            "You can start over with a new vault. Your current vault is not deleted. It stays on this phone, still encrypted, " +
                "and opens again if you type its password on this screen later.",
        )
        DialogText(
            "If you made an encrypted backup, start over and then restore it with its own passphrase.",
        )
        InfoBanner(
            tone = Tone.Warning,
            text = "Starting over asks for your phone's screen lock first. Nothing is erased.",
        )
        VaultTextField(
            value = typed,
            onValueChange = { typed = it },
            label = "Type START OVER to confirm",
        )
    }
}

@Composable
private fun RecoveryResetDialog(
    busy: Boolean,
    error: String?,
    onReset: (code: String, password: String, confirmation: String) -> Unit,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    val passwordState = rememberTextFieldState()
    val confirmState = rememberTextFieldState()
    val password = passwordState.text.toString()
    val confirmation = confirmState.text.toString()
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(code, password, confirmation) { onChanged() }
    VaultDialog(
        title = "Use your recovery key",
        onDismiss = onDismiss,
        confirmLabel = if (busy) "Working\u2026" else "Set new password",
        confirmEnabled = code.isNotBlank() && password.isNotEmpty() && confirmation.isNotEmpty() && !busy,
        onConfirm = { onReset(code, password, confirmation) },
    ) {
        DialogText("Type the recovery key, then choose a new master password. Dashes and capital letters don''t matter.")
        VaultTextField(
            value = code,
            onValueChange = { code = it },
            label = "Recovery key",
        )
        VaultSecureField(
            state = passwordState,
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
/**
 * Fingerprint shortcut on the unlock screen (Figma 03): a quiet pill under the
 * Unlock button, matching the translucent tiles on the dark gate screens.
 */
@Composable
private fun FingerprintPill(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = Color.White.copy(alpha = 0.10f),
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VaultIcon(VaultIcons.Fingerprint, tint = MaterialTheme.vault.heroAccent, size = 24.dp)
            Spacer(Modifier.size(10.dp))
            Text(
                text = "Unlock with fingerprint",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
