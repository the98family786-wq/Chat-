package com.example.authentication

import android.app.Activity
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.database.SettingsDataStore
import com.example.firebase.DeviceSession
import com.example.firebase.FirebaseModule
import com.example.firebase.OperationType
import com.example.firebase.UserProfile
import com.example.firebase.handleFirestoreError
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class AuthRepository(
    private val context: Context,
    private val auth: FirebaseAuth = FirebaseModule.auth,
    private val db: FirebaseFirestore = FirebaseModule.firestore
) {
    private val settingsDataStore = SettingsDataStore(context.applicationContext)

    fun resolveWebClientId(): String? {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (resId == 0) return null
        return try {
            context.getString(resId).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun startPhoneVerification(
        activity: Activity,
        phoneNumber: String,
        onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
        onAutoVerified: (PhoneAuthCredential) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val formatted = phoneNumber.trim()
        if (!formatted.startsWith("+") || formatted.length < 8) {
            onFailure("Enter phone number in international format (e.g. +15551234567)")
            return
        }
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onAutoVerified(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.e(TAG, "Phone verification failed", e)
                onFailure(e.localizedMessage ?: "Phone authentication failed. Verify Phone Auth is enabled in Firebase Console.")
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(verificationId, token)
            }
        }
        val options = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(formatted)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .build()
        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    suspend fun signInWithPhoneCredential(credential: PhoneAuthCredential): Result<Unit> {
        return try {
            auth.signInWithCredential(credential).await()
            ensureInitialSetupForCurrentUser()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyOtp(verificationId: String, otpCode: String): Result<Unit> {
        if (otpCode.trim().length < 6) {
            return Result.failure(IllegalArgumentException("Enter the 6-digit OTP code"))
        }
        val credential = PhoneAuthProvider.getCredential(verificationId, otpCode.trim())
        return signInWithPhoneCredential(credential)
    }

    fun attemptAutoSignIn(
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        if (auth.currentUser != null) {
            onAuthSuccess()
            return
        }
        val clientId = resolveWebClientId() ?: run {
            onUnauthenticated()
            return
        }
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        scope.launch {
            try {
                val result = credentialManager.getCredential(context, request)
                val cred = result.credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    ensureInitialSetupForCurrentUser()
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    suspend fun signInWithGoogle(activity: Activity): Result<Unit> {
        val clientId = resolveWebClientId()
            ?: return Result.failure(
                IllegalStateException(
                    "Google Sign-In requires SHA-1 + Google provider enabled in Firebase Console and an updated google-services.json with oauth_client."
                )
            )
        val credentialManager = CredentialManager.create(activity)
        val option = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                ensureInitialSetupForCurrentUser()
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type returned."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        )
    }

    sealed interface ProfileLoadState {
        data object Loading : ProfileLoadState
        data object Missing : ProfileLoadState
        data class Loaded(val profile: UserProfile) : ProfileLoadState
        data class Error(val message: String) : ProfileLoadState
    }

    fun observeUserProfileState(uid: String): Flow<ProfileLoadState> = flow {
        if (uid.isBlank()) {
            emit(ProfileLoadState.Missing)
            return@flow
        }
        emit(ProfileLoadState.Loading)
        try {
            db.collection("users").document(uid)
                .snapshots()
                .collect { snap ->
                    if (!snap.exists()) {
                        emit(ProfileLoadState.Missing)
                    } else {
                        val profile = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        if (profile == null) emit(ProfileLoadState.Missing)
                        else emit(ProfileLoadState.Loaded(profile))
                    }
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid")
            emit(
                ProfileLoadState.Error(
                    e.localizedMessage
                        ?: "Unable to reach Cloud Firestore in project whatsapp-eacaf. Ensure Cloud Firestore is enabled and firestore.rules are deployed."
                )
            )
        }
    }

    suspend fun createOrUpdateProfile(
        displayName: String,
        username: String,
        about: String,
        photoUrl: String? = null
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("User not signed in"))
        val cleanName = displayName.trim().take(60)
        val cleanHandle = username.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_.]"), "")
            .take(32)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Display name cannot be empty"))
        if (cleanHandle.length < 3) return Result.failure(IllegalArgumentException("Username must be at least 3 characters"))

        val docRef = db.collection("users").document(user.uid)
        return try {
            // Check username uniqueness
            val existingWithHandle = db.collection("users")
                .whereEqualTo("username", cleanHandle)
                .get()
                .await()
            val takenByOther = existingWithHandle.documents.any { it.id != user.uid }
            if (takenByOther) {
                return Result.failure(IllegalArgumentException("Username @$cleanHandle is already taken"))
            }

            val snap = docRef.get().await()
            val fcmToken = try { FirebaseModule.messaging.token.await() } catch (_: Exception) { "" }
            if (!snap.exists()) {
                val the98Code = generateUniqueThe98Code()
                val profile = UserProfile(
                    userId = user.uid,
                    username = cleanHandle,
                    displayName = cleanName,
                    the98Code = the98Code,
                    photoUrl = photoUrl ?: (user.photoUrl?.toString() ?: ""),
                    about = about.trim().take(200).ifBlank { "Hey there! I am using THE98 CHAT." },
                    onlineStatus = "ONLINE",
                    showOnlineStatus = true,
                    showLastSeen = true,
                    fcmToken = fcmToken
                )
                docRef.set(profile.toCreateMap()).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "username" to cleanHandle,
                    "about" to about.trim().take(200).ifBlank { "Hey there! I am using THE98 CHAT." },
                    "onlineStatus" to "ONLINE",
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!photoUrl.isNullOrBlank()) updates["photoUrl"] = photoUrl
                if (fcmToken.isNotBlank()) updates["fcmToken"] = fcmToken
                docRef.update(updates).await()
            }

            // Store private PII strictly in owner-only subcollection
            val piiMap = mutableMapOf<String, Any?>(
                "userId" to user.uid,
                "phoneNumber" to user.phoneNumber?.take(32),
                "email" to user.email?.take(160),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            @Suppress("UNCHECKED_CAST")
            db.collection("users").document(user.uid)
                .collection("private").document("pii")
                .set(piiMap as Map<String, Any>)
                .await()

            ensureSettingsAndSession(user.uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun ensureInitialSetupForCurrentUser() {
        val user = auth.currentUser ?: return
        val docRef = db.collection("users").document(user.uid)
        try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                val fcmToken = try { FirebaseModule.messaging.token.await() } catch (_: Exception) { "" }
                val updates = mutableMapOf<String, Any>(
                    "onlineStatus" to "ONLINE",
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (fcmToken.isNotBlank()) updates["fcmToken"] = fcmToken
                docRef.update(updates).await()
                ensureSettingsAndSession(user.uid)
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun ensureSettingsAndSession(uid: String) {
        val settingsRef = db.collection("user_settings").document(uid)
        if (!settingsRef.get().await().exists()) {
            settingsRef.set(
                mapOf(
                    "userId" to uid,
                    "themeMode" to "SYSTEM",
                    "chatWallpaperId" to "classic_sand",
                    "notificationTone" to "the98_chime",
                    "dataSaverEnabled" to false,
                    "appLockEnabled" to false,
                    "biometricEnabled" to false,
                    "defaultDisappearingSeconds" to 0L,
                    "translationTargetLang" to "es",
                    "favouriteUids" to emptyList<String>(),
                    "archivedChatIds" to emptyList<String>(),
                    "mutedChatIds" to emptyList<String>(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        val sessionId = settingsDataStore.getOrCreateDeviceSessionId()
        val deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(90)
        db.collection("users").document(uid)
            .collection("sessions").document(sessionId)
            .set(
                mapOf(
                    "userId" to uid,
                    "deviceName" to deviceName,
                    "platform" to "Android ${Build.VERSION.RELEASE}",
                    "active" to true,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun updatePresence(online: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "onlineStatus" to if (online) "ONLINE" else "OFFLINE",
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        } catch (_: Exception) {
        }
    }

    fun observeDeviceSessions(uid: String): Flow<List<DeviceSession>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("sessions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DeviceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastActiveAt?.seconds ?: 0L }
                }
        )
    }

    suspend fun revokeDeviceSession(uid: String, sessionId: String): Result<Unit> {
        return try {
            db.collection("users").document(uid)
                .collection("sessions").document(sessionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/sessions/$sessionId")
            Result.failure(e)
        }
    }

    suspend fun signOut(onComplete: () -> Unit = {}) {
        withContext(NonCancellable) {
            try {
                updatePresence(online = false)
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Sign-out cleanup warning: ${e.message}")
            } finally {
                auth.signOut()
                onComplete()
            }
        }
    }

    private fun generateUniqueThe98Code(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val suffix = (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
        return "T98-$suffix"
    }

    companion object {
        private const val TAG = "AuthRepository"
    }
}
