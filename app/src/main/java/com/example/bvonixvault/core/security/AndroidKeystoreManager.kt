package com.example.bvonixvault.core.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.inject.Inject
import javax.inject.Singleton

data class KeystoreAvailability(
    val keystorePresent: Boolean,
    val strongBoxSupported: Boolean,
)

/**
 * Reports Android Keystore availability. It does not create a vault key.
 *
 * Hardware backing is not assumed. StrongBox is reported only from the
 * platform feature flag. A later enrollment step will read [android.security.keystore.KeyInfo]
 * for the actual security level of a generated key.
 */
@Singleton
class AndroidKeystoreManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun availability(): KeystoreAvailability {
        val present = try {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            true
        } catch (_: Exception) {
            false
        }
        val strongBox = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
        } else {
            false
        }
        return KeystoreAvailability(
            keystorePresent = present,
            strongBoxSupported = strongBox,
        )
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}
