package com.example.sync

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AutonomousTaskRunEntity
import com.example.data.MemoryEntity
import com.example.data.OfflineAgentConfigEntity
import com.example.services.DeviceTelemetrySnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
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

sealed interface SyncUiState<out T> {
    data object Loading : SyncUiState<Nothing>
    data class Success<T>(val data: T) : SyncUiState<T>
    data class Error(val message: String) : SyncUiState<Nothing>
}

class CrossDeviceSyncViewModel(
    private val repository: CrossDeviceSyncRepository,
    val currentUserId: String
) : ViewModel() {

    val workspaceState: StateFlow<SyncUiState<SyncedWorkspaceSnapshot>> = combine(
        repository.observeMemories(currentUserId),
        repository.observeAgentConfigs(currentUserId),
        repository.observeTaskRuns(currentUserId),
        repository.observeDevices(currentUserId)
    ) { memories, configs, runs, devices ->
        SyncedWorkspaceSnapshot(
            memories = memories,
            agentConfigs = configs,
            taskRuns = runs,
            devices = devices
        )
    }
        .map<SyncedWorkspaceSnapshot, SyncUiState<SyncedWorkspaceSnapshot>> { SyncUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing synced workspace", rootError)
            emit(SyncUiState.Error(rootError.message ?: "Failed to sync cloud workspace"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = SyncUiState.Loading
        )

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastStatus = MutableStateFlow<String?>(null)
    val lastStatus: StateFlow<String?> = _lastStatus.asStateFlow()

    fun syncNow(
        deviceId: String,
        telemetry: DeviceTelemetrySnapshot,
        activeAgentName: String,
        localMemories: List<MemoryEntity>,
        localConfigs: List<OfflineAgentConfigEntity>,
        localRuns: List<AutonomousTaskRunEntity>,
        onPullFromCloud: suspend (SyncedWorkspaceSnapshot) -> SyncTransferSummary,
        onComplete: (String) -> Unit
    ) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val deviceRes = repository.upsertDeviceHeartbeat(
                    userId = currentUserId,
                    deviceId = deviceId,
                    telemetry = telemetry,
                    activeAgentName = activeAgentName
                )
                deviceRes.exceptionOrNull()?.let { throw it }

                val pushedMem = repository.pushMemories(currentUserId, deviceId, localMemories).getOrThrow()
                val pushedCfg = repository.pushOfflineAgentConfigs(currentUserId, deviceId, localConfigs).getOrThrow()
                val pushedRuns = repository.pushTaskRuns(currentUserId, deviceId, localRuns).getOrThrow()

                val snapshot = (workspaceState.value as? SyncUiState.Success)?.data
                val pulledSummary = if (snapshot != null) {
                    onPullFromCloud(snapshot)
                } else {
                    SyncTransferSummary()
                }

                val summaryMsg = "Synced: ↑$pushedMem mem, ↑$pushedCfg cfg, ↑$pushedRuns runs" +
                    if (pulledSummary.memoriesTransferred + pulledSummary.configsTransferred + pulledSummary.runsTransferred > 0) {
                        " • ↓${pulledSummary.memoriesTransferred} mem, ↓${pulledSummary.configsTransferred} cfg, ↓${pulledSummary.runsTransferred} runs"
                    } else {
                        " • Up to date"
                    }
                _lastStatus.value = summaryMsg
                onComplete(summaryMsg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Cloud sync failed"
                _lastStatus.value = msg
                onComplete(msg)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun pullSnapshot(
        onPullFromCloud: suspend (SyncedWorkspaceSnapshot) -> SyncTransferSummary,
        onComplete: (String) -> Unit
    ) {
        val snapshot = (workspaceState.value as? SyncUiState.Success)?.data
        if (snapshot == null) {
            onComplete("Cloud snapshot still loading")
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val pulled = onPullFromCloud(snapshot)
                val msg = "Pulled ↓${pulled.memoriesTransferred} memories, ↓${pulled.configsTransferred} agent configs, ↓${pulled.runsTransferred} runs"
                _lastStatus.value = msg
                onComplete(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Pull failed"
                _lastStatus.value = msg
                onComplete(msg)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun removeRemoteDevice(deviceId: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val res = repository.deleteRemoteDocument(currentUserId, "devices", deviceId)
            onDone(if (res.isSuccess) "Removed device from cloud" else (res.exceptionOrNull()?.localizedMessage ?: "Failed to remove device"))
        }
    }

    private companion object {
        const val TAG = "CrossDeviceSyncVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
