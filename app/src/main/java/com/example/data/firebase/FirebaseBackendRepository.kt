package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Firestore repository backed strictly by the provisioned named database (`R.string.firestore_database_id`).
 * Never self-authenticates; all writes require an active Google Sign-In UID via [requireUserId].
 */
class FirebaseBackendRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    // ------------------------------------------------------------------------
    // Offices (publicly readable; created by owner admin)
    // ------------------------------------------------------------------------

    fun observeOffices(typeFilter: OfficeType? = null): Flow<List<Office>> {
        val baseQuery: Query = if (typeFilter != null) {
            db.collection(COL_OFFICES).whereEqualTo("type", typeFilter.wireValue)
        } else {
            db.collection(COL_OFFICES)
        }
        return baseQuery.snapshots()
            .map { snapshot ->
                snapshot.toObjects(Office::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, COL_OFFICES)
                throw error
            }
    }

    suspend fun fetchOfficesOnce(typeFilter: OfficeType? = null): Result<List<Office>> = try {
        val baseQuery: Query = if (typeFilter != null) {
            db.collection(COL_OFFICES).whereEqualTo("type", typeFilter.wireValue)
        } else {
            db.collection(COL_OFFICES)
        }
        val snapshot = baseQuery.get().await()
        val list = snapshot.toObjects(Office::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.name.lowercase() }
        Result.success(list)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, COL_OFFICES)
        Result.failure(e)
    }

    suspend fun createOffice(name: String, type: OfficeType, city: String): Result<String> {
        val docRef = db.collection(COL_OFFICES).document()
        return try {
            requireUserId()
            val cleanName = name.trim()
            val cleanCity = city.trim()
            require(cleanName.length in 2..120) { "Office name must be 2-120 characters." }
            require(cleanCity.length in 2..80) { "City name must be 2-80 characters." }
            docRef.set(
                mapOf(
                    "name" to cleanName,
                    "type" to type.wireValue,
                    "city" to cleanCity,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // ------------------------------------------------------------------------
    // Staff Profiles (office-derived role, pending by default, manager approval)
    // ------------------------------------------------------------------------

    fun observeMyStaffProfile(): Flow<StaffProfile?> = flow {
        val uid = requireUserId()
        val path = "$COL_STAFF_PROFILES/$uid"
        emitAll(
            db.collection(COL_STAFF_PROFILES).document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(StaffProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Self-registers as pending `staff` in [office]. Role is derived from [office.type] and verified by rules.
     */
    suspend fun registerAsPendingStaff(fullName: String, office: Office): Result<Unit> {
        var docPath = COL_STAFF_PROFILES
        return try {
            val uid = requireUserId()
            val cleanName = fullName.trim()
            require(cleanName.length in 2..120) { "Full name must be 2-120 characters." }
            require(office.id.isNotBlank()) { "Please choose an office." }

            val docRef = db.collection(COL_STAFF_PROFILES).document(uid)
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "fullName" to cleanName,
                "role" to office.officeType.wireValue,
                "level" to StaffLevel.STAFF.wireValue,
                "status" to StaffStatus.PENDING.wireValue,
                "officeId" to office.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observePendingStaffForOffice(officeId: String): Flow<List<StaffProfile>> = flow {
        val uid = requireUserId()
        require(officeId.isNotBlank()) { "Office ID is required." }
        emitAll(
            db.collection(COL_STAFF_PROFILES)
                .whereEqualTo("officeId", officeId)
                .whereEqualTo("status", StaffStatus.PENDING.wireValue)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(StaffProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.fullName.lowercase() }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, COL_STAFF_PROFILES)
                    }
                    throw error
                }
        )
    }

    suspend fun reviewPendingStaff(targetUserId: String, newStatus: StaffStatus): Result<Unit> {
        var docPath = "$COL_STAFF_PROFILES/$targetUserId"
        return try {
            val uid = requireUserId()
            require(targetUserId != uid) { "You cannot approve or reject yourself." }
            require(newStatus == StaffStatus.ACTIVE || newStatus == StaffStatus.REJECTED) {
                "Status must be active or rejected."
            }
            val docRef = db.collection(COL_STAFF_PROFILES).document(targetUserId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to newStatus.wireValue,
                    "approvedBy" to uid,
                    "approvedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ------------------------------------------------------------------------
    // Reports (atomic 30s rate-limit batch + strict bank/city workflow)
    // ------------------------------------------------------------------------

    suspend fun submitReport(
        denomination: Int,
        serialNumber: String,
        lat: Double?,
        lng: Double?,
        locationText: String,
        notes: String,
        bankOfficeId: String,
        cityOfficeId: String
    ): Result<String> {
        var docPath = COL_REPORTS
        return try {
            val uid = requireUserId()
            require(denomination in listOf(10, 50, 100, 200)) { "Invalid denomination." }
            require(bankOfficeId.isNotBlank() && cityOfficeId.isNotBlank()) {
                "Please choose both a bank office and a city office."
            }

            val limitRef = db.collection(COL_REPORT_LIMITS).document(uid)
            val existingLimitSnap = limitRef.get().await()
            val previousCount = (existingLimitSnap.getLong("reportCount") ?: 0L)

            val reportRef = db.collection(COL_REPORTS).document()
            docPath = reportRef.path

            val reportPayload = mapOf<String, Any?>(
                "reporterUid" to uid,
                "denomination" to denomination,
                "serialNumber" to serialNumber.trim().take(64),
                "lat" to lat,
                "lng" to lng,
                "locationText" to locationText.trim().take(200),
                "notes" to notes.trim().take(1000),
                "bankOfficeId" to bankOfficeId,
                "cityOfficeId" to cityOfficeId,
                "status" to ReportStatus.SUBMITTED.wireValue,
                "bankOutcome" to BankOutcome.PENDING.wireValue,
                "bankNotes" to "",
                "cityNotes" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            if (existingLimitSnap.exists()) {
                batch.update(
                    limitRef,
                    mapOf(
                        "lastReportAt" to FieldValue.serverTimestamp(),
                        "reportCount" to (previousCount + 1L)
                    )
                )
            } else {
                batch.set(
                    limitRef,
                    mapOf(
                        "userId" to uid,
                        "lastReportAt" to FieldValue.serverTimestamp(),
                        "reportCount" to 1L
                    )
                )
            }
            batch.set(reportRef, reportPayload)
            batch.commit().await()
            Result.success(reportRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeReportsForOffice(officeId: String, officeType: OfficeType): Flow<List<CounterfeitReport>> = flow {
        val uid = requireUserId()
        val field = if (officeType == OfficeType.BANK) "bankOfficeId" else "cityOfficeId"
        emitAll(
            db.collection(COL_REPORTS)
                .whereEqualTo(field, officeId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CounterfeitReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, COL_REPORTS)
                    }
                    throw error
                }
        )
    }

    suspend fun bankVerifyReport(
        reportId: String,
        outcome: BankOutcome,
        bankNotes: String
    ): Result<Unit> {
        val docRef = db.collection(COL_REPORTS).document(reportId)
        return try {
            val uid = requireUserId()
            require(outcome == BankOutcome.GENUINE || outcome == BankOutcome.COUNTERFEIT) {
                "Bank outcome must be genuine or counterfeit."
            }
            // Genuine closes immediately; counterfeit advances to bank_verified.
            val nextStatus = if (outcome == BankOutcome.GENUINE) {
                ReportStatus.CLOSED
            } else {
                ReportStatus.BANK_VERIFIED
            }
            docRef.update(
                mapOf(
                    "status" to nextStatus.wireValue,
                    "bankOutcome" to outcome.wireValue,
                    "bankNotes" to bankNotes.trim().take(500),
                    "bankReviewedBy" to uid,
                    "bankReviewedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun cityUpdateReportStatus(
        reportId: String,
        newStatus: ReportStatus,
        cityNotes: String
    ): Result<Unit> {
        val docRef = db.collection(COL_REPORTS).document(reportId)
        return try {
            val uid = requireUserId()
            require(newStatus == ReportStatus.INVESTIGATING || newStatus == ReportStatus.CLOSED) {
                "City admin status must be investigating or closed."
            }
            docRef.update(
                mapOf(
                    "status" to newStatus.wireValue,
                    "cityNotes" to cityNotes.trim().take(500),
                    "cityUpdatedBy" to uid,
                    "cityUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    // ------------------------------------------------------------------------
    // Public City Alerts
    // ------------------------------------------------------------------------

    fun observeCityAlerts(cityOfficeId: String? = null): Flow<List<CityAlert>> {
        val baseQuery: Query = if (!cityOfficeId.isNullOrBlank()) {
            db.collection(COL_CITY_ALERTS).whereEqualTo("cityOfficeId", cityOfficeId)
        } else {
            db.collection(COL_CITY_ALERTS)
        }
        return baseQuery.snapshots()
            .map { snapshot ->
                snapshot.toObjects(CityAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, COL_CITY_ALERTS)
                throw error
            }
    }

    suspend fun publishCityAlert(
        cityOfficeId: String,
        title: String,
        message: String,
        severity: AlertSeverity
    ): Result<String> {
        val docRef = db.collection(COL_CITY_ALERTS).document()
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanMessage = message.trim()
            require(cleanTitle.length in 3..140) { "Alert title must be 3-140 characters." }
            require(cleanMessage.length in 5..1000) { "Alert message must be 5-1000 characters." }
            docRef.set(
                mapOf(
                    "cityOfficeId" to cityOfficeId,
                    "title" to cleanTitle,
                    "message" to cleanMessage,
                    "severity" to severity.wireValue,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    companion object {
        const val COL_OFFICES = "offices"
        const val COL_STAFF_PROFILES = "staffProfiles"
        const val COL_REPORTS = "reports"
        const val COL_REPORT_LIMITS = "reportLimits"
        const val COL_CITY_ALERTS = "cityAlerts"
    }
}
