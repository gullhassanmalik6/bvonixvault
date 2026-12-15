package com.example.bvonixvault.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import javax.crypto.Cipher

/** Why a fingerprint check ended without a success. */
enum class BiometricFailure { Cancelled, Lockout, Other }

/** Finds the activity behind a Compose context, which the system prompt needs. */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/** Remembers how to show the system fingerprint prompt from the current screen. */
@Composable
fun rememberBiometricPrompter(): BiometricPrompter {
    val context = LocalContext.current
    return BiometricPrompter(context)
}

class BiometricPrompter(private val context: Context) {
    /**
     * Shows the system fingerprint prompt, tied to [cipher]. The cipher can be used only if the
     * check succeeds, and [onSuccess] gets it back. Nothing is shown below Android 11.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun authenticate(
        cipher: Cipher,
        title: String,
        subtitle: String?,
        negativeLabel: String,
        onSuccess: (Cipher) -> Unit,
        onFailure: (BiometricFailure) -> Unit,
    ) {
        val activity = context.findActivity()
        if (activity == null) {
            onFailure(BiometricFailure.Other)
            return
        }
        val executor = activity.mainExecutor
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .setNegativeButton(negativeLabel, executor) { _, _ -> onFailure(BiometricFailure.Cancelled) }
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(
            BiometricPrompt.CryptoObject(cipher),
            CancellationSignal(),
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val unlocked = result.cryptoObject?.cipher
                    if (unlocked != null) onSuccess(unlocked) else onFailure(BiometricFailure.Other)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    onFailure(
                        when (errorCode) {
                            BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                            BiometricPrompt.BIOMETRIC_ERROR_CANCELED,
                            -> BiometricFailure.Cancelled
                            BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT,
                            BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT,
                            -> BiometricFailure.Lockout
                            else -> BiometricFailure.Other
                        },
                    )
                }
            },
        )
    }

    /**
     * Shows the system prompt that accepts a fingerprint or the phone's own screen lock (PIN, pattern
     * or password). Nothing is tied to a key; it only answers "is this the phone's owner?".
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun authenticateOwner(
        title: String,
        subtitle: String?,
        onSuccess: () -> Unit,
        onFailure: (BiometricFailure) -> Unit,
    ) {
        val activity = context.findActivity()
        if (activity == null) {
            onFailure(BiometricFailure.Other)
            return
        }
        val executor = activity.mainExecutor
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()
        prompt.authenticate(
            CancellationSignal(),
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    onFailure(
                        when (errorCode) {
                            BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                            BiometricPrompt.BIOMETRIC_ERROR_CANCELED,
                            -> BiometricFailure.Cancelled
                            BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT,
                            BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT,
                            -> BiometricFailure.Lockout
                            else -> BiometricFailure.Other
                        },
                    )
                }
            },
        )
    }}
