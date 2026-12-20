package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Waits via AuthStateListener until FirebaseAuth has a synchronized non-null currentUser
 * (and matches [expectedUid] when provided). Removes the listener cleanly on completion/cancel.
 */
suspend fun awaitFirebaseAuthSync(
    auth: FirebaseAuth = FirebaseAuth.getInstance(),
    expectedUid: String? = null,
    timeoutMs: Long = 5_000L,
): FirebaseUser? {
    val immediate = auth.currentUser
    if (immediate != null && (expectedUid == null || immediate.uid == expectedUid)) {
        return immediate
    }
    return withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val listener = object : FirebaseAuth.AuthStateListener {
                override fun onAuthStateChanged(firebaseAuth: FirebaseAuth) {
                    val user = firebaseAuth.currentUser
                    if (user != null && (expectedUid == null || user.uid == expectedUid)) {
                        firebaseAuth.removeAuthStateListener(this)
                        if (cont.isActive) cont.resume(user)
                    }
                }
            }
            auth.addAuthStateListener(listener)
            cont.invokeOnCancellation {
                auth.removeAuthStateListener(listener)
            }
        }
    }
}

/**
 * Exchanges a Google ID token for a Firebase Auth credential, signs in via
 * FirebaseAuth.signInWithCredential, waits for AuthStateListener confirmation, and
 * ensures a valid ID token is cached before returning the signed-in FirebaseUser.
 */
suspend fun syncGoogleIdTokenWithFirebase(
    idToken: String,
    auth: FirebaseAuth = FirebaseAuth.getInstance(),
): FirebaseUser {
    require(idToken.isNotBlank()) { "Google ID token is empty." }

    val credential = GoogleAuthProvider.getCredential(idToken, null)
    val authResult = auth.signInWithCredential(credential).await()
    val signedInUser = authResult.user
        ?: auth.currentUser
        ?: throw IllegalStateException("Firebase sign-in completed without a valid user.")

    val syncedUser = awaitFirebaseAuthSync(auth = auth, expectedUid = signedInUser.uid)
        ?: throw IllegalStateException("FirebaseAuth state did not synchronize in time.")

    // Ensure the Firebase ID token is ready for immediate Firestore security-rule checks
    syncedUser.getIdToken(false).await()
    return syncedUser
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    val auth = FirebaseAuth.getInstance()
    val existingUser = auth.currentUser
    if (existingUser != null) {
        scope.launch {
            try {
                existingUser.getIdToken(false).await()
                onAuthSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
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
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                syncGoogleIdTokenWithFirebase(idToken = idToken, auth = auth)
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                syncGoogleIdTokenWithFirebase(idToken = idToken)
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun performSignOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    beforeSignOut: suspend () -> Unit = {},
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                beforeSignOut()
            } catch (_: Exception) {
            }
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                FirebaseAuth.getInstance().signOut()
                onSignOutComplete()
            }
        }
    }
}
