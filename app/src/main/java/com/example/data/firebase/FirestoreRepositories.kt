package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.data.local.PendingReportDao
import com.example.data.local.PendingReportEntity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

private const val TAG = "ETBFirestoreRepos"

private fun logFirestoreError(operation: String, path: String, error: Exception) {
    Log.e(TAG, "Firestore error op=$operation path=$path msg=${error.message}", error)
}

/**
 * Read-only access to active bank and city_admin offices (managed in Firebase Console).
 */
class OfficeRepository(
    private val context: Context,
    private val firestoreProvider: () -> FirebaseFirestore? = {
        FirebaseConfig.firestoreOrNull(context)
    }
) {
    fun observeActiveOffices(roleFilter: UserRole? = null): Flow<List<OfficeDoc>> = callbackFlow {
        val db = firestoreProvider()
        if (db == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        var query: Query = db.collection("offices").whereEqualTo("active", true)
        if (roleFilter != null) {
            query = query.whereEqualTo("type", roleFilter.wireValue)
        }
        val reg = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                logFirestoreError("LIST", "offices", error)
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.documents
                ?.mapNotNull { it.toObject(OfficeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun getOfficeById(officeId: String): Result<OfficeDoc?> = try {
        val db = firestoreProvider()
            ?: return Result.failure(IllegalStateException("Firestore is not configured yet."))
        if (officeId.isBlank()) return Result.success(null)
        val snap = db.collection("offices").document(officeId).get().await()
        val doc = snap.takeIf { it.exists() }
            ?.toObject(OfficeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        Result.success(doc)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFirestoreError("GET", "offices/$officeId", e)
        Result.failure(e)
    }
}

/**
 * User profiles and manager moderation (approve, reject, disable same-office staff).
 */
class UserProfileRepository(
    private val context: Context,
    private val firestoreProvider: () -> FirebaseFirestore? = {
        FirebaseConfig.firestoreOrNull(context)
    }
) {
    fun observeMyProfile(uid: String): Flow<UserProfileDoc?> = callbackFlow {
        val db = firestoreProvider()
        if (db == null || uid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = db.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logFirestoreError("GET", "users/$uid", error)
                    close(error)
                    return@addSnapshotListener
                }
                val profile = snapshot?.takeIf { it.exists() }
                    ?.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                trySend(profile)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Aligned 1:1 with firestore.rules `allow list` on /users:
     * must filter by both officeId and role matching the approved manager's profile.
     */
    fun observeOfficeUsers(officeId: String, role: UserRole): Flow<List<UserProfileDoc>> = callbackFlow {
        val db = firestoreProvider()
        if (db == null || officeId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("users")
            .whereEqualTo("officeId", officeId)
            .whereEqualTo("role", role.wireValue)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logFirestoreError("LIST", "users?officeId=$officeId", error)
                    close(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun updateDisplayName(uid: String, displayName: String): Result<Unit> = try {
        val db = firestoreProvider()
            ?: return Result.failure(IllegalStateException("Firestore is not configured yet."))
        val trimmed = displayName.trim()
        require(trimmed.length in 1..120) { "Display name must be 1 to 120 characters." }
        db.collection("users").document(uid).update(
            mapOf(
                "displayName" to trimmed,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFirestoreError("UPDATE", "users/$uid", e)
        Result.failure(e)
    }

    suspend fun setStaffStatus(targetUid: String, nextStatus: UserStatus): Result<Unit> = try {
        require(nextStatus in setOf(UserStatus.APPROVED, UserStatus.REJECTED, UserStatus.DISABLED)) {
            "Invalid manager status transition target: $nextStatus"
        }
        val db = firestoreProvider()
            ?: return Result.failure(IllegalStateException("Firestore is not configured yet."))
        db.collection("users").document(targetUid)
            .update(FirestorePayloads.userStatusUpdateMap(nextStatus))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFirestoreError("UPDATE", "users/$targetUid", e)
        Result.failure(e)
    }
}

/**
 * Counterfeit report repository with Room-backed offline queue ("waiting" -> "uploaded" / "failed").
 * Failed/rejected reports are retained in Room for retry so no report is silently lost.
 */
class CloudReportRepository(
    private val context: Context,
    private val pendingReportDao: PendingReportDao,
    private val authRepository: AuthRepository,
    private val firestoreProvider: () -> FirebaseFirestore? = {
        FirebaseConfig.firestoreOrNull(context)
    }
) {
    fun observeQueuedReports(): Flow<List<PendingReportEntity>> = pendingReportDao.observeAll()

    fun observeUnsyncedCount(): Flow<Int> = pendingReportDao.observeUnsyncedCount()

    /**
     * Always saves the report to Room first with syncStatus="waiting", then attempts
     * an atomic Firestore WriteBatch containing both /reports/{reportId} and
     * /reportRateLimits/{uid} referencing that exact reportId.
     */
    suspend fun queueAndSubmitReport(
        denomination: Int,
        serialNumber: String,
        confidence: Float,
        locationText: String,
        latitude: Double?,
        longitude: Double?,
        notes: String,
        bankOfficeId: String,
        cityOfficeId: String,
        scannedAtMs: Long
    ): Result<String> {
        val reportId = UUID.randomUUID().toString()
        val entity = PendingReportEntity(
            reportId = reportId,
            denomination = denomination,
            serialNumber = serialNumber.trim(),
            confidence = confidence.coerceIn(0f, 1f),
            locationText = locationText.trim(),
            latitude = latitude,
            longitude = longitude,
            notes = notes.trim(),
            bankOfficeId = bankOfficeId.trim(),
            cityOfficeId = cityOfficeId.trim(),
            scannedAt = scannedAtMs,
            queuedAt = System.currentTimeMillis(),
            syncStatus = PendingSyncStatus.WAITING
        )
        pendingReportDao.insert(entity)

        val uploadResult = uploadQueuedReport(entity)
        return if (uploadResult.isSuccess) {
            Result.success(reportId)
        } else {
            Result.failure(
                uploadResult.exceptionOrNull()
                    ?: IllegalStateException("Report saved offline as waiting.")
            )
        }
    }

    /**
     * Retries every "waiting" and "failed" report in Room order so rejected/offline
     * reports are never silently dropped.
     */
    suspend fun retryPendingReports(): Int {
        val queue = pendingReportDao.getRetryableReports()
        var uploadedCount = 0
        for (item in queue) {
            val res = uploadQueuedReport(item)
            if (res.isSuccess) uploadedCount++
        }
        return uploadedCount
    }

    private suspend fun uploadQueuedReport(entity: PendingReportEntity): Result<Unit> {
        val now = System.currentTimeMillis()
        return try {
            val db = firestoreProvider()
                ?: throw IllegalStateException("Firebase not configured; kept offline as waiting.")
            val user = authRepository.ensureSignedInForReport().getOrThrow()

            val reportRef = db.collection("reports").document(entity.reportId)
            val rateLimitRef = db.collection("reportRateLimits").document(user.uid)

            val batch = db.batch()
            batch.set(
                reportRef,
                FirestorePayloads.reportCreateMap(
                    reporterUid = user.uid,
                    denomination = entity.denomination,
                    serialNumber = entity.serialNumber,
                    confidence = entity.confidence,
                    locationText = entity.locationText,
                    latitude = entity.latitude,
                    longitude = entity.longitude,
                    notes = entity.notes,
                    bankOfficeId = entity.bankOfficeId,
                    cityOfficeId = entity.cityOfficeId,
                    scannedAtMs = entity.scannedAt
                )
            )
            batch.set(rateLimitRef, FirestorePayloads.rateLimitMap(entity.reportId))
            batch.commit().await()

            pendingReportDao.markUploaded(entity.reportId, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError("BATCH_CREATE", "reports/${entity.reportId}", e)
            pendingReportDao.markFailed(
                reportId = entity.reportId,
                error = e.message ?: e::class.java.simpleName,
                attemptedAt = now
            )
            Result.failure(e)
        }
    }

    fun observeMyReports(uid: String): Flow<List<ReportDoc>> =
        observeReportsFiltered("reporterUid", uid)

    fun observeBankReports(bankOfficeId: String): Flow<List<ReportDoc>> =
        observeReportsFiltered("bankOfficeId", bankOfficeId)

    fun observeCityReports(cityOfficeId: String): Flow<List<ReportDoc>> =
        observeReportsFiltered("cityOfficeId", cityOfficeId)

    private fun observeReportsFiltered(field: String, value: String): Flow<List<ReportDoc>> = callbackFlow {
        val db = firestoreProvider()
        if (db == null || value.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("reports")
            .whereEqualTo(field, value)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logFirestoreError("LIST", "reports?$field=$value", error)
                    close(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(ReportDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun bankVerifyReport(
        reportId: String,
        decision: BankDecision,
        bankNotes: String?,
        actorUid: String
    ): Result<Unit> = try {
        val db = firestoreProvider()
            ?: return Result.failure(IllegalStateException("Firestore is not configured yet."))
        val payload = FirestorePayloads.bankDecisionUpdateMap(decision, bankNotes, actorUid)
        db.collection("reports").document(reportId).update(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFirestoreError("UPDATE_BANK", "reports/$reportId", e)
        Result.failure(e)
    }

    suspend fun cityUpdateReport(
        reportId: String,
        nextStatus: ReportStatus,
        cityNotes: String?,
        actorUid: String
    ): Result<Unit> = try {
        require(nextStatus in setOf(ReportStatus.INVESTIGATING, ReportStatus.CLOSED)) {
            "City admin can only move reports to investigating or closed."
        }
        val db = firestoreProvider()
            ?: return Result.failure(IllegalStateException("Firestore is not configured yet."))
        val payload = FirestorePayloads.cityUpdateMap(nextStatus, cityNotes, actorUid)
        db.collection("reports").document(reportId).update(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFirestoreError("UPDATE_CITY", "reports/$reportId", e)
        Result.failure(e)
    }
}

/**
 * Public counterfeit alerts published by approved city_admin users for their cityOfficeId.
 */
class CloudAlertRepository(
    private val context: Context,
    private val firestoreProvider: () -> FirebaseFirestore? = {
        FirebaseConfig.firestoreOrNull(context)
    }
) {
    fun observeActiveAlerts(cityOfficeId: String? = null): Flow<List<AlertDoc>> = callbackFlow {
        val db = firestoreProvider()
        if (db == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        var query: Query = db.collection("alerts").whereEqualTo("active", true)
        if (!cityOfficeId.isNullOrBlank()) {
            query = query.whereEqualTo("cityOfficeId", cityOfficeId)
        }
        val reg = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                logFirestoreError("LIST", "alerts", error)
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.documents
                ?.mapNotNull { it.toObject(AlertDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun publishAlert(
        title: String,
        titleAm: String?,
        message: String,
        messageAm: String?,
        cityOfficeId: String,
        city: String,
        severity: AlertSeverity,
        denomination: Int?,
        relatedSerial: String?,
        createdByUid: String
    ): Result<String> = try {
        val db = firestoreProvider()
            ?: return Result.failure(IllegalStateException("Firestore is not configured yet."))
        val ref = db.collection("alerts").document()
        val payload = FirestorePayloads.alertCreateMap(
            title = title,
            titleAm = titleAm,
            message = message,
            messageAm = messageAm,
            cityOfficeId = cityOfficeId,
            city = city,
            severity = severity,
            denomination = denomination,
            relatedSerial = relatedSerial,
            active = true,
            createdByUid = createdByUid
        )
        ref.set(payload).await()
        Result.success(ref.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFirestoreError("CREATE", "alerts", e)
        Result.failure(e)
    }

    fun observeAlertsForCityOffice(cityOfficeId: String): Flow<List<AlertDoc>> = callbackFlow {
        val db = firestoreProvider()
        if (db == null || cityOfficeId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("alerts")
            .whereEqualTo("cityOfficeId", cityOfficeId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logFirestoreError("LIST_CITY", "alerts?cityOfficeId=$cityOfficeId", error)
                    close(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(AlertDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun updateAlert(
        alertId: String,
        title: String,
        titleAm: String?,
        message: String,
        messageAm: String?,
        severity: AlertSeverity,
        denomination: Int?,
        relatedSerial: String?,
        active: Boolean
    ): Result<Unit> = try {
        val db = firestoreProvider()
            ?: return Result.failure(IllegalStateException("Firestore is not configured yet."))
        val payload = FirestorePayloads.alertUpdateMap(
            title = title,
            titleAm = titleAm,
            message = message,
            messageAm = messageAm,
            severity = severity,
            denomination = denomination,
            relatedSerial = relatedSerial,
            active = active
        )
        db.collection("alerts").document(alertId).update(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFirestoreError("UPDATE", "alerts/$alertId", e)
        Result.failure(e)
    }

    suspend fun setAlertActive(alertId: String, active: Boolean): Result<Unit> = try {
        val db = firestoreProvider()
            ?: return Result.failure(IllegalStateException("Firestore is not configured yet."))
        db.collection("alerts").document(alertId).update(
            mapOf(
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFirestoreError("UPDATE", "alerts/$alertId", e)
        Result.failure(e)
    }
}
