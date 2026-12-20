package com.example.sync

import android.content.Context
import com.example.R
import com.example.data.AutonomousTaskRunEntity
import com.example.data.MemoryEntity
import com.example.data.OfflineAgentConfigEntity
import com.example.data.OfflineCacheRepository
import com.example.services.DeviceTelemetrySnapshot
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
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

class CrossDeviceSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun userRoot(userId: String) = db.collection("users").document(userId)

    fun observeMemories(userId: String): Flow<List<SyncedMemoryDoc>> =
        observeSubcollection(userId, "memories", SyncedMemoryDoc::class.java)

    fun observeAgentConfigs(userId: String): Flow<List<SyncedAgentConfigDoc>> =
        observeSubcollection(userId, "agent_configs", SyncedAgentConfigDoc::class.java)

    fun observeTaskRuns(userId: String): Flow<List<SyncedTaskRunDoc>> =
        observeSubcollection(userId, "task_runs", SyncedTaskRunDoc::class.java)

    fun observeDevices(userId: String): Flow<List<SyncedDeviceDoc>> =
        observeSubcollection(userId, "devices", SyncedDeviceDoc::class.java)

    private fun <T : Any> observeSubcollection(
        userId: String,
        subcollection: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch; refusing cross-user listener." }
        val path = "users/$userId/$subcollection"
        emitAll(
            userRoot(userId).collection(subcollection)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertDeviceHeartbeat(
        userId: String,
        deviceId: String,
        telemetry: DeviceTelemetrySnapshot,
        activeAgentName: String,
        appVersion: String = "1.0"
    ): Result<Unit> {
        val safeDeviceId = SyncIdHelper.sanitizeId(deviceId, "android_device").take(64)
        val docPath = "users/$userId/devices/$safeDeviceId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val ref = userRoot(uid).collection("devices").document(safeDeviceId)
            val existing = ref.get().await()

            val deviceLabel = telemetry.deviceLabel.trim().ifBlank { "Android Device" }.take(100)
            val androidVer = telemetry.androidVersion.trim().ifBlank { "Android" }.take(40)
            val battery = telemetry.batteryPct.coerceIn(-1, 100).toLong()
            val net = telemetry.networkLabel.trim().ifBlank { "Offline" }.take(32)
            val ver = appVersion.trim().ifBlank { "1.0" }.take(32)
            val agent = activeAgentName.trim().ifBlank { "Orchestrator" }.take(80)

            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "deviceLabel" to deviceLabel,
                        "androidVersion" to androidVer,
                        "batteryPercent" to battery,
                        "networkType" to net,
                        "appVersion" to ver,
                        "activeAgentName" to agent,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "deviceLabel" to deviceLabel,
                        "androidVersion" to androidVer,
                        "batteryPercent" to battery,
                        "networkType" to net,
                        "appVersion" to ver,
                        "activeAgentName" to agent,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun pushMemories(
        userId: String,
        deviceId: String,
        memories: List<MemoryEntity>
    ): Result<Int> {
        val safeDeviceId = SyncIdHelper.sanitizeId(deviceId, "android_device").take(64)
        var lastPath = "users/$userId/memories"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            var count = 0
            for (mem in memories.take(60)) {
                val title = mem.title.trim().take(160)
                val content = mem.content.trim().take(4000)
                if (title.isEmpty() || content.isEmpty()) continue
                val docId = SyncIdHelper.memoryDocId(mem)
                val ref = userRoot(uid).collection("memories").document(docId)
                lastPath = ref.path
                val existing = ref.get().await()
                val category = mem.category.trim().ifBlank { "LONG_TERM" }.take(40)
                val tags = mem.tags.trim().take(300)
                val importance = mem.importance.coerceIn(1, 5).toLong()

                if (existing.exists()) {
                    ref.update(
                        mapOf(
                            "title" to title,
                            "content" to content,
                            "category" to category,
                            "tags" to tags,
                            "importance" to importance,
                            "sourceDeviceId" to safeDeviceId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    ref.set(
                        mapOf(
                            "title" to title,
                            "content" to content,
                            "category" to category,
                            "tags" to tags,
                            "importance" to importance,
                            "sourceDeviceId" to safeDeviceId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                count++
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, lastPath)
            Result.failure(e)
        }
    }

    suspend fun pushOfflineAgentConfigs(
        userId: String,
        deviceId: String,
        configs: List<OfflineAgentConfigEntity>
    ): Result<Int> {
        val safeDeviceId = SyncIdHelper.sanitizeId(deviceId, "android_device").take(64)
        var lastPath = "users/$userId/agent_configs"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            var count = 0
            for (cfg in configs.take(40)) {
                val agentId = cfg.agentId.trim().take(80)
                val agentName = cfg.agentName.trim().take(120)
                val role = cfg.role.trim().take(120)
                val prompt = cfg.systemPrompt.trim().take(6000)
                val checksum = cfg.checksumSha256.trim().take(128)
                if (agentId.isEmpty() || agentName.isEmpty() || role.isEmpty() || prompt.isEmpty() || checksum.isEmpty()) {
                    continue
                }
                val docId = SyncIdHelper.configDocId(agentId, checksum)
                val ref = userRoot(uid).collection("agent_configs").document(docId)
                lastPath = ref.path
                val existing = ref.get().await()
                val toolsCsv = OfflineCacheRepository.jsonArrayToCsv(cfg.allowedToolsJson).take(500)
                val desc = cfg.description.trim().take(600)
                val icon = cfg.iconKey.trim().ifBlank { "sparkles" }.take(40)
                val version = cfg.version.coerceIn(1, 10000).toLong()
                val temp = cfg.temperature.toDouble().coerceIn(0.0, 2.0)
                val maxTokens = cfg.maxTokens.coerceIn(64, 65536).toLong()
                val timeout = cfg.timeoutSeconds.coerceIn(1, 600).toLong()
                val retries = cfg.maxRetries.coerceIn(0, 10).toLong()

                if (existing.exists()) {
                    ref.update(
                        mapOf(
                            "agentName" to agentName,
                            "version" to version,
                            "role" to role,
                            "description" to desc,
                            "systemPrompt" to prompt,
                            "iconKey" to icon,
                            "allowedToolsCsv" to toolsCsv,
                            "temperature" to temp,
                            "maxTokens" to maxTokens,
                            "timeoutSeconds" to timeout,
                            "maxRetries" to retries,
                            "streamingEnabled" to cfg.streamingEnabled,
                            "pinnedOffline" to cfg.isPinnedOffline,
                            "checksumSha256" to checksum,
                            "sourceDeviceId" to safeDeviceId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    ref.set(
                        mapOf(
                            "agentId" to agentId,
                            "agentName" to agentName,
                            "version" to version,
                            "role" to role,
                            "description" to desc,
                            "systemPrompt" to prompt,
                            "iconKey" to icon,
                            "allowedToolsCsv" to toolsCsv,
                            "temperature" to temp,
                            "maxTokens" to maxTokens,
                            "timeoutSeconds" to timeout,
                            "maxRetries" to retries,
                            "streamingEnabled" to cfg.streamingEnabled,
                            "pinnedOffline" to cfg.isPinnedOffline,
                            "checksumSha256" to checksum,
                            "sourceDeviceId" to safeDeviceId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                count++
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, lastPath)
            Result.failure(e)
        }
    }

    suspend fun pushTaskRuns(
        userId: String,
        deviceId: String,
        runs: List<AutonomousTaskRunEntity>
    ): Result<Int> {
        val safeDeviceId = SyncIdHelper.sanitizeId(deviceId, "android_device").take(64)
        var lastPath = "users/$userId/task_runs"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            var count = 0
            for (run in runs.take(40)) {
                val goal = run.goal.trim().take(1000)
                if (goal.isEmpty()) continue
                val docId = SyncIdHelper.taskRunDocId(run.runId)
                val ref = userRoot(uid).collection("task_runs").document(docId)
                lastPath = ref.path
                val existing = ref.get().await()
                val mode = run.orchestratorMode.trim().ifBlank { "MULTI_AGENT_DAG" }.take(40)
                val status = run.status.trim().ifBlank { "COMPLETED" }.take(32)
                val plan = run.planSummary.trim().take(2000)
                val output = run.synthesisOutput.trim().take(8000)
                val stepsTotal = run.stepsTotal.coerceIn(0, 500).toLong()
                val stepsSucceeded = run.stepsSucceeded.coerceIn(0, 500).toLong()
                val durationMs = run.durationMs.coerceAtLeast(0L)

                if (existing.exists()) {
                    ref.update(
                        mapOf(
                            "goal" to goal,
                            "orchestratorMode" to mode,
                            "status" to status,
                            "planSummary" to plan,
                            "synthesisOutput" to output,
                            "stepsTotal" to stepsTotal,
                            "stepsSucceeded" to stepsSucceeded,
                            "durationMs" to durationMs,
                            "verified" to run.verified,
                            "sourceDeviceId" to safeDeviceId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    ref.set(
                        mapOf(
                            "goal" to goal,
                            "orchestratorMode" to mode,
                            "status" to status,
                            "planSummary" to plan,
                            "synthesisOutput" to output,
                            "stepsTotal" to stepsTotal,
                            "stepsSucceeded" to stepsSucceeded,
                            "durationMs" to durationMs,
                            "verified" to run.verified,
                            "sourceDeviceId" to safeDeviceId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                count++
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, lastPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRemoteDocument(
        userId: String,
        subcollection: String,
        docId: String
    ): Result<Unit> {
        val safeDocId = SyncIdHelper.sanitizeId(docId, "")
        val docPath = "users/$userId/$subcollection/$safeDocId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(safeDocId.isNotBlank()) { "Document ID cannot be blank" }
            userRoot(uid).collection(subcollection).document(safeDocId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
