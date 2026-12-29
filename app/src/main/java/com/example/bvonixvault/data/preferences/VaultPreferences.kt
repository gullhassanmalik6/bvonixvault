package com.example.bvonixvault.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.bvonixvault.domain.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.vaultPreferences: DataStore<Preferences> by preferencesDataStore(
    name = "vault_preferences",
)

/**
 * Non-secret settings. They are read before the vault key is unwrapped, so
 * nothing in here may be sensitive.
 */
@Singleton
class VaultPreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val store = context.vaultPreferences

    val themeMode: Flow<ThemeMode> = store.data.map { preferences ->
        when (preferences[THEME_MODE]) {
            "light" -> ThemeMode.Light
            "dark" -> ThemeMode.Dark
            else -> ThemeMode.System
        }
    }

    val allowScreenCapture: Flow<Boolean> = store.data.map { preferences ->
        preferences[ALLOW_SCREEN_CAPTURE] == true
    }

    /** Minutes the app may stay in the background before it locks. 0 locks at once. -1 never locks. */
    val autoLockMinutes: Flow<Int> = store.data.map { preferences ->
        preferences[AUTO_LOCK_MINUTES] ?: DEFAULT_AUTO_LOCK_MINUTES
    }

    val clearClipboard: Flow<Boolean> = store.data.map { preferences ->
        preferences[CLEAR_CLIPBOARD] != false
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { preferences ->
            preferences[THEME_MODE] = when (mode) {
                ThemeMode.System -> "system"
                ThemeMode.Light -> "light"
                ThemeMode.Dark -> "dark"
            }
        }
    }

    suspend fun setAllowScreenCapture(allowed: Boolean) {
        store.edit { preferences ->
            preferences[ALLOW_SCREEN_CAPTURE] = allowed
        }
    }

    suspend fun setAutoLockMinutes(minutes: Int) {
        store.edit { preferences ->
            preferences[AUTO_LOCK_MINUTES] = minutes
        }
    }

    suspend fun setClearClipboard(enabled: Boolean) {
        store.edit { preferences ->
            preferences[CLEAR_CLIPBOARD] = enabled
        }
    }

    companion object {
        const val DEFAULT_AUTO_LOCK_MINUTES = 5
        const val CLIPBOARD_CLEAR_SECONDS = 30
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val ALLOW_SCREEN_CAPTURE = booleanPreferencesKey("allow_screen_capture")
        private val AUTO_LOCK_MINUTES = intPreferencesKey("auto_lock_minutes")
        private val CLEAR_CLIPBOARD = booleanPreferencesKey("clear_clipboard")
    }
}
