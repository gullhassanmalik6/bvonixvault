package com.example.bvonixvault

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SecureVaultApplication : Application() {
    @javax.inject.Inject lateinit var automatic: com.example.bvonixvault.data.drive.AutoBackup

    override fun onCreate() {
        super.onCreate()
        automatic.start()
    }
}
