package com.example.data

import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import java.security.MessageDigest
import java.util.UUID

/**
 * Repository abstracting Room DAOs for autonomous task execution history caching
 * and versioned offline agent configuration snapshots (with SHA-256 deduplication).
 */
class OfflineCacheRepository(
    private val taskHistoryDao: AutonomousTaskHistoryDao,
    private val offlineConfigDao: OfflineAgentConfigDao,
    private val agentTaskDao: AgentTaskDao,
    private val agentDao: AgentDao
) {
    val allTaskRuns: Flow<List<AutonomousTaskRunEntity>> = taskHistoryDao.observeAllRuns()
    val completedRunCount: Flow<Int> = taskHistoryDao.observeCompletedCount()
    val allOfflineConfigs: Flow<List<OfflineAgentConfigEntity>> = offlineConfigDao.observeAllConfigs()
    val pinnedOfflineConfigs: Flow<List<OfflineAgentConfigEntity>> = offlineConfigDao.observePinnedOfflineConfigs()

    fun observeRunsByStatus(status: TaskRunStatus): Flow<List<AutonomousTaskRunEntity>> =
        taskHistoryDao.observeRunsByStatus(status.name)

    fun observeRunsByMode(mode: TaskOrchestratorMode): Flow<List<AutonomousTaskRunEntity>> =
        taskHistoryDao.observeRunsByMode(mode.name)

    fun searchRuns(query: String): Flow<List<AutonomousTaskRunEntity>> =
        taskHistoryDao.searchRuns(query.trim())

    fun observeRunWithSteps(runId: String): Flow<TaskRunWithSteps?> =
        taskHistoryDao.observeRunWithSteps(runId)

    fun observeConfigsForAgent(agentId: String): Flow<List<OfflineAgentConfigEntity>> =
        offlineConfigDao.observeConfigsForAgent(agentId)

    suspend fun recordTaskRunStart(
        runId: String,
        goal: String,
        mode: TaskOrchestratorMode,
        planSummary: String = ""
    ) {
        taskHistoryDao.upsertRun(
            AutonomousTaskRunEntity(
                runId = runId,
                goal = goal,
                orchestratorMode = mode.name,
                status = TaskRunStatus.RUNNING.name,
                planSummary = planSummary,
                startedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun completeTaskRun(
        runId: String,
        status: TaskRunStatus,
        planSummary: String,
        synthesisOutput: String,
        stepsTotal: Int,
        stepsSucceeded: Int,
        totalAttempts: Int,
        startedAtMs: Long,
        estimatedCostUsd: Double = 0.0,
        verified: Boolean,
        errorMessage: String = ""
    ) {
        val now = System.currentTimeMillis()
        taskHistoryDao.updateRunCompletion(
            runId = runId,
            status = status.name,
            planSummary = planSummary,
            synthesisOutput = synthesisOutput,
            stepsTotal = stepsTotal,
            stepsSucceeded = stepsSucceeded,
            totalAttempts = totalAttempts,
            durationMs = (now - startedAtMs).coerceAtLeast(0L),
            estimatedCostUsd = estimatedCostUsd,
            verified = verified,
            errorMessage = errorMessage,
            completedAt = now
        )
    }

    suspend fun cancelActiveRuns() {
        taskHistoryDao.cancelActiveRuns()
        agentTaskDao.cancelActive()
    }

    suspend fun deleteRun(runId: String) {
        taskHistoryDao.deleteRun(runId)
    }

    suspend fun pruneOldHistory(maxAgeDays: Int = 30): Int {
        val cutoff = System.currentTimeMillis() - (maxAgeDays.coerceAtLeast(1).toLong() * 24L * 60L * 60L * 1000L)
        return taskHistoryDao.pruneOlderThan(cutoff)
    }

    /**
     * Saves a versioned offline configuration snapshot for [agent].
     * Skips creating a duplicate row if the SHA-256 checksum matches the latest cached version.
     */
    suspend fun snapshotAgentConfig(
        agent: AgentEntity,
        pinOffline: Boolean = false
    ): OfflineAgentConfigEntity {
        val toolsJson = csvToJsonArray(agent.allowedTools)
        val filesJson = csvToJsonArray(agent.attachedFiles)
        val checksum = computeConfigChecksum(agent, toolsJson, filesJson)

        val latest = offlineConfigDao.getLatestConfigForAgent(agent.id)
        if (latest != null && latest.checksumSha256 == checksum) {
            if (pinOffline && !latest.isPinnedOffline) {
                offlineConfigDao.setPinnedOffline(latest.configId, true)
                return latest.copy(isPinnedOffline = true)
            }
            return latest
        }

        val nextVersion = (latest?.version ?: 0) + 1
        val snapshot = OfflineAgentConfigEntity(
            configId = "${agent.id}_v${nextVersion}_${UUID.randomUUID().toString().take(6)}",
            agentId = agent.id,
            agentName = agent.name,
            version = nextVersion,
            role = agent.role,
            description = agent.description,
            systemPrompt = agent.systemPrompt,
            iconKey = agent.iconKey,
            allowedToolsJson = toolsJson,
            providerId = agent.providerId,
            temperature = agent.temperature,
            maxTokens = agent.maxTokens,
            timeoutSeconds = agent.timeoutSeconds,
            maxRetries = agent.maxRetries,
            streamingEnabled = agent.streamingEnabled,
            attachedFilesJson = filesJson,
            externalUrl = agent.externalUrl,
            githubUrl = agent.githubUrl,
            isPinnedOffline = pinOffline || (latest?.isPinnedOffline ?: false),
            cachedAt = System.currentTimeMillis(),
            checksumSha256 = checksum
        )
        offlineConfigDao.upsertConfig(snapshot)
        return snapshot
    }

    suspend fun setConfigPinned(configId: String, pinned: Boolean) {
        offlineConfigDao.setPinnedOffline(configId, pinned)
    }

    suspend fun deleteConfig(configId: String) {
        offlineConfigDao.deleteConfigById(configId)
    }

    /**
     * Restores a cached offline configuration back into the live `agents` Room table.
     */
    suspend fun restoreAgentConfig(configId: String): AgentEntity? {
        val cfg = offlineConfigDao.getConfigById(configId) ?: return null
        val restored = AgentEntity(
            id = cfg.agentId,
            name = cfg.agentName,
            role = cfg.role,
            description = cfg.description,
            systemPrompt = cfg.systemPrompt,
            iconKey = cfg.iconKey,
            isCustom = cfg.agentId.startsWith("custom_"),
            isEnabled = true,
            lastRunStatus = "Restored v${cfg.version}",
            runCount = 0,
            allowedTools = jsonArrayToCsv(cfg.allowedToolsJson),
            providerId = cfg.providerId,
            temperature = cfg.temperature,
            maxTokens = cfg.maxTokens,
            timeoutSeconds = cfg.timeoutSeconds,
            maxRetries = cfg.maxRetries,
            streamingEnabled = cfg.streamingEnabled,
            attachedFiles = jsonArrayToCsv(cfg.attachedFilesJson),
            externalUrl = cfg.externalUrl,
            githubUrl = cfg.githubUrl
        )
        agentDao.upsert(restored)
        return restored
    }

    companion object {
        fun csvToJsonArray(csv: String): String {
            val items = csv.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val arr = JSONArray()
            items.forEach { arr.put(it) }
            return arr.toString()
        }

        fun jsonArrayToCsv(json: String): String = runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }.joinToString(",")
        }.getOrDefault("")

        fun computeConfigChecksum(
            agent: AgentEntity,
            toolsJson: String,
            filesJson: String
        ): String {
            val canonical = listOf(
                agent.name,
                agent.role,
                agent.description,
                agent.systemPrompt,
                agent.iconKey,
                toolsJson,
                agent.providerId,
                agent.temperature.toString(),
                agent.maxTokens.toString(),
                agent.timeoutSeconds.toString(),
                agent.maxRetries.toString(),
                agent.streamingEnabled.toString(),
                filesJson,
                agent.externalUrl,
                agent.githubUrl
            ).joinToString("|")
            val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
