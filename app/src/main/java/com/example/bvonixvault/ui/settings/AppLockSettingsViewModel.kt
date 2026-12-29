package com.example.bvonixvault.ui.settings

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.data.preferences.VaultPreferences
import com.example.bvonixvault.ui.gate.AutoLockGuard
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class InstalledApp(val packageName: String, val label: String)

@HiltViewModel
class AppLockSettingsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val preferences: VaultPreferences,
    private val guard: AutoLockGuard,
    private val controller: com.example.bvonixvault.applock.AppLockController,
) : ViewModel() {
    /** What the lock service has seen. Used to show whether it is really running and noticing apps. */
    val diagnostics: StateFlow<com.example.bvonixvault.applock.AppLockDiagnostics> = controller.diagnostics

    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)

    /** Apps that have a launcher icon, which are the ones a person opens. Null while loading. */
    val apps: StateFlow<List<InstalledApp>?> = _apps.asStateFlow()

    val locked: StateFlow<Set<String>> = preferences.lockedApps.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptySet(),
    )

    init {
        viewModelScope.launch {
            _apps.value = withContext(Dispatchers.IO) { loadApps() }
        }
    }

    @Suppress("DEPRECATION")
    private fun loadApps(): List<InstalledApp> {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { (packageName, _) -> packageName != context.packageName }
            .distinctBy { it.first }
            .map { InstalledApp(it.first, it.second) }
            .sortedBy { it.label.lowercase() }
    }

    fun setLocked(packageName: String, locked: Boolean) {
        viewModelScope.launch { preferences.setAppLocked(packageName, locked) }
    }

    /** Android's settings screen moves this app to the background; don't auto-lock because of it. */
    fun expectExternalScreen() = guard.expectExternalScreen()
}
