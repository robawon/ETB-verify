package com.example.presentation.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CloudIncidentReport
import com.example.data.firebase.CloudScanRecord
import com.example.data.firebase.CloudSyncRepository
import com.example.data.firebase.SharedAlertRecord
import com.example.data.firebase.buildCloudScanId
import com.example.data.local.IncidentReportEntity
import com.example.data.local.ScanRecordEntity
import com.example.data.repository.ScanRepository
import com.example.domain.model.HotspotZone
import com.example.domain.model.SerialDuplicateAlert
import com.example.domain.storage.deleteScanPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class CloudSyncViewModel(
    private val cloudRepo: CloudSyncRepository? = null,
    private val scanRepo: ScanRepository,
    private val currentUserId: String = "",
    private val displayName: String? = null,
    private val appContext: Context? = null
) : ViewModel() {

    val isCloudEnabled: Boolean = cloudRepo != null && currentUserId.isNotBlank()

    private val syncQueueMutex = Mutex()
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val pendingReportsCount: StateFlow<Int> = if (isCloudEnabled) {
        scanRepo.pendingIncidentsCount
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)
    } else {
        MutableStateFlow(0).asStateFlow()
    }

    val cloudScansState: StateFlow<UiState<List<CloudScanRecord>>> =
        if (isCloudEnabled) {
            cloudRepo!!.observeUserScans(currentUserId)
                .map<List<CloudScanRecord>, UiState<List<CloudScanRecord>>> { UiState.Success(it) }
                .catch { emit(UiState.Error(it.message ?: "Unable to sync scans")) }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = UiState.Loading
                )
        } else {
            MutableStateFlow<UiState<List<CloudScanRecord>>>(UiState.Success(emptyList())).asStateFlow()
        }

    val communityAlertsState: StateFlow<UiState<List<SharedAlertRecord>>> =
        if (isCloudEnabled) {
            cloudRepo!!.observeCommunityAlerts()
                .map<List<SharedAlertRecord>, UiState<List<SharedAlertRecord>>> { UiState.Success(it) }
                .catch { emit(UiState.Error(it.message ?: "Unable to load live alerts")) }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = UiState.Loading
                )
        } else {
            MutableStateFlow<UiState<List<SharedAlertRecord>>>(UiState.Success(emptyList())).asStateFlow()
        }

    val incidentsState: StateFlow<UiState<List<CloudIncidentReport>>> =
        if (isCloudEnabled) {
            cloudRepo!!.observeUserIncidents(currentUserId)
                .map<List<CloudIncidentReport>, UiState<List<CloudIncidentReport>>> { UiState.Success(it) }
                .catch { emit(UiState.Error(it.message ?: "Unable to load incident reports")) }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = UiState.Loading
                )
        } else {
            MutableStateFlow<UiState<List<CloudIncidentReport>>>(UiState.Success(emptyList())).asStateFlow()
        }

    val hotspots: StateFlow<List<HotspotZone>> = communityAlertsState
        .map { state ->
            when (state) {
                is UiState.Success -> CloudSyncRepository.computeHotspots(state.data)
                else -> emptyList()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val duplicateAlerts: StateFlow<List<SerialDuplicateAlert>> = communityAlertsState
        .map { state ->
            when (state) {
                is UiState.Success -> CloudSyncRepository.computeDuplicateAlerts(state.data)
                else -> emptyList()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val isAlertsLoading: StateFlow<Boolean> = communityAlertsState
        .map { it is UiState.Loading }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), isCloudEnabled)

    val alertsError: StateFlow<String?> = communityAlertsState
        .map { (it as? UiState.Error)?.message }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val cloudScansCount: StateFlow<Int> = cloudScansState
        .map { (it as? UiState.Success)?.data?.size ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val incidentsCount: StateFlow<Int> = if (isCloudEnabled) {
        incidentsState
            .map { (it as? UiState.Success)?.data?.size ?: 0 }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)
    } else {
        scanRepo.allIncidents
            .map { it.size }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)
    }

    val isCloudScansLoading: StateFlow<Boolean> = cloudScansState
        .map { it is UiState.Loading }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), isCloudEnabled)

    /**
     * Merges local Room scans (for instant offline availability & local photo paths)
     * with Firestore-synced scans (so history follows the user across devices).
     */
    val mergedScans: StateFlow<List<ScanRecordEntity>> = combine(
        scanRepo.allScans,
        cloudScansState
    ) { localScans, cloudState ->
        val cloudScans = (cloudState as? UiState.Success)?.data.orEmpty()
        if (cloudScans.isEmpty()) {
            localScans
        } else {
            val localByKey = localScans.associateBy {
                buildCloudScanId(it.timestamp, it.denomination, it.isGenuine)
            }
            val merged = mutableListOf<ScanRecordEntity>()
            val seenKeys = mutableSetOf<String>()

            localScans.forEach { local ->
                val key = buildCloudScanId(local.timestamp, local.denomination, local.isGenuine)
                if (seenKeys.add(key)) {
                    merged.add(local)
                }
            }

            cloudScans.forEach { cloud ->
                val ts = cloud.createdAt?.toDate()?.time ?: 0L
                val key = cloud.id.ifBlank { buildCloudScanId(ts, cloud.denomination, cloud.genuine) }
                if (!localByKey.containsKey(key) && seenKeys.add(key)) {
                    val photoPath = cloud.localPhotoPath
                        ?.takeIf { path -> path.isNotBlank() && File(path).exists() }
                        .orEmpty()
                    // Negative synthetic ID distinguishes cloud-only rows from Room auto-IDs
                    val syntheticId = -(key.hashCode().toLong().let { if (it == 0L) 1L else kotlin.math.abs(it) })
                    merged.add(
                        ScanRecordEntity(
                            id = syntheticId,
                            denomination = cloud.denomination,
                            isGenuine = cloud.genuine,
                            confidence = cloud.confidence.toFloat(),
                            serialNumber = cloud.serialNumber,
                            timestamp = if (ts > 0L) ts else System.currentTimeMillis(),
                            latitude = cloud.latitude,
                            longitude = cloud.longitude,
                            locationName = cloud.locationName,
                            defectsSummary = cloud.defectsSummary,
                            notes = cloud.notes,
                            imageUri = photoPath
                        )
                    )
                }
            }

            merged.sortedByDescending { it.timestamp }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        if (isCloudEnabled) {
            val repo = cloudRepo!!
            viewModelScope.launch {
                repo.ensureUserProfile(currentUserId, displayName).onFailure { err ->
                    _errorMessage.value = err.message ?: "Could not initialize cloud profile"
                }
                syncPendingIncidents()
            }
            registerNetworkRetryCallback()
        }
    }

    private fun registerNetworkRetryCallback() {
        val ctx = appContext ?: return
        try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    viewModelScope.launch {
                        syncPendingIncidents()
                    }
                }
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            connectivityManager = cm
            networkCallback = callback
        } catch (e: Exception) {
            Log.w("CloudSyncViewModel", "Unable to register network callback for offline queue", e)
        }
    }

    override fun onCleared() {
        super.onCleared()
        val cb = networkCallback
        if (cb != null) {
            try {
                connectivityManager?.unregisterNetworkCallback(cb)
            } catch (_: Exception) {
                // Ignore if already unregistered
            }
        }
        networkCallback = null
        connectivityManager = null
    }

    fun saveScan(entity: ScanRecordEntity) {
        viewModelScope.launch {
            scanRepo.saveScan(entity)
            val repo = cloudRepo
            if (isCloudEnabled && repo != null) {
                val result = repo.saveScan(currentUserId, entity)
                result.onFailure { err ->
                    _errorMessage.value = "Saved locally; cloud sync failed: ${err.message}"
                }
            }
        }
    }

    fun deleteScan(id: Long) {
        viewModelScope.launch {
            val repo = cloudRepo
            if (id > 0L) {
                val localScan = scanRepo.getScanById(id)
                scanRepo.deleteScan(id)
                localScan?.let {
                    deleteScanPhoto(it.imageUri)
                    if (isCloudEnabled && repo != null) {
                        val cloudId = buildCloudScanId(it.timestamp, it.denomination, it.isGenuine)
                        repo.deleteScan(currentUserId, cloudId).onFailure { err ->
                            _errorMessage.value = "Deleted locally; cloud delete failed: ${err.message}"
                        }
                    }
                }
            } else if (isCloudEnabled && repo != null) {
                val cloudMatch = (cloudScansState.value as? UiState.Success)?.data?.firstOrNull { cloud ->
                    val ts = cloud.createdAt?.toDate()?.time ?: 0L
                    val key = cloud.id.ifBlank { buildCloudScanId(ts, cloud.denomination, cloud.genuine) }
                    val syntheticId = -(key.hashCode().toLong().let { if (it == 0L) 1L else kotlin.math.abs(it) })
                    syntheticId == id
                }
                if (cloudMatch != null && cloudMatch.id.isNotBlank()) {
                    repo.deleteScan(currentUserId, cloudMatch.id).onFailure { err ->
                        _errorMessage.value = "Cloud delete failed: ${err.message}"
                    }
                }
            }
        }
    }

    suspend fun submitIncident(report: IncidentReportEntity): Result<String> {
        val queuedReport = report.copy(
            syncStatus = IncidentReportEntity.SYNC_STATUS_PENDING,
            syncAttempts = 0,
            lastSyncError = ""
        )
        val localId = scanRepo.reportIncident(queuedReport)
        val repo = cloudRepo
        if (!isCloudEnabled || repo == null) {
            _syncMessage.value = "Report saved on this device."
            return Result.success(localId.toString())
        }
        val result = repo.submitIncidentAndAlert(currentUserId, queuedReport)
        result.onSuccess {
            scanRepo.markIncidentSynced(localId)
            _syncMessage.value = "Report synced and shared as an anonymous community alert."
        }.onFailure { err ->
            scanRepo.markIncidentSyncFailed(localId, err.message ?: "Offline or network error")
            _syncMessage.value = "Saved offline — will auto-sync when back online."
        }
        return result
    }

    suspend fun syncPendingIncidents(notifyIfSynced: Boolean = true): Int {
        val repo = cloudRepo
        if (!isCloudEnabled || repo == null) return 0
        if (!syncQueueMutex.tryLock()) return 0
        var syncedCount = 0
        try {
            val pending = scanRepo.getPendingIncidents()
            if (pending.isEmpty()) return 0
            pending.forEach { report ->
                try {
                    val result = repo.submitIncidentAndAlert(currentUserId, report)
                    result.onSuccess {
                        scanRepo.markIncidentSynced(report.id)
                        syncedCount++
                    }.onFailure { err ->
                        scanRepo.markIncidentSyncFailed(report.id, err.message ?: "Retry failed")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    scanRepo.markIncidentSyncFailed(report.id, e.message ?: "Retry failed")
                }
            }
            if (notifyIfSynced && syncedCount > 0) {
                _syncMessage.value = "Auto-synced $syncedCount queued report(s) to the cloud."
            }
        } finally {
            syncQueueMutex.unlock()
        }
        return syncedCount
    }

    fun clearMessages() {
        _syncMessage.value = null
        _errorMessage.value = null
    }

    fun refreshCloudProfile() {
        if (_isBusy.value) return
        val repo = cloudRepo
        if (!isCloudEnabled || repo == null) {
            _syncMessage.value = "Local mode — scans are saved on this device."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val synced = syncPendingIncidents(notifyIfSynced = false)
                repo.ensureUserProfile(currentUserId, displayName)
                    .onSuccess {
                        _syncMessage.value = if (synced > 0) {
                            "Synced profile and uploaded $synced queued report(s)."
                        } else {
                            "Account synced with cloud."
                        }
                    }
                    .onFailure { err -> _errorMessage.value = err.message ?: "Sync failed" }
            } finally {
                _isBusy.value = false
            }
        }
    }

    suspend fun deleteAccountCloudAndLocalData(): Result<Unit> {
        _isBusy.value = true
        return try {
            val repo = cloudRepo
            if (isCloudEnabled && repo != null) {
                val cloudResult = repo.deleteAllUserData(currentUserId)
                if (cloudResult.isFailure) {
                    return cloudResult
                }
            }
            scanRepo.clearAllLocalData()
            Result.success(Unit)
        } finally {
            _isBusy.value = false
        }
    }
}
