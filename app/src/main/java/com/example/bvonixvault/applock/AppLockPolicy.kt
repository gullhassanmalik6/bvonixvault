package com.example.bvonixvault.applock

/** What to do when an app comes to the front. */
sealed interface AppLockAction {
    data object None : AppLockAction
    data class Lock(val packageName: String) : AppLockAction
}

/**
 * Decides when the lock screen is shown. It only ever sees which app is in front, as a package name.
 *
 * - A locked app that comes to the front asks to be unlocked.
 * - After it is unlocked it stays open while the user stays in it.
 * - Going to any other app, the home screen, or turning the screen off locks it again.
 * - System bars, the keyboard and the lock screen itself are ignored so they don't count as leaving.
 */
class AppLockPolicy(private val isIgnored: (String) -> Boolean) {
    private var locked: Set<String> = emptySet()
    private var unlocked: String? = null

    @Synchronized
    fun setLockedApps(apps: Set<String>) {
        locked = apps
        if (unlocked !in apps) unlocked = null
    }

    @Synchronized
    fun onForeground(packageName: String): AppLockAction {
        if (isIgnored(packageName)) return AppLockAction.None
        if (packageName in locked) {
            return if (packageName == unlocked) AppLockAction.None else AppLockAction.Lock(packageName)
        }
        unlocked = null
        return AppLockAction.None
    }

    @Synchronized
    fun markUnlocked(packageName: String) {
        if (packageName in locked) unlocked = packageName
    }

    @Synchronized
    fun onScreenOff() {
        unlocked = null
    }
}
