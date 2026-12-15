package com.example.bvonixvault.di

import android.content.Context
import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.core.security.Argon2idDeriver
import com.example.bvonixvault.core.security.KdfParameters
import com.example.bvonixvault.data.local.FileVaultKeyRepository
import com.example.bvonixvault.data.local.SetAsideVaults
import com.example.bvonixvault.domain.repository.VaultKeyRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {
    @Provides
    @Singleton
    fun provideVaultKeyRepository(
        @ApplicationContext context: Context,
        cipher: AesGcmCipher,
        deriver: Argon2idDeriver,
    ): VaultKeyRepository {
        val directory = File(context.noBackupFilesDir, "vault-key")
        return FileVaultKeyRepository(
            keyFile = File(directory, "vault-key.bin"),
            cipher = cipher,
            deriver = deriver,
            parameters = KdfParameters.PRODUCTION,
        )
    }

    @Provides
    @Singleton
    fun provideSetAsideVaults(
        @ApplicationContext context: Context,
        cipher: AesGcmCipher,
        deriver: Argon2idDeriver,
    ): SetAsideVaults = SetAsideVaults(
        liveKeyDir = File(context.noBackupFilesDir, "vault-key"),
        liveDataDir = File(context.noBackupFilesDir, "vault-data"),
        base = File(context.noBackupFilesDir, "set-aside"),
        cipher = cipher,
        deriver = deriver,
        parameters = KdfParameters.PRODUCTION,
    )
}
