package com.example.util

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Handles Firebase Authentication exclusively via Google Sign-In using Jetpack Credential Manager.
 * Never uses anonymous or email/password auth.
 */
object FirebaseAuthManager {

    private const val TAG = "FirebaseAuthManager"

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _isSignedIn = MutableStateFlow(false)
    val isSignedIn: StateFlow<Boolean> = _isSignedIn.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _userId = MutableStateFlow<String?>(null)
    val userId: StateFlow<String?> = _userId.asStateFlow()

    private val _userEmail = MutableStateFlow<String?>(null)
    val userEmail: StateFlow<String?> = _userEmail.asStateFlow()

    private val _userDisplayName = MutableStateFlow<String?>(null)
    val userDisplayName: StateFlow<String?> = _userDisplayName.asStateFlow()

    private val _authStatusMessage = MutableStateFlow("Local Mode (Sign in with Google to Sync)")
    val authStatusMessage: StateFlow<String> = _authStatusMessage.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private var authStateListenerRegistered = false

    fun init(context: Context) {
        try {
            val auth = FirebaseAuth.getInstance()
            updateUserState(auth.currentUser)

            if (!authStateListenerRegistered) {
                authStateListenerRegistered = true
                auth.addAuthStateListener { firebaseAuth ->
                    updateUserState(firebaseAuth.currentUser)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseAuth initialization failed: ${e.message}")
            _authStatusMessage.value = "Local Mode (Cloud Auth Unavailable)"
        }
    }

    private fun updateUserState(user: FirebaseUser?) {
        _currentUser.value = user
        _userId.value = user?.uid
        _userEmail.value = user?.email
        _userDisplayName.value = user?.displayName
        _isSignedIn.value = user != null

        _authStatusMessage.value = if (user != null) {
            "Signed in as ${user.email ?: user.displayName ?: user.uid.take(8)}"
        } else {
            "Local Mode (Sign in with Google to Sync)"
        }
    }

    private fun resolveWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return context.getString(resId).takeIf { it.isNotBlank() }
    }

    /**
     * Attempts a silent sign-in for previously authorized returning Google accounts.
     * Fails quietly without prompting if no authorized credential exists.
     */
    suspend fun attemptSilentSignIn(activityContext: Context): Boolean {
        if (_currentUser.value != null) return true
        val webClientId = resolveWebClientId(activityContext) ?: return false

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(activityContext, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCredential).await()
                updateUserState(authResult.user)
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            false
        } catch (_: GetCredentialCancellationException) {
            false
        } catch (e: Exception) {
            Log.d(TAG, "Silent Google Sign-In unavailable: ${e.message}")
            false
        }
    }

    /**
     * Interactive Google Sign-In flow via Jetpack Credential Manager using GetSignInWithGoogleOption.
     * Must be invoked with an Activity context.
     */
    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> {
        if (_isSigningIn.value) {
            return Result.failure(IllegalStateException("Sign-in already in progress"))
        }

        val webClientId = resolveWebClientId(activityContext)
            ?: return Result.failure(IllegalStateException("Google Sign-In client ID not configured."))

        _isSigningIn.value = true
        _authError.value = null
        _authStatusMessage.value = "Signing in with Google..."

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val result = credentialManager.getCredential(activityContext, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCredential).await()
                val signedInUser = authResult.user
                    ?: throw IllegalStateException("Firebase Auth returned null user")
                updateUserState(signedInUser)
                Result.success(signedInUser)
            } else {
                val msg = "Unexpected credential type returned by Google Sign-In"
                _authError.value = msg
                _authStatusMessage.value = "Local Mode (Sign-in incomplete)"
                Result.failure(IllegalStateException(msg))
            }
        } catch (e: GetCredentialCancellationException) {
            // User dismissed the account picker — restore idle state quietly.
            updateUserState(FirebaseAuth.getInstance().currentUser)
            Result.failure(e)
        } catch (e: CancellationException) {
            updateUserState(FirebaseAuth.getInstance().currentUser)
            throw e
        } catch (e: NoCredentialException) {
            val msg = "No Google account found on this device. Add an account in Settings to sync."
            _authError.value = msg
            _authStatusMessage.value = "Local Mode (No Google Account)"
            Result.failure(e)
        } catch (e: GoogleIdTokenParsingException) {
            val msg = "Unable to verify Google Sign-In token."
            _authError.value = msg
            _authStatusMessage.value = "Sign-in token error"
            Log.e(TAG, msg, e)
            Result.failure(e)
        } catch (e: GetCredentialException) {
            val msg = e.errorMessage?.toString() ?: e.localizedMessage ?: "Google Sign-In failed"
            _authError.value = msg
            _authStatusMessage.value = "Local Mode (Sign-in failed)"
            Log.e(TAG, "CredentialManager error: $msg", e)
            Result.failure(e)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Google Sign-In failed"
            _authError.value = msg
            _authStatusMessage.value = "Local Mode (Sign-in failed)"
            Log.e(TAG, "Firebase Google Sign-In error: $msg", e)
            Result.failure(e)
        } finally {
            _isSigningIn.value = false
        }
    }

    /**
     * Signs out from Firebase Auth and clears Credential Manager state under NonCancellable.
     */
    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                FirebaseAuth.getInstance().signOut()
                val credentialManager = CredentialManager.create(context)
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Error clearing credential state during signOut: ${e.message}")
            } finally {
                _authError.value = null
                updateUserState(null)
            }
        }
    }

    fun clearError() {
        _authError.value = null
    }
}
