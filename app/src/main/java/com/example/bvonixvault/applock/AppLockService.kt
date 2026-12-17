package com.example.bvonixvault.applock

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.gullhassanmalik.bvonixvault.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Notices when one of the locked apps comes to the front and covers it.
 *
 * This is an accessibility service because it is the only way Android lets an app react the moment
 * another app opens. It is configured to receive window-change events only and cannot read what is
 * on screen (see res/xml/app_lock_service.xml). All it learns is the name of the app in front.
 * Nothing from app lock is recorded or sent anywhere. Internet is only used if the user opts in
 * to Google Drive backups elsewhere in the app.
 *
 * The cover is a plain full-screen window that an accessibility service is allowed to draw, so it
 * appears at once and does not depend on the phone letting an app start screens from the background.
 * Its Unlock button, and the lock screen that opens behind it, ask for the fingerprint, the phone
 * lock or the master password.
 */
@AndroidEntryPoint
class AppLockService : AccessibilityService() {
    @Inject lateinit var controller: AppLockController

    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastLaunchAt = 0L
    private var screenOffReceiver: BroadcastReceiver? = null
    private var cover: View? = null
    private var coveredPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        controller.onServiceRunning(true)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                controller.onScreenOff()
                hideCover()
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(receiver, filter)
        }
        screenOffReceiver = receiver
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope.launch {
            controller.unlocked.collect { unlockedPackage ->
                if (unlockedPackage == coveredPackage) hideCover()
            }
        }
        scope.launch {
            // The cover sits above every app, including the lock screen, so it steps aside for it.
            controller.lockScreenOpen.collect { open -> if (open) hideCover() }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        when (val action = controller.onForeground(packageName)) {
            is AppLockAction.Lock -> {
                showCover(action.packageName)
                launchLockScreen(action.packageName)
            }
            AppLockAction.None -> {
                if (packageName == this.packageName) return
                // Any other app in front (not our own screens, the system bars or the keyboard) means
                // the user left the covered app.
                if (packageName != this.packageName && packageName != coveredPackage && coveredPackage != null) {
                    hideCover()
                }
            }
        }
    }

    private fun launchLockScreen(target: String) {
        val now = SystemClock.elapsedRealtime()
        // The lock screen takes a moment to appear; don't open it twice for the same app.
        if (now - lastLaunchAt < DEBOUNCE_MS) return
        lastLaunchAt = now
        runCatching { startActivity(AppLockActivity.intent(this, target)) }
    }

    private fun showCover(target: String) {
        if (cover != null && coveredPackage == target) return
        hideCover()
        val view = buildCover(target)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.OPAQUE,
        )
        runCatching {
            getSystemService(WindowManager::class.java).addView(view, params)
            cover = view
            coveredPackage = target
        }
    }

    private fun hideCover() {
        val view = cover ?: return
        cover = null
        coveredPackage = null
        runCatching { getSystemService(WindowManager::class.java).removeView(view) }
    }

    private fun buildCover(target: String): View {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val pm = packageManager
        @Suppress("DEPRECATION")
        val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(target, 0)).toString() }
            .getOrDefault(getString(R.string.app_lock_cover_default_label))
        val icon = runCatching { pm.getApplicationIcon(target) }.getOrNull()

        val root = object : FrameLayout(this) {
            // Back from the cover goes home instead of into the app hidden behind it.
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) performGlobalAction(GLOBAL_ACTION_HOME)
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        root.setBackgroundColor(0xFF0F172A.toInt())
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
        }
        if (icon != null) {
            column.addView(
                ImageView(this).apply { setImageDrawable(icon) },
                LinearLayout.LayoutParams(dp(72), dp(72)),
            )
        }
        column.addView(
            TextView(this).apply {
                text = getString(R.string.app_lock_cover_title, label)
                setTextColor(Color.WHITE)
                textSize = 22f
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, dp(8))
            },
        )
        column.addView(
            TextView(this).apply {
                setText(R.string.app_lock_cover_body)
                setTextColor(0xFFCBD5E1.toInt())
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(24))
            },
        )
        column.addView(
            Button(this).apply {
                setText(R.string.app_lock_cover_unlock)
                setOnClickListener { startActivity(AppLockActivity.intent(this@AppLockService, target)) }
            },
        )
        column.addView(
            Button(this).apply {
                setText(R.string.app_lock_cover_home)
                setOnClickListener { performGlobalAction(GLOBAL_ACTION_HOME) }
            },
        )
        root.addView(
            column,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )
        return root
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        shutDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    private fun shutDown() {
        hideCover()
        screenOffReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenOffReceiver = null
        controller.onServiceRunning(false)
        scope.cancel()
    }

    private companion object {
        const val DEBOUNCE_MS = 600L
    }
}
