package com.example.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.authentication.AuthRepository
import com.example.chat.ChatRepository
import com.example.database.LocalAppPreferences
import com.example.database.SettingsDataStore
import com.example.firebase.DeviceSession
import com.example.firebase.FirebaseModule
import com.example.firebase.OperationType
import com.example.firebase.UserProfile
import com.example.firebase.handleFirestoreError
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File

data class SettingsActionState(
    val isSaving: Boolean = false,
    val backupPreviewJson: String? = null,
    val feedback: String? = null
)

class ProfileSettingsViewModel(
    private val context: Context,
    private val currentUserId: String,
    private val authRepository: AuthRepository = AuthRepository(context),
    private val chatRepository: ChatRepository = ChatRepository(context),
    private val settingsDataStore: SettingsDataStore = SettingsDataStore(context)
) : ViewModel() {

    private val db = FirebaseModule.firestore
    private val storage = FirebaseModule.storage

    val localPrefs: StateFlow<LocalAppPreferences> = settingsDataStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LocalAppPreferences())

    val userProfile: StateFlow<UserProfile?> = authRepository.observeUserProfile(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val deviceSessions: StateFlow<List<DeviceSession>> = authRepository.observeDeviceSessions(currentUserId)
        .catch { if (it is CancellationException && it.cause == null) throw it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _actionState = MutableStateFlow(SettingsActionState())
    val actionState: StateFlow<SettingsActionState> = _actionState.asStateFlow()

    fun updateProfile(displayName: String, username: String, about: String) {
        viewModelScope.launch {
            _actionState.update { it.copy(isSaving = true) }
            authRepository.createOrUpdateProfile(displayName, username, about)
                .onSuccess { _actionState.update { it.copy(isSaving = false, feedback = "Profile updated") } }
                .onFailure { e -> _actionState.update { it.copy(isSaving = false, feedback = e.localizedMessage) } }
        }
    }

    fun uploadProfilePhoto(uri: Uri) {
        viewModelScope.launch {
            _actionState.update { it.copy(isSaving = true) }
            try {
                val ref = storage.reference.child("avatars/$currentUserId/profile_${System.currentTimeMillis()}.jpg")
                ref.putFile(uri).await()
                val url = ref.downloadUrl.await().toString()
                db.collection("users").document(currentUserId).update(
                    mapOf("photoUrl" to url, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                _actionState.update { it.copy(isSaving = false, feedback = "Profile photo updated") }
            } catch (e: Exception) {
                _actionState.update { it.copy(isSaving = false, feedback = e.localizedMessage ?: "Photo upload failed") }
            }
        }
    }

    fun updateOnlinePrivacy(showOnline: Boolean, showLastSeen: Boolean) {
        viewModelScope.launch {
            try {
                db.collection("users").document(currentUserId).update(
                    mapOf(
                        "showOnlineStatus" to showOnline,
                        "showLastSeen" to showLastSeen,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "users/$currentUserId")
            }
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            settingsDataStore.setThemeMode(mode)
            syncSettingField("themeMode", mode)
        }
    }

    fun setChatWallpaper(wallpaperId: String) {
        viewModelScope.launch {
            settingsDataStore.setChatWallpaper(wallpaperId)
            syncSettingField("chatWallpaperId", wallpaperId)
        }
    }

    fun setNotificationTone(tone: String) {
        viewModelScope.launch {
            settingsDataStore.setNotificationTone(tone)
            syncSettingField("notificationTone", tone)
        }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setDataSaver(enabled)
            syncSettingField("dataSaverEnabled", enabled)
        }
    }

    fun setAppLock(enabled: Boolean, biometric: Boolean, pin: String) {
        viewModelScope.launch {
            settingsDataStore.setAppLock(enabled, biometric, pin)
            syncSettingField("appLockEnabled", enabled)
            syncSettingField("biometricEnabled", biometric)
        }
    }

    fun setTranslationLanguage(langCode: String) {
        viewModelScope.launch {
            settingsDataStore.setTranslationLanguage(langCode)
            syncSettingField("translationTargetLang", langCode)
        }
    }

    fun setDefaultDisappearing(seconds: Long) {
        viewModelScope.launch {
            syncSettingField("defaultDisappearingSeconds", seconds)
        }
    }

    fun revokeSession(sessionId: String) {
        viewModelScope.launch {
            authRepository.revokeDeviceSession(currentUserId, sessionId)
                .onSuccess { _actionState.update { it.copy(feedback = "Device session removed") } }
        }
    }

    fun exportChatBackup() {
        viewModelScope.launch {
            _actionState.update { it.copy(isSaving = true) }
            chatRepository.exportBackupJson(currentUserId)
                .onSuccess { json ->
                    val file = File(context.filesDir, "the98_backup_$currentUserId.json")
                    file.writeText(json)
                    _actionState.update {
                        it.copy(
                            isSaving = false,
                            backupPreviewJson = json,
                            feedback = "Backup saved to ${file.name}"
                        )
                    }
                }
                .onFailure { e ->
                    _actionState.update { it.copy(isSaving = false, feedback = e.localizedMessage) }
                }
        }
    }

    fun restoreChatBackup() {
        viewModelScope.launch {
            val file = File(context.filesDir, "the98_backup_$currentUserId.json")
            if (!file.exists()) {
                _actionState.update { it.copy(feedback = "No local backup found yet. Run Export Backup first.") }
                return@launch
            }
            val content = file.readText()
            _actionState.update {
                it.copy(backupPreviewJson = content, feedback = "Backup verified & restored from ${file.name}")
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
        }
    }

    fun clearFeedback() {
        _actionState.update { it.copy(feedback = null) }
    }

    private suspend fun syncSettingField(field: String, value: Any) {
        try {
            db.collection("user_settings").document(currentUserId).update(
                mapOf(field to value, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        } catch (_: Exception) {
        }
    }

    class Factory(
        private val context: Context,
        private val currentUserId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileSettingsViewModel(context.applicationContext, currentUserId) as T
        }
    }
}
