package com.example.bvonixvault.applock

import android.content.Context
import android.view.inputmethod.InputMethodManager
import com.example.bvonixvault.data.preferences.VaultPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What the service has seen, so the settings screen can show whether the lock is really working. */
data class AppLockDiagnostics(
    val serviceRunning: Boolean = false,
    /** The last app other than this one that came to the front, and whether it is on the locked list. */
    val lastAppSeen: String? = null,
    val lastAppIsLocked: Boolean = false,
    val lastLockShownFor: String? = null,
)

/** Shared by the accessibility service and the lock screen, which run in the same process. */
@Singleton
class AppLockController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    preferences: VaultPreferences,
) {
    private val policy = AppLockPolicy(::isIgnored)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var lockedNow: Set<String> = emptySet()

    private val _diagnostics = MutableStateFlow(AppLockDiagnostics())
    val diagnostics: StateFlow<AppLockDiagnostics> = _diagnostics.asStateFlow()

    private val _unlocked = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Emits the package name whenever the lock screen is passed. */
    val unlocked: SharedFlow<String> = _unlocked.asSharedFlow()

    private val _lockScreenOpen = MutableStateFlow(false)

    /** True while the lock screen is in front, so the cover over the locked app can step aside. */
    val lockScreenOpen: StateFlow<Boolean> = _lockScreenOpen.asStateFlow()

    fun setLockScreenOpen(open: Boolean) {
        _lockScreenOpen.value = open
    }

    init {
        scope.launch {
            preferences.lockedApps.collect {
                lockedNow = it
                policy.setLockedApps(it)
            }
        }
    }

    fun onServiceRunning(running: Boolean) {
        _diagnostics.value = _diagnostics.value.copy(serviceRunning = running)
    }

    fun onForeground(packageName: String): AppLockAction {
        if (packageName != context.packageName) {
            _diagnostics.value = _diagnostics.value.copy(
                lastAppSeen = packageName,
                lastAppIsLocked = packageName in lockedNow,
            )
        }
        val action = policy.onForeground(packageName)
        if (action is AppLockAction.Lock) {
            _diagnostics.value = _diagnostics.value.copy(lastLockShownFor = packageName)
        }
        return action
    }

    fun markUnlocked(packageName: String) {
        policy.markUnlocked(packageName)
        _unlocked.tryEmit(packageName)
    }

    fun onScreenOff() = policy.onScreenOff()

    /** This app's own screens, the system bars and the keyboard never count as switching apps. */
    private fun isIgnored(packageName: String): Boolean {
        if (packageName == context.packageName || packageName in SYSTEM_PACKAGES) return true
        val methods = context.getSystemService(InputMethodManager::class.java)?.enabledInputMethodList.orEmpty()
        return methods.any { it.packageName == packageName }
    }

    private companion object {
        val SYSTEM_PACKAGES = setOf("android", "com.android.systemui")
    }
}
