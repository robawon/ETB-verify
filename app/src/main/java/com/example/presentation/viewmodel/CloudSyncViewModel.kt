package com.example.presentation.viewmodel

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class CloudSyncViewModel(
    private val cloudRepo: CloudSyncRepository,
    private val scanRepo: ScanRepository,
    private val currentUserId: String,
    private val displayName: String?
) : ViewModel() {

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val cloudScansState: StateFlow<UiState<List<CloudScanRecord>>> =
        cloudRepo.observeUserScans(currentUserId)
            .map<List<CloudScanRecord>, UiState<List<CloudScanRecord>>> { UiState.Success(it) }
            .catch { emit(UiState.Error(it.message ?: "Unable to sync scans")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val communityAlertsState: StateFlow<UiState<List<SharedAlertRecord>>> =
        cloudRepo.observeCommunityAlerts()
            .map<List<SharedAlertRecord>, UiState<List<SharedAlertRecord>>> { UiState.Success(it) }
            .catch { emit(UiState.Error(it.message ?: "Unable to load live alerts")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val incidentsState: StateFlow<UiState<List<CloudIncidentReport>>> =
        cloudRepo.observeUserIncidents(currentUserId)
            .map<List<CloudIncidentReport>, UiState<List<CloudIncidentReport>>> { UiState.Success(it) }
            .catch { emit(UiState.Error(it.message ?: "Unable to load incident reports")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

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
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val alertsError: StateFlow<String?> = communityAlertsState
        .map { (it as? UiState.Error)?.message }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val cloudScansCount: StateFlow<Int> = cloudScansState
        .map { (it as? UiState.Success)?.data?.size ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val incidentsCount: StateFlow<Int> = incidentsState
        .map { (it as? UiState.Success)?.data?.size ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val isCloudScansLoading: StateFlow<Boolean> = cloudScansState
        .map { it is UiState.Loading }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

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
        viewModelScope.launch {
            cloudRepo.ensureUserProfile(currentUserId, displayName).onFailure { err ->
                _errorMessage.value = err.message ?: "Could not initialize cloud profile"
            }
        }
    }

    fun saveScan(entity: ScanRecordEntity) {
        viewModelScope.launch {
            scanRepo.saveScan(entity)
            val result = cloudRepo.saveScan(currentUserId, entity)
            result.onFailure { err ->
                _errorMessage.value = "Saved locally; cloud sync failed: ${err.message}"
            }
        }
    }

    fun deleteScan(id: Long) {
        viewModelScope.launch {
            if (id > 0L) {
                val localScan = scanRepo.getScanById(id)
                scanRepo.deleteScan(id)
                localScan?.let {
                    deleteScanPhoto(it.imageUri)
                    val cloudId = buildCloudScanId(it.timestamp, it.denomination, it.isGenuine)
                    cloudRepo.deleteScan(currentUserId, cloudId).onFailure { err ->
                        _errorMessage.value = "Deleted locally; cloud delete failed: ${err.message}"
                    }
                }
            } else {
                val cloudMatch = (cloudScansState.value as? UiState.Success)?.data?.firstOrNull { cloud ->
                    val ts = cloud.createdAt?.toDate()?.time ?: 0L
                    val key = cloud.id.ifBlank { buildCloudScanId(ts, cloud.denomination, cloud.genuine) }
                    val syntheticId = -(key.hashCode().toLong().let { if (it == 0L) 1L else kotlin.math.abs(it) })
                    syntheticId == id
                }
                if (cloudMatch != null && cloudMatch.id.isNotBlank()) {
                    cloudRepo.deleteScan(currentUserId, cloudMatch.id).onFailure { err ->
                        _errorMessage.value = "Cloud delete failed: ${err.message}"
                    }
                }
            }
        }
    }

    suspend fun submitIncident(report: IncidentReportEntity): Result<String> {
        scanRepo.reportIncident(report)
        val result = cloudRepo.submitIncidentAndAlert(currentUserId, report)
        result.onSuccess {
            _syncMessage.value = "Report synced and shared as an anonymous community alert."
        }.onFailure { err ->
            _errorMessage.value = "Saved locally; cloud upload failed: ${err.message}"
        }
        return result
    }

    fun clearMessages() {
        _syncMessage.value = null
        _errorMessage.value = null
    }

    fun refreshCloudProfile() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                cloudRepo.ensureUserProfile(currentUserId, displayName)
                    .onSuccess { _syncMessage.value = "Account synced with cloud." }
                    .onFailure { err -> _errorMessage.value = err.message ?: "Sync failed" }
            } finally {
                _isBusy.value = false
            }
        }
    }

    suspend fun deleteAccountCloudAndLocalData(): Result<Unit> {
        _isBusy.value = true
        return try {
            val cloudResult = cloudRepo.deleteAllUserData(currentUserId)
            if (cloudResult.isFailure) {
                return cloudResult
            }
            scanRepo.clearAllLocalData()
            Result.success(Unit)
        } finally {
            _isBusy.value = false
        }
    }
}
