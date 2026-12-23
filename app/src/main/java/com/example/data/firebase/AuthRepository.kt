package com.example.data.firebase

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Handles Firebase Authentication for the user's own Firebase Spark project:
 * - Email/password for bank and city_admin staff/managers.
 * - Anonymous sign-in exclusively for submitting public counterfeit reports.
 * - Banknote scanning itself never requires login.
 */
class AuthRepository(
    private val context: Context,
    private val authProvider: () -> FirebaseAuth? = {
        if (FirebaseConfig.isConfigured(context)) FirebaseAuth.getInstance() else null
    },
    private val firestoreProvider: () -> FirebaseFirestore? = {
        FirebaseConfig.firestoreOrNull(context)
    }
) {
    val currentUser: FirebaseUser?
        get() = authProvider()?.currentUser

    fun observeAuthState(): Flow<FirebaseUser?> = callbackFlow {
        val auth = authProvider()
        if (auth == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val auth = authProvider()
                ?: return Result.failure(IllegalStateException("Firebase is not configured yet."))
            val res = auth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = res.user
                ?: return Result.failure(IllegalStateException("Sign-in succeeded without a user."))
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Step 1 of staff registration: creates the Email/Password Auth user and sends
     * a verification email. Does NOT write /users/{uid} yet because firestore.rules
     * requires request.auth.token.email_verified == true.
     */
    suspend fun createStaffAuthAndSendVerification(
        email: String,
        password: String
    ): Result<FirebaseUser> {
        return try {
            val auth = authProvider()
                ?: return Result.failure(IllegalStateException("Firebase is not configured yet."))
            val authResult = auth.createUserWithEmailAndPassword(email.trim(), password).await()
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Account creation returned no user."))
            user.sendEmailVerification().await()
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resendVerificationEmail(): Result<Unit> {
        return try {
            val user = authProvider()?.currentUser
                ?: return Result.failure(IllegalStateException("No signed-in user to verify."))
            user.sendEmailVerification().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Step 2 of staff registration: reloads the user, confirms email verification,
     * force-refreshes the ID token (so email_verified=true is present in request.auth.token),
     * and creates /users/{uid} forced to level="staff" and status="pending".
     */
    suspend fun completeVerifiedStaffRegistration(
        displayName: String,
        role: UserRole,
        officeId: String
    ): Result<UserProfileDoc> {
        return try {
            val auth = authProvider()
                ?: return Result.failure(IllegalStateException("Firebase is not configured yet."))
            val db = firestoreProvider()
                ?: return Result.failure(IllegalStateException("Firestore is not configured yet."))

            val user = auth.currentUser
                ?: return Result.failure(IllegalStateException("Please sign in first."))
            val trimmedName = displayName.trim()
            val trimmedOffice = officeId.trim()
            require(trimmedName.length in 1..120) { "Display name must be 1 to 120 characters." }
            require(trimmedOffice.isNotBlank()) { "Please select an office." }

            user.reload().await()
            val refreshedUser = auth.currentUser
                ?: return Result.failure(IllegalStateException("Session expired. Please sign in again."))
            if (!refreshedUser.isEmailVerified) {
                return Result.failure(
                    IllegalStateException("Your email is not verified yet. Open the link in your inbox, then tap again.")
                )
            }

            // Force refresh ID token so request.auth.token.email_verified is true in Firestore rules.
            refreshedUser.getIdToken(true).await()

            val tokenEmail = refreshedUser.email?.trim()
                ?: return Result.failure(IllegalStateException("Signed-in account has no email address."))

            val payload = FirestorePayloads.userRegistrationMap(
                uid = refreshedUser.uid,
                email = tokenEmail,
                displayName = trimmedName,
                role = role,
                officeId = trimmedOffice
            )
            db.collection("users").document(refreshedUser.uid).set(payload).await()

            Result.success(
                UserProfileDoc(
                    uid = refreshedUser.uid,
                    email = tokenEmail,
                    displayName = trimmedName,
                    role = role.wireValue,
                    level = UserLevel.STAFF.wireValue,
                    officeId = trimmedOffice,
                    status = UserStatus.PENDING.wireValue
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Signs in anonymously ONLY when a citizen submits a public report.
     * Reuses the existing signed-in user if one is already present.
     */
    suspend fun ensureSignedInForReport(): Result<FirebaseUser> {
        return try {
            val auth = authProvider()
                ?: return Result.failure(IllegalStateException("Firebase is not configured yet."))
            auth.currentUser?.let { return Result.success(it) }
            val res = auth.signInAnonymously().await()
            val user = res.user
                ?: return Result.failure(IllegalStateException("Anonymous sign-in returned no user."))
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun signOut() {
        authProvider()?.signOut()
    }
}
