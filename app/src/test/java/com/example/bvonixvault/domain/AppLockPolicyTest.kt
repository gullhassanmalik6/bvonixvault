package com.example.bvonixvault.domain

import com.example.bvonixvault.applock.AppLockAction
import com.example.bvonixvault.applock.AppLockPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLockPolicyTest {
    private val gallery = "com.example.gallery"
    private val other = "com.example.other"
    private val policy = AppLockPolicy { it == "com.android.systemui" || it == "com.example.keyboard" }
        .also { it.setLockedApps(setOf(gallery)) }

    @Test
    fun aLockedApp_asksToBeUnlocked() {
        assertEquals(AppLockAction.Lock(gallery), policy.onForeground(gallery))
    }

    @Test
    fun anUnlockedApp_staysOpenWhileTheUserStaysInIt() {
        policy.markUnlocked(gallery)
        assertEquals(AppLockAction.None, policy.onForeground(gallery))
        assertEquals(AppLockAction.None, policy.onForeground(gallery))
    }

    @Test
    fun leavingForAnotherApp_locksItAgain() {
        policy.markUnlocked(gallery)
        assertEquals(AppLockAction.None, policy.onForeground(other))
        assertEquals(AppLockAction.Lock(gallery), policy.onForeground(gallery))
    }

    @Test
    fun systemBarsAndTheKeyboard_doNotCountAsLeaving() {
        policy.markUnlocked(gallery)
        policy.onForeground("com.android.systemui")
        policy.onForeground("com.example.keyboard")
        assertEquals(AppLockAction.None, policy.onForeground(gallery))
    }

    @Test
    fun turningTheScreenOff_locksItAgain() {
        policy.markUnlocked(gallery)
        policy.onScreenOff()
        assertEquals(AppLockAction.Lock(gallery), policy.onForeground(gallery))
    }

    @Test
    fun anAppThatIsNotLocked_isNeverInterrupted() {
        assertEquals(AppLockAction.None, policy.onForeground(other))
    }

    @Test
    fun unlockingAnAppThatIsNotLocked_changesNothing() {
        policy.markUnlocked(other)
        assertEquals(AppLockAction.Lock(gallery), policy.onForeground(gallery))
    }

    @Test
    fun removingAnAppFromTheList_unlocksItForGood() {
        policy.markUnlocked(gallery)
        policy.setLockedApps(emptySet())
        assertEquals(AppLockAction.None, policy.onForeground(gallery))
        policy.setLockedApps(setOf(gallery))
        assertEquals(AppLockAction.Lock(gallery), policy.onForeground(gallery))
    }
}
