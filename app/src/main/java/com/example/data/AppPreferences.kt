package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pulseChatDataStore by preferencesDataStore(name = "pulsechat_prefs")

enum class ThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): ThemeMode =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

class AppPreferences(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("selected_language")
    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyChatWallpaper = stringPreferencesKey("chat_wallpaper")
    private val keySoundMuted = booleanPreferencesKey("sound_effects_muted")
    private val keyVibrationEnabled = booleanPreferencesKey("vibration_enabled")
    private val keyNotificationTone = stringPreferencesKey("notification_tone")
    private val keyRingtone = stringPreferencesKey("ringtone_option")

    val languageCode: Flow<String> = context.pulseChatDataStore.data.map { prefs ->
        prefs[keyLanguage] ?: "ar"
    }

    val themeMode: Flow<ThemeMode> = context.pulseChatDataStore.data.map { prefs ->
        ThemeMode.fromCode(prefs[keyTheme])
    }

    val chatWallpaper: Flow<String> = context.pulseChatDataStore.data.map { prefs ->
        prefs[keyChatWallpaper] ?: "preset:emerald_mist"
    }

    val soundEffectsMuted: Flow<Boolean> = context.pulseChatDataStore.data.map { prefs ->
        prefs[keySoundMuted] ?: false
    }

    val vibrationEnabled: Flow<Boolean> = context.pulseChatDataStore.data.map { prefs ->
        prefs[keyVibrationEnabled] ?: true
    }

    val notificationTone: Flow<String> = context.pulseChatDataStore.data.map { prefs ->
        prefs[keyNotificationTone] ?: "horizon"
    }

    val ringtoneOption: Flow<String> = context.pulseChatDataStore.data.map { prefs ->
        prefs[keyRingtone] ?: "horizon_ring"
    }

    suspend fun setLanguage(code: String) {
        context.pulseChatDataStore.edit { prefs ->
            prefs[keyLanguage] = code
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.pulseChatDataStore.edit { prefs ->
            prefs[keyTheme] = mode.code
        }
    }

    suspend fun setChatWallpaper(value: String) {
        context.pulseChatDataStore.edit { prefs ->
            prefs[keyChatWallpaper] = value
        }
    }

    suspend fun setSoundEffectsMuted(muted: Boolean) {
        context.pulseChatDataStore.edit { prefs ->
            prefs[keySoundMuted] = muted
        }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        context.pulseChatDataStore.edit { prefs ->
            prefs[keyVibrationEnabled] = enabled
        }
    }

    suspend fun setNotificationTone(code: String) {
        context.pulseChatDataStore.edit { prefs ->
            prefs[keyNotificationTone] = code
        }
    }

    suspend fun setRingtoneOption(code: String) {
        context.pulseChatDataStore.edit { prefs ->
            prefs[keyRingtone] = code
        }
    }
}
