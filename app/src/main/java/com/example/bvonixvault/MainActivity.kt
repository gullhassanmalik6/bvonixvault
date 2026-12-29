package com.example.bvonixvault

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.domain.model.VaultGate
import com.example.bvonixvault.navigation.MainShell
import com.example.bvonixvault.ui.gate.AppGateViewModel
import com.example.bvonixvault.ui.gate.OnboardingScreen
import com.example.bvonixvault.ui.gate.PasswordSetupScreen
import com.example.bvonixvault.ui.gate.SecurityInfoKind
import com.example.bvonixvault.ui.gate.SecurityInfoScreen
import com.example.bvonixvault.ui.gate.SplashScreen
import com.example.bvonixvault.ui.gate.UnlockScreen
import com.example.bvonixvault.ui.theme.SecureVaultTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val gateViewModel: AppGateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            SecureVaultRoot(gateViewModel)
        }
    }

    override fun onStop() {
        super.onStop()
        gateViewModel.onBackgrounded()
    }

    override fun onStart() {
        super.onStart()
        gateViewModel.onForegrounded()
    }
}

@Composable
private fun SecureVaultRoot(viewModel: AppGateViewModel) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val allowCapture by viewModel.allowScreenCapture.collectAsStateWithLifecycle()
    val gate by viewModel.gate.collectAsStateWithLifecycle()
    val restoreAfterSetup by viewModel.restoreAfterSetup.collectAsStateWithLifecycle()
    val view = LocalView.current
    DisposableEffect(allowCapture) {
        val window = (view.context as? ComponentActivity)?.window
        if (allowCapture) {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { }
    }
    SecureVaultTheme(themeMode = themeMode) {
        val light = MaterialTheme.colorScheme.background.luminance() > .5f
        SideEffect {
            (view.context as? ComponentActivity)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
        }
        when (gate) {
            VaultGate.Loading -> SplashScreen()
            VaultGate.NeedsSetup -> SetupFlow(onRestoreChosen = viewModel::setRestoreAfterSetup)
            VaultGate.Locked -> UnlockScreen()
            VaultGate.Unlocked -> MainShell(
                onLock = viewModel::lock,
                openRestore = restoreAfterSetup,
                onRestoreOpened = { viewModel.setRestoreAfterSetup(false) },
            )
        }
    }
}

private enum class SetupStep { Welcome, SecurityInfo, PrivacyInfo, Password }

@Composable
private fun SetupFlow(onRestoreChosen: (Boolean) -> Unit) {
    var step by rememberSaveable { mutableStateOf(SetupStep.Welcome) }
    // The info pages return to wherever they were opened from, so a half-typed password is not lost.
    var infoReturnsToPassword by rememberSaveable { mutableStateOf(false) }
    var restoring by rememberSaveable { mutableStateOf(false) }
    val leaveInfo = { step = if (infoReturnsToPassword) SetupStep.Password else SetupStep.Welcome }
    BackHandler(enabled = step != SetupStep.Welcome) {
        when (step) {
            SetupStep.SecurityInfo, SetupStep.PrivacyInfo -> leaveInfo()
            else -> step = SetupStep.Welcome
        }
    }
    when (step) {
        SetupStep.Welcome -> OnboardingScreen(
            onGetStarted = {
                restoring = false
                onRestoreChosen(false)
                step = SetupStep.Password
            },
            onRestore = {
                restoring = true
                onRestoreChosen(true)
                step = SetupStep.Password
            },
            onLearnAboutSecurity = {
                infoReturnsToPassword = false
                step = SetupStep.SecurityInfo
            },
            onPrivacyOverview = {
                infoReturnsToPassword = false
                step = SetupStep.PrivacyInfo
            },
        )
        SetupStep.SecurityInfo -> SecurityInfoScreen(
            kind = SecurityInfoKind.Security,
            onBack = leaveInfo,
        )
        SetupStep.PrivacyInfo -> SecurityInfoScreen(
            kind = SecurityInfoKind.Privacy,
            onBack = leaveInfo,
        )
        SetupStep.Password -> PasswordSetupScreen(
            restoring = restoring,
            onRestore = {
                restoring = true
                onRestoreChosen(true)
            },
            onBack = {
                onRestoreChosen(false)
                step = SetupStep.Welcome
            },
            onHowItWorks = {
                infoReturnsToPassword = true
                step = SetupStep.SecurityInfo
            },
        )
    }
}
