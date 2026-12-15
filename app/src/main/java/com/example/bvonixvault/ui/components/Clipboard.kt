package com.example.bvonixvault.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import com.example.bvonixvault.data.preferences.VaultPreferences

private val handler = Handler(Looper.getMainLooper())
private var pendingClear: Runnable? = null

/**
 * Copies [text] and marks the clip as sensitive so Android hides it from
 * the clipboard preview (Android 13 and later). If [clearAfterSeconds] is
 * set, the clip is replaced with an empty one after that delay, but only if
 * it is still ours. Clearing only runs while the app process is alive.
 */
fun copySensitive(context: Context, label: String, text: String, clearAfterSeconds: Int?) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    manager.setPrimaryClip(clip)
    pendingClear?.let { handler.removeCallbacks(it) }
    pendingClear = null
    if (clearAfterSeconds != null) {
        val runnable = Runnable {
            val current = manager.primaryClip
            val stillOurs = current != null && current.itemCount > 0 &&
                current.getItemAt(0).text?.toString() == text
            if (stillOurs) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    manager.clearPrimaryClip()
                } else {
                    manager.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
            pendingClear = null
        }
        pendingClear = runnable
        handler.postDelayed(runnable, clearAfterSeconds * 1000L)
    }
}

fun clipboardClearSeconds(enabled: Boolean): Int? =
    if (enabled) VaultPreferences.CLIPBOARD_CLEAR_SECONDS else null
