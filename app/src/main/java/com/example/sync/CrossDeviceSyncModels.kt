package com.example.sync

import android.util.Log
import androidx.annotation.Keep
import com.example.data.AutonomousTaskRunEntity
import com.example.data.MemoryCategory
import com.example.data.MemoryEntity
import com.example.data.OfflineAgentConfigEntity
import com.example.data.TaskOrchestratorMode
import com.example.data.TaskRunStatus
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class SyncedMemoryDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = MemoryCategory.LONG_TERM.name,
    val tags: String = "",
    val importance: Long = 3L,
    val sourceDeviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toMemoryEntity(): MemoryEntity {
        val safeCategory = MemoryCategory.entries.firstOrNull { it.name == category } ?: MemoryCategory.LONG_TERM
        val ts = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis()
        return MemoryEntity(
            title = title,
            content = content,
            category = safeCategory.name,
            tags = tags,
            importance = importance.toInt().coerceIn(1, 5),
            timestamp = ts
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SyncedAgentConfigDoc(
    @DocumentId val id: String = "",
    val agentId: String = "",
    val agentName: String = "",
    val version: Long = 1L,
    val role: String = "",
    val description: String = "",
    val systemPrompt: String = "",
    val iconKey: String = "sparkles",
    val allowedToolsCsv: String = "",
    val temperature: Double = 0.7,
    val maxTokens: Long = 2048L,
    val timeoutSeconds: Long = 30L,
    val maxRetries: Long = 1L,
    val streamingEnabled: Boolean = true,
    val pinnedOffline: Boolean = false,
    val checksumSha256: String = "",
    val sourceDeviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toOfflineConfigEntity(toolsJson: String): OfflineAgentConfigEntity {
        val ts = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis()
        return OfflineAgentConfigEntity(
            configId = id.ifBlank { SyncIdHelper.configDocId(agentId, checksumSha256) },
            agentId = agentId,
            agentName = agentName,
            version = version.toInt().coerceAtLeast(1),
            role = role,
            description = description,
            systemPrompt = systemPrompt,
            iconKey = iconKey.ifBlank { "sparkles" },
            allowedToolsJson = toolsJson,
            providerId = "", // Never sync Keystore-backed local provider bindings
            temperature = temperature.toFloat().coerceIn(0f, 2f),
            maxTokens = maxTokens.toInt().coerceIn(64, 65536),
            timeoutSeconds = timeoutSeconds.toInt().coerceIn(1, 600),
            maxRetries = maxRetries.toInt().coerceIn(0, 10),
            streamingEnabled = streamingEnabled,
            attachedFilesJson = "[]",
            externalUrl = "",
            githubUrl = "",
            isPinnedOffline = pinnedOffline,
            cachedAt = ts,
            checksumSha256 = checksumSha256
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SyncedTaskRunDoc(
    @DocumentId val id: String = "",
    val goal: String = "",
    val orchestratorMode: String = TaskOrchestratorMode.MULTI_AGENT_DAG.name,
    val status: String = TaskRunStatus.COMPLETED.name,
    val planSummary: String = "",
    val synthesisOutput: String = "",
    val stepsTotal: Long = 0L,
    val stepsSucceeded: Long = 0L,
    val durationMs: Long = 0L,
    val verified: Boolean = false,
    val sourceDeviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toTaskRunEntity(): AutonomousTaskRunEntity {
        val safeMode = TaskOrchestratorMode.entries.firstOrNull { it.name == orchestratorMode }
            ?: TaskOrchestratorMode.MULTI_AGENT_DAG
        val safeStatus = TaskRunStatus.entries.firstOrNull { it.name == status }
            ?: TaskRunStatus.COMPLETED
        val startMs = createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val endMs = updatedAt?.toDate()?.time ?: (startMs + durationMs.coerceAtLeast(0L))
        return AutonomousTaskRunEntity(
            runId = id,
            goal = goal,
            orchestratorMode = safeMode.name,
            status = safeStatus.name,
            planSummary = planSummary,
            synthesisOutput = synthesisOutput,
            stepsTotal = stepsTotal.toInt().coerceIn(0, 500),
            stepsSucceeded = stepsSucceeded.toInt().coerceIn(0, 500),
            totalAttempts = stepsTotal.toInt().coerceIn(0, 500),
            durationMs = durationMs.coerceAtLeast(0L),
            verified = verified,
            startedAt = startMs,
            completedAt = endMs
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SyncedDeviceDoc(
    @DocumentId val id: String = "",
    val deviceLabel: String = "",
    val androidVersion: String = "",
    val batteryPercent: Long = -1L,
    val networkType: String = "Offline",
    val appVersion: String = "1.0",
    val activeAgentName: String = "Orchestrator",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class SyncedWorkspaceSnapshot(
    val memories: List<SyncedMemoryDoc> = emptyList(),
    val agentConfigs: List<SyncedAgentConfigDoc> = emptyList(),
    val taskRuns: List<SyncedTaskRunDoc> = emptyList(),
    val devices: List<SyncedDeviceDoc> = emptyList()
)

data class SyncTransferSummary(
    val memoriesTransferred: Int = 0,
    val configsTransferred: Int = 0,
    val runsTransferred: Int = 0,
    val deviceSynced: Boolean = false
)

object SyncIdHelper {
    private val INVALID_ID_CHARS = Regex("[^a-zA-Z0-9_\\-]")

    fun sanitizeId(raw: String, fallback: String = "item"): String {
        val cleaned = raw.trim().replace(INVALID_ID_CHARS, "_")
            .trim('_')
            .take(96)
        return cleaned.ifBlank { fallback }
    }

    fun memoryDocId(memory: MemoryEntity): String {
        val key = "${memory.title.trim().lowercase()}|${memory.category}"
        val digest = sha256Hex(key).take(24)
        return "mem_$digest"
    }

    fun configDocId(agentId: String, checksumSha256: String): String {
        val safeAgent = sanitizeId(agentId, "agent").take(48)
        val hashSuffix = sanitizeId(checksumSha256, "v1").take(16)
        return "cfg_${safeAgent}_$hashSuffix"
    }

    fun taskRunDocId(runId: String): String = sanitizeId(runId, "run_${System.currentTimeMillis()}")

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
