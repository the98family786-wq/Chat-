package com.example.authentication

import android.app.Activity
import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.firebase.UserProfile
import com.google.firebase.auth.PhoneAuthCredential
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val phoneNumber: String = "",
    val otpCode: String = "",
    val verificationId: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val isCreatingProfile: Boolean = false,
    val displayName: String = "",
    val username: String = "",
    val about: String = "Hey there! I am using THE98 CHAT."
)

class AuthViewModel(
    private val repository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun updatePhoneNumber(value: String) {
        _uiState.update { it.copy(phoneNumber = value, errorMessage = null) }
    }

    fun updateOtpCode(value: String) {
        _uiState.update { it.copy(otpCode = value, errorMessage = null) }
    }

    fun updateProfileDraft(displayName: String? = null, username: String? = null, about: String? = null) {
        _uiState.update {
            it.copy(
                displayName = displayName ?: it.displayName,
                username = username ?: it.username,
                about = about ?: it.about,
                errorMessage = null
            )
        }
    }

    fun attemptAutoSignIn() {
        repository.attemptAutoSignIn(
            scope = viewModelScope,
            onAuthSuccess = {},
            onUnauthenticated = {}
        )
    }

    fun sendOtp(activity: Activity) {
        val phone = _uiState.value.phoneNumber
        _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
        repository.startPhoneVerification(
            activity = activity,
            phoneNumber = phone,
            onCodeSent = { verificationId, _ ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        verificationId = verificationId,
                        statusMessage = "OTP code sent to $phone"
                    )
                }
            },
            onAutoVerified = { credential ->
                signInWithCredential(credential)
            },
            onFailure = { message ->
                _uiState.update { it.copy(isLoading = false, errorMessage = message) }
            }
        )
    }

    fun verifyOtp() {
        val verificationId = _uiState.value.verificationId ?: return
        val otp = _uiState.value.otpCode
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.verifyOtp(verificationId, otp)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false, statusMessage = "Phone verified!") }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Invalid OTP")
                    }
                }
        }
    }

    private fun signInWithCredential(credential: PhoneAuthCredential) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.signInWithPhoneCredential(credential)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Verification failed")
                    }
                }
        }
    }

    fun signInWithGoogle(activity: Activity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.signInWithGoogle(activity)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                }
                .onFailure { e ->
                    val message = if (e is GetCredentialCancellationException) null
                    else e.localizedMessage ?: "Google Sign-In failed"
                    _uiState.update { it.copy(isLoading = false, errorMessage = message) }
                }
        }
    }

    fun saveInitialProfile(onDone: () -> Unit) {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.createOrUpdateProfile(
                displayName = state.displayName,
                username = state.username,
                about = state.about
            ).onSuccess {
                _uiState.update { it.copy(isLoading = false) }
                onDone()
            }.onFailure { e ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Failed to create profile")
                }
            }
        }
    }

    fun observeProfile(uid: String) = repository.observeUserProfile(uid)

    fun observeProfileState(uid: String) = repository.observeUserProfileState(uid)

    fun signOut() {
        viewModelScope.launch { repository.signOut() }
    }

    fun resetPhoneStep() {
        _uiState.update { it.copy(verificationId = null, otpCode = "", errorMessage = null, statusMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AuthViewModel(AuthRepository(context.applicationContext)) as T
        }
    }
}
