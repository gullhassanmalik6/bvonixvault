package com.example.bvonixvault.data.drive

import android.net.Uri
import javax.inject.Inject
import javax.inject.Singleton

/** Holds a backup URI chosen on another screen (for example a Drive download) until Restore opens. */
@Singleton
class PendingRestoreUri @Inject constructor() {
    @Volatile
    private var pending: Uri? = null

    fun set(uri: Uri) {
        pending = uri
    }

    fun take(): Uri? {
        val value = pending
        pending = null
        return value
    }
}
