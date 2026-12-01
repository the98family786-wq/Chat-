package com.example.database

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.settingsDataStore by preferencesDataStore(name = "the98_preferences")

data class LocalAppPreferences(
    val themeMode: String = "SYSTEM",
    val chatWallpaperId: String = "classic_sand",
    val notificationTone: String = "the98_chime",
    val dataSaverEnabled: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val appLockPin: String = "",
    val translationTargetLang: String = "es",
    val deviceSessionId: String = ""
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CHAT_WALLPAPER = stringPreferencesKey("chat_wallpaper")
        val NOTIFICATION_TONE = stringPreferencesKey("notification_tone")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val BIOMETRIC = booleanPreferencesKey("biometric")
        val APP_LOCK_PIN = stringPreferencesKey("app_lock_pin")
        val TRANSLATION_LANG = stringPreferencesKey("translation_lang")
        val DEVICE_SESSION_ID = stringPreferencesKey("device_session_id")
    }

    val preferencesFlow: Flow<LocalAppPreferences> = context.settingsDataStore.data.map { prefs ->
        LocalAppPreferences(
            themeMode = prefs[Keys.THEME_MODE] ?: "SYSTEM",
            chatWallpaperId = prefs[Keys.CHAT_WALLPAPER] ?: "classic_sand",
            notificationTone = prefs[Keys.NOTIFICATION_TONE] ?: "the98_chime",
            dataSaverEnabled = prefs[Keys.DATA_SAVER] ?: false,
            appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC] ?: false,
            appLockPin = prefs[Keys.APP_LOCK_PIN] ?: "",
            translationTargetLang = prefs[Keys.TRANSLATION_LANG] ?: "es",
            deviceSessionId = prefs[Keys.DEVICE_SESSION_ID] ?: ""
        )
    }

    suspend fun getOrCreateDeviceSessionId(): String {
        var existing = ""
        context.settingsDataStore.edit { prefs ->
            existing = prefs[Keys.DEVICE_SESSION_ID] ?: ""
            if (existing.isBlank()) {
                existing = "dev_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                prefs[Keys.DEVICE_SESSION_ID] = existing
            }
        }
        return existing
    }

    suspend fun setThemeMode(mode: String) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setChatWallpaper(wallpaperId: String) {
        context.settingsDataStore.edit { it[Keys.CHAT_WALLPAPER] = wallpaperId }
    }

    suspend fun setNotificationTone(tone: String) {
        context.settingsDataStore.edit { it[Keys.NOTIFICATION_TONE] = tone }
    }

    suspend fun setDataSaver(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DATA_SAVER] = enabled }
    }

    suspend fun setAppLock(enabled: Boolean, biometric: Boolean, pin: String) {
        context.settingsDataStore.edit {
            it[Keys.APP_LOCK] = enabled
            it[Keys.BIOMETRIC] = biometric
            if (pin.isNotBlank()) it[Keys.APP_LOCK_PIN] = pin
        }
    }

    suspend fun setTranslationLanguage(langCode: String) {
        context.settingsDataStore.edit { it[Keys.TRANSLATION_LANG] = langCode }
    }
}
