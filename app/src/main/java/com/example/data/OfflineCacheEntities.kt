package com.example.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Local Room cache entry representing a full autonomous task execution session
 * (multi-agent DAG mission, Accessibility UI control loop, macro playbook, or team review).
 */
@Entity(
    tableName = "autonomous_task_runs",
    indices = [
        Index(value = ["startedAt"]),
        Index(value = ["status"]),
        Index(value = ["orchestratorMode"])
    ]
)
data class AutonomousTaskRunEntity(
    @PrimaryKey val runId: String,
    val goal: String,
    val orchestratorMode: String = TaskOrchestratorMode.MULTI_AGENT_DAG.name,
    val status: String = TaskRunStatus.RUNNING.name,
    val planSummary: String = "",
    val synthesisOutput: String = "",
    val stepsTotal: Int = 0,
    val stepsSucceeded: Int = 0,
    val totalAttempts: Int = 0,
    val durationMs: Long = 0L,
    val estimatedCostUsd: Double = 0.0,
    val verified: Boolean = false,
    val errorMessage: String = "",
    val startedAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
)

enum class TaskOrchestratorMode {
    MULTI_AGENT_DAG,
    ANDROID_CONTROL,
    MACRO_PLAYBOOK,
    TEAM_REVIEW
}

enum class TaskRunStatus {
    RUNNING,
    COMPLETED,
    PARTIAL,
    FAILED,
    CANCELLED
}

/**
 * One-to-many Room relation pairing a cached autonomous task run with its persisted sub-task steps.
 */
data class TaskRunWithSteps(
    @Embedded val run: AutonomousTaskRunEntity,
    @Relation(
        parentColumn = "runId",
        entityColumn = "runId"
    )
    val steps: List<AgentTaskEntity>
)

/**
 * Versioned offline cache snapshot of an agent's complete execution configuration,
 * allowing deterministic offline execution, rollback, and checksum deduplication.
 */
@Entity(
    tableName = "offline_agent_configs",
    indices = [
        Index(value = ["agentId"]),
        Index(value = ["isPinnedOffline"]),
        Index(value = ["cachedAt"])
    ]
)
data class OfflineAgentConfigEntity(
    @PrimaryKey val configId: String,
    val agentId: String,
    val agentName: String,
    val version: Int = 1,
    val role: String,
    val description: String = "",
    val systemPrompt: String,
    val iconKey: String = "sparkles",
    val allowedToolsJson: String = "[]",
    val providerId: String = "",
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048,
    val timeoutSeconds: Int = 30,
    val maxRetries: Int = 1,
    val streamingEnabled: Boolean = true,
    val attachedFilesJson: String = "[]",
    val externalUrl: String = "",
    val githubUrl: String = "",
    val isPinnedOffline: Boolean = false,
    val cachedAt: Long = System.currentTimeMillis(),
    val checksumSha256: String = ""
)
