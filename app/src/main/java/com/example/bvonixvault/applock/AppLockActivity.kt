package com.example.bvonixvault.applock

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.core.security.wipe
import com.example.bvonixvault.domain.model.ThemeMode
import com.example.bvonixvault.domain.repository.VaultKeyRepository
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultSecondaryButton
import com.example.bvonixvault.ui.components.VaultSecureField
import com.example.bvonixvault.ui.components.VaultTextButton
import com.example.bvonixvault.ui.components.rememberBiometricPrompter
import com.example.bvonixvault.ui.theme.SecureVaultTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** The screen shown over a locked app. It opens only for the phone's owner. */
@AndroidEntryPoint
class AppLockActivity : ComponentActivity() {
    @Inject lateinit var controller: AppLockController

    private val viewModel: AppLockViewModel by viewModels()
    private var target by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        target = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        setContent {
            SecureVaultTheme(themeMode = ThemeMode.Dark) {
                LockContent(
                    packageName = target,
                    viewModel = viewModel,
                    onUnlocked = { unlocked() },
                    onGoHome = { goHome() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        target = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
    }

    override fun onStart() {
        super.onStart()
        controller.setLockScreenOpen(true)
    }

    override fun onStop() {
        super.onStop()
        controller.setLockScreenOpen(false)
        // Leaving this screen any other way (home, recents) ends it, so it never lingers.
        if (!isChangingConfigurations && !isFinishing) finish()
    }

    private fun unlocked() {
        controller.markUnlocked(target)
        finish()
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }

    companion object {
        private const val EXTRA_PACKAGE = "package"

        fun intent(context: Context, packageName: String): Intent =
            Intent(context, AppLockActivity::class.java)
                .putExtra(EXTRA_PACKAGE, packageName)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                )
    }
}

data class AppLockUiState(
    val checking: Boolean = false,
    val error: String? = null,
    val hasVault: Boolean = false,
)

@HiltViewModel
class AppLockViewModel @Inject constructor(
    private val keys: VaultKeyRepository,
) : ViewModel() {
    private val state = MutableStateFlow(AppLockUiState(hasVault = keys.exists()))
    val uiState: StateFlow<AppLockUiState> = state.asStateFlow()

    fun clearError() {
        state.value = state.value.copy(error = null)
    }

    /** Checks the master password. It opens nothing in the vault; it only answers yes or no. */
    fun verify(password: String, onCorrect: () -> Unit) {
        if (state.value.checking || password.isEmpty()) return
        state.value = state.value.copy(checking = true, error = null)
        val chars = password.toCharArray()
        viewModelScope.launch {
            val correct = withContext(Dispatchers.Default) {
                try {
                    keys.unlock(chars).wipe()
                    true
                } catch (_: Exception) {
                    false
                }
            }
            state.value = state.value.copy(
                checking = false,
                error = if (correct) null else "Incorrect password.",
            )
            if (correct) onCorrect()
        }
    }
}

@Composable
private fun LockContent(
    packageName: String,
    viewModel: AppLockViewModel,
    onUnlocked: () -> Unit,
    onGoHome: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prompter = rememberBiometricPrompter()
    val passwordState = rememberTextFieldState()
    val password = passwordState.text.toString()
    var revealed by remember { mutableStateOf(false) }
    val canUseOwnerCheck = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    val label by produceState("this app", packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                @Suppress("DEPRECATION")
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            }.getOrDefault("this app")
        }
    }
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(160, 160).asImageBitmap() }.getOrNull()
        }
    }

    val askOwner = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            prompter.authenticateOwner(
                title = "Unlock $label",
                subtitle = "Use your fingerprint or your phone's screen lock",
                onSuccess = onUnlocked,
                onFailure = {},
            )
        }
    }
    LaunchedEffect(packageName, canUseOwnerCheck) {
        if (canUseOwnerCheck) askOwner()
    }
    LaunchedEffect(password) { viewModel.clearError() }
    BackHandler(onBack = onGoHome)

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
            icon?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp).clip(MaterialTheme.shapes.medium),
                )
            }
            Text(
                text = "$label is locked",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = "Secure Vault is keeping this app closed until you prove it's you.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            if (canUseOwnerCheck) {
                VaultPrimaryButton(
                    text = "Unlock with fingerprint or phone lock",
                    icon = VaultIcons.Fingerprint,
                    onClick = { askOwner() },
                )
            }
            if (state.hasVault) {
                VaultSecureField(
                    state = passwordState,
                    label = "Master password",
                    revealed = revealed,
                    onToggleReveal = { revealed = !revealed },
                    isError = state.error != null,
                    supportingText = state.error,
                )
                val passwordButton: @Composable () -> Unit = {
                    if (canUseOwnerCheck) {
                        VaultSecondaryButton(
                            text = if (state.checking) "Checking\u2026" else "Unlock with master password",
                            enabled = password.isNotEmpty() && !state.checking,
                            onClick = { viewModel.verify(password, onUnlocked) },
                        )
                    } else {
                        VaultPrimaryButton(
                            text = "Unlock",
                            loading = state.checking,
                            enabled = password.isNotEmpty(),
                            onClick = { viewModel.verify(password, onUnlocked) },
                        )
                    }
                }
                passwordButton()
            } else if (!canUseOwnerCheck) {
                Text(
                    text = "Set a screen lock on this phone, or finish setting up the vault, to open locked apps.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            VaultTextButton(text = "Go to home screen", onClick = onGoHome)
        }
    }
}
