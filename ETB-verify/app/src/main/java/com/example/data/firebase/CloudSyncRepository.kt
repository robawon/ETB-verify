package com.example.data.firebase

import com.example.data.local.IncidentReportEntity
import com.example.data.local.ScanRecordEntity
import com.example.domain.model.HotspotZone
import com.example.domain.model.RiskLevel
import com.example.domain.model.SerialDuplicateAlert
import com.google.firebase.auth.FirebaseAuth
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Cloud sync repository backed by the app's named Firebase Firestore database.
 * All callers pass an authenticated user UID and a Firestore instance constructed
 * with R.string.firestore_database_id.
 */
class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User not authenticated")

    suspend fun ensureUserProfile(uid: String, displayName: String?): Result<Unit> {
        val path = "users/$uid"
        return try {
            val activeUid = requireUserId()
            require(activeUid == uid) { "Authenticated user mismatch" }
            val safeName = displayName?.trim()?.takeIf { it.isNotEmpty() }?.take(120) ?: "ETB Verify User"
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existingName = snapshot.getString("displayName").orEmpty()
                if (displayName != null && safeName != existingName) {
                    docRef.update(
                        mapOf(
                            "displayName" to safeName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    fun observeUserScans(uid: String): Flow<List<CloudScanRecord>> = callbackFlow {
        val path = "users/$uid/scans"
        val listener = db.collection("users")
            .document(uid)
            .collection("scans")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path, auth)
                    close(error)
                    return@addSnapshotListener
                }
                val records = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudScanRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                trySend(records)
            }
        awaitClose { listener.remove() }
    }

    fun observeUserIncidents(uid: String): Flow<List<CloudIncidentReport>> = callbackFlow {
        val path = "incident_reports"
        val listener = db.collection(path)
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path, auth)
                    close(error)
                    return@addSnapshotListener
                }
                val items = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(CloudIncidentReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                trySend(items)
            }
        awaitClose { listener.remove() }
    }

    fun observeCommunityAlerts(): Flow<List<SharedAlertRecord>> = callbackFlow {
        val path = "shared_alerts"
        val listener = db.collection(path)
            .whereEqualTo("visibility", "COMMUNITY")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path, auth)
                    close(error)
                    return@addSnapshotListener
                }
                val alerts = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(SharedAlertRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                trySend(alerts)
            }
        awaitClose { listener.remove() }
    }

    suspend fun saveScan(uid: String, entity: ScanRecordEntity): Result<String> {
        val scanId = buildCloudScanId(entity.timestamp, entity.denomination, entity.isGenuine)
        val path = "users/$uid/scans/$scanId"
        return try {
            val activeUid = requireUserId()
            require(activeUid == uid) { "Authenticated user mismatch" }
            val record = CloudScanRecord(
                userId = uid,
                denomination = entity.denomination,
                genuine = entity.isGenuine,
                confidence = entity.confidence.toDouble(),
                serialNumber = entity.serialNumber,
                latitude = entity.latitude,
                longitude = entity.longitude,
                locationName = entity.locationName,
                defectsSummary = entity.defectsSummary,
                notes = entity.notes,
                localPhotoPath = entity.imageUri.takeIf { it.isNotBlank() }
            )
            db.collection("users")
                .document(uid)
                .collection("scans")
                .document(scanId)
                .set(record.toCreateMap())
                .await()
            Result.success(scanId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteScan(uid: String, scanId: String): Result<Unit> {
        val path = "users/$uid/scans/$scanId"
        return try {
            val activeUid = requireUserId()
            require(activeUid == uid) { "Authenticated user mismatch" }
            db.collection("users")
                .document(uid)
                .collection("scans")
                .document(scanId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun submitIncidentAndAlert(uid: String, incident: IncidentReportEntity): Result<String> {
        val suffix = UUID.randomUUID().toString().replace("-", "").take(12)
        val reportId = "rpt_${incident.timestamp}_$suffix"
        val alertId = "alt_${incident.timestamp}_$suffix"
        val batchPath = "incident_reports/$reportId + shared_alerts/$alertId"
        return try {
            val activeUid = requireUserId()
            require(activeUid == uid) { "Authenticated user mismatch" }

            val report = CloudIncidentReport(
                userId = uid,
                denomination = incident.denomination,
                serialNumber = incident.serialNumber.trim(),
                riskLevel = sanitizeRiskLevel(incident.riskLevel),
                subCity = incident.subCity.trim().ifEmpty { "Unknown Area" },
                latitude = incident.latitude,
                longitude = incident.longitude,
                notes = incident.notes.trim(),
                anonymous = incident.isAnonymous,
                dispatched = true
            )

            // Community alert intentionally excludes private notes and user identity fields
            val alert = SharedAlertRecord(
                userId = uid,
                visibility = "COMMUNITY",
                denomination = incident.denomination,
                serialNumber = incident.serialNumber.trim(),
                subCity = incident.subCity.trim().ifEmpty { "Unknown Area" },
                riskLevel = sanitizeRiskLevel(incident.riskLevel),
                latitude = incident.latitude,
                longitude = incident.longitude
            )

            val batch = db.batch()
            batch.set(db.collection("incident_reports").document(reportId), report.toCreateMap())
            batch.set(db.collection("shared_alerts").document(alertId), alert.toCreateMap())
            batch.commit().await()
            Result.success(reportId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, batchPath, auth)
            Result.failure(e)
        }
    }

    /**
     * Deletes all Firestore documents owned by the authenticated user
     * (private scans, incident reports, authored community alerts, and profile).
     */
    suspend fun deleteAllUserData(uid: String): Result<Unit> {
        return try {
            val activeUid = requireUserId()
            require(activeUid == uid) { "Authenticated user mismatch" }

            val scansSnap = db.collection("users")
                .document(uid)
                .collection("scans")
                .get()
                .await()
            deleteRefsInChunks(scansSnap.documents.map { it.reference })

            val incidentsSnap = db.collection("incident_reports")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            deleteRefsInChunks(incidentsSnap.documents.map { it.reference })

            // Include visibility filter to satisfy the shared_alerts list security rule
            val alertsSnap = db.collection("shared_alerts")
                .whereEqualTo("visibility", "COMMUNITY")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            deleteRefsInChunks(alertsSnap.documents.map { it.reference })

            db.collection("users").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid", auth)
            Result.failure(e)
        }
    }

    private suspend fun deleteRefsInChunks(refs: List<com.google.firebase.firestore.DocumentReference>) {
        refs.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    companion object {
        private const val ADDIS_LAT = 9.0320
        private const val ADDIS_LNG = 38.7420

        fun computeHotspots(alerts: List<SharedAlertRecord>): List<HotspotZone> {
            if (alerts.isEmpty()) return emptyList()
            val grouped = alerts.groupBy {
                it.subCity.trim().ifEmpty { "Unknown Area" }.lowercase()
            }
            return grouped.entries.mapIndexed { idx, (_, group) ->
                val latest = group.maxByOrNull { it.createdAt?.toDate()?.time ?: 0L } ?: group.first()
                val avgLat = group.map { it.latitude }.average()
                val avgLng = group.map { it.longitude }.average()
                val areaName = latest.subCity.trim().ifEmpty { "Unknown Area" }
                val risk = when {
                    group.any { parseRiskLevel(it.riskLevel) == RiskLevel.HIGH } || group.size >= 4 -> RiskLevel.HIGH
                    group.any { parseRiskLevel(it.riskLevel) == RiskLevel.MEDIUM } || group.size >= 2 -> RiskLevel.MEDIUM
                    else -> RiskLevel.LOW
                }
                val topSerial = group
                    .map { it.serialNumber.trim() }
                    .filter { it.isNotEmpty() }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                val topDenom = group
                    .groupingBy { it.denomination }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key ?: latest.denomination
                val batchDesc = if (!topSerial.isNullOrEmpty()) {
                    "$topDenom ETB alerts • Serial $topSerial"
                } else {
                    "$topDenom ETB community warning (${group.size} report${if (group.size == 1) "" else "s"})"
                }
                val createdMs = latest.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                val slug = areaName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "zone_$idx" }

                HotspotZone(
                    id = "live_$slug",
                    nameEn = areaName,
                    nameAm = areaName,
                    risk = risk,
                    reportsCount = group.size,
                    batchDescription = batchDesc,
                    distanceKm = formatDistanceKm(ADDIS_LAT, ADDIS_LNG, avgLat, avgLng),
                    subCity = areaName,
                    timeAgo = formatTimeAgo(createdMs),
                    lat = avgLat,
                    lng = avgLng
                )
            }.sortedWith(
                compareByDescending<HotspotZone> {
                    when (it.risk) {
                        RiskLevel.HIGH -> 3
                        RiskLevel.MEDIUM -> 2
                        RiskLevel.LOW -> 1
                    }
                }.thenByDescending { it.reportsCount }
            )
        }

        fun computeDuplicateAlerts(alerts: List<SharedAlertRecord>): List<SerialDuplicateAlert> {
            return alerts
                .filter { it.serialNumber.trim().length >= 3 }
                .groupBy { it.serialNumber.trim().uppercase() }
                .filter { (_, list) -> list.size >= 2 }
                .map { (serial, list) ->
                    val denom = list.groupingBy { it.denomination }.eachCount().maxByOrNull { it.value }?.key
                        ?: list.first().denomination
                    val locations = list.map { it.subCity.trim().ifEmpty { "Unknown Area" } }.distinct()
                    val firstSeen = list.minOfOrNull { it.createdAt?.toDate()?.time ?: System.currentTimeMillis() }
                        ?: System.currentTimeMillis()
                    SerialDuplicateAlert(
                        serialNumber = serial,
                        denomination = denom,
                        occurrences = list.size,
                        locations = locations,
                        firstSeen = firstSeen,
                        isSyndicateRing = list.size >= 3 || locations.size >= 2
                    )
                }
                .sortedByDescending { it.occurrences }
        }

        private fun formatTimeAgo(timestampMs: Long): String {
            val diffMs = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
            val minutes = diffMs / 60_000L
            val hours = minutes / 60L
            val days = hours / 24L
            return when {
                minutes < 1 -> "Just now"
                minutes < 60 -> "${minutes}m ago"
                hours < 24 -> "${hours}h ago"
                days < 7 -> "${days}d ago"
                else -> "${days / 7}w ago"
            }
        }

        private fun formatDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return kotlin.math.round(r * c * 10.0) / 10.0
        }
    }
}
