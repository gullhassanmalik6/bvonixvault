package com.example.bvonixvault.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bvonixvault.applock.AppLockService
import com.example.bvonixvault.ui.components.InfoBanner
import com.example.bvonixvault.ui.components.Tone
import com.example.bvonixvault.ui.components.VaultPrimaryButton
import com.example.bvonixvault.ui.components.VaultTextField
import com.example.bvonixvault.ui.components.VaultTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** True when the user has turned the app lock service on in Android's Accessibility settings. */
fun isAppLockServiceOn(context: Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty()
    val component = ComponentName(context, AppLockService::class.java)
    return enabled.split(':').any {
        it.equals(component.flattenToString(), ignoreCase = true) ||
            it.equals(component.flattenToShortString(), ignoreCase = true)
    }
}

@Composable
fun AppLockScreen(
    onBack: () -> Unit,
    viewModel: AppLockSettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val locked by viewModel.locked.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    var serviceOn by remember { mutableStateOf(isAppLockServiceOn(context)) }
    var showAccessibilityConsent by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // Coming back from Android's settings, check again whether the service was turned on.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { serviceOn = isAppLockServiceOn(context) }

    Column(modifier = Modifier.fillMaxSize()) {
        VaultTopBar(title = "Lock other apps", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Choose apps, such as your gallery, that need your fingerprint, phone lock or master password " +
                            "every time they are opened.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (serviceOn) {
                        InfoBanner(
                            tone = Tone.Success,
                            text = "App lock is on. ${if (locked.isEmpty()) "Pick the apps to lock below." else "${locked.size} locked."}",
                        )
                    } else {
                        InfoBanner(
                            tone = Tone.Warning,
                            title = "One permission is needed",
                            text = "Android only lets an app react when another app opens through an Accessibility service. " +
                                "Turn on \"Secure Vault app lock\" in Accessibility settings. It can only see the name of the app " +
                                "that is in front. It can't read your screen, and the app has no internet access. " +
                                "If Android says the setting is restricted, open this app's info page, tap the three dots and choose Allow restricted settings.",
                        )
                        VaultPrimaryButton(
                            text = "Open Accessibility settings",
                            // Play policy: prominent disclosure + affirmative consent
                            // before sending the user to enable the service.
                            onClick = { showAccessibilityConsent = true },
                        )
                    }
                    if (serviceOn) {
                        InfoBanner(
                            tone = if (diagnostics.serviceRunning) Tone.Neutral else Tone.Warning,
                            title = "Check that it works",
                            text = buildString {
                                append(
                                    if (diagnostics.serviceRunning) {
                                        "The service is running."
                                    } else {
                                        "Android lists the service as on, but it isn't running. Switch it off and on again in Accessibility settings. " +
                                            "Some phones also stop it in battery settings, so set Secure Vault to Unrestricted or Not optimized there."
                                    },
                                )
                                append("\n")
                                append(
                                    diagnostics.lastAppSeen?.let { seen ->
                                        "Last app it saw: $seen (${if (diagnostics.lastAppIsLocked) "on your locked list" else "not on your locked list"})."
                                    } ?: "It hasn't seen another app yet. Open one of your locked apps, then come back here.",
                                )
                            },
                        )
                    }
                    InfoBanner(
                        text = "This keeps casual snoopers out. It can't stop someone who controls an unlocked phone, " +
                            "who could turn this service off, and it doesn't encrypt the other app's files.",
                    )
                    VaultTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = "Search apps",
                    )
                }
            }
            val list = apps
            if (list == null) {
                item {
                    CircularProgressIndicator(modifier = Modifier.padding(24.dp))
                }
            } else {
                val shown = list.filter { it.label.contains(query.trim(), ignoreCase = true) }
                // Locked apps first, then the rest alphabetically.
                val ordered = shown.sortedWith(compareByDescending<InstalledApp> { it.packageName in locked }.thenBy { it.label.lowercase() })
                items(ordered, key = { it.packageName }) { app ->
                    AppRow(
                        app = app,
                        checked = app.packageName in locked,
                        onCheckedChange = { viewModel.setLocked(app.packageName, it) },
                    )
                }
                if (ordered.isEmpty()) {
                    item {
                        Text(
                            "No apps match.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

    if (showAccessibilityConsent) {
        AlertDialog(
            onDismissRequest = { showAccessibilityConsent = false },
            title = { Text("Before you turn on app lock") },
            text = {
                Text(
                    "Secure Vault uses Android's Accessibility service for one thing only: " +
                        "noticing the name (package) of the app that comes to the front, so it can " +
                        "ask for your fingerprint, phone lock or master password before an app you " +
                        "chose to lock is used.\n\n" +
                        "It cannot read what is on your screen, what you type, or the contents of " +
                        "other apps. The name of the app in front is checked on this phone only, " +
                        "is not recorded as a history, and is never shared. Secure Vault has no " +
                        "internet permission, so nothing can be uploaded.\n\n" +
                        "App lock is optional. You can turn the service off at any time in " +
                        "Android's Accessibility settings.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAccessibilityConsent = false
                        viewModel.expectExternalScreen()
                        context.startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                ) { Text("I understand, continue") }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityConsent = false }) { Text("Not now") }
            },
        )
    }
}

@Composable
private fun AppRow(app: InstalledApp, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap()
            }.getOrNull()
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier.size(40.dp).clip(MaterialTheme.shapes.small),
            )
        } ?: Column(modifier = Modifier.size(40.dp)) {}
        Text(
            app.label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics {
                contentDescription = "Lock ${app.label}"
            },
        )
    }
}
