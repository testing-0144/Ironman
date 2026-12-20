package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * DAO for querying, filtering, updating, and pruning cached autonomous task execution history.
 */
@Dao
interface AutonomousTaskHistoryDao {
    @Query("SELECT * FROM autonomous_task_runs ORDER BY startedAt DESC LIMIT :limit")
    fun observeAllRuns(limit: Int = 100): Flow<List<AutonomousTaskRunEntity>>

    @Query("SELECT * FROM autonomous_task_runs WHERE status = :status ORDER BY startedAt DESC LIMIT :limit")
    fun observeRunsByStatus(status: String, limit: Int = 50): Flow<List<AutonomousTaskRunEntity>>

    @Query("SELECT * FROM autonomous_task_runs WHERE orchestratorMode = :mode ORDER BY startedAt DESC LIMIT :limit")
    fun observeRunsByMode(mode: String, limit: Int = 50): Flow<List<AutonomousTaskRunEntity>>

    @Query(
        """
        SELECT * FROM autonomous_task_runs
        WHERE goal LIKE '%' || :query || '%'
           OR planSummary LIKE '%' || :query || '%'
           OR synthesisOutput LIKE '%' || :query || '%'
        ORDER BY startedAt DESC
        LIMIT :limit
        """
    )
    fun searchRuns(query: String, limit: Int = 50): Flow<List<AutonomousTaskRunEntity>>

    @Transaction
    @Query("SELECT * FROM autonomous_task_runs WHERE runId = :runId LIMIT 1")
    fun observeRunWithSteps(runId: String): Flow<TaskRunWithSteps?>

    @Transaction
    @Query("SELECT * FROM autonomous_task_runs ORDER BY startedAt DESC LIMIT :limit")
    suspend fun getRecentRunsWithSteps(limit: Int = 20): List<TaskRunWithSteps>

    @Query("SELECT * FROM autonomous_task_runs WHERE runId = :runId LIMIT 1")
    suspend fun getRunById(runId: String): AutonomousTaskRunEntity?

    @Query("SELECT COUNT(*) FROM autonomous_task_runs WHERE status = 'COMPLETED'")
    fun observeCompletedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRun(run: AutonomousTaskRunEntity)

    @Query(
        """
        UPDATE autonomous_task_runs
        SET status = :status,
            planSummary = :planSummary,
            synthesisOutput = :synthesisOutput,
            stepsTotal = :stepsTotal,
            stepsSucceeded = :stepsSucceeded,
            totalAttempts = :totalAttempts,
            durationMs = :durationMs,
            estimatedCostUsd = :estimatedCostUsd,
            verified = :verified,
            errorMessage = :errorMessage,
            completedAt = :completedAt
        WHERE runId = :runId
        """
    )
    suspend fun updateRunCompletion(
        runId: String,
        status: String,
        planSummary: String,
        synthesisOutput: String,
        stepsTotal: Int,
        stepsSucceeded: Int,
        totalAttempts: Int,
        durationMs: Long,
        estimatedCostUsd: Double,
        verified: Boolean,
        errorMessage: String,
        completedAt: Long
    )

    @Query(
        """
        UPDATE autonomous_task_runs
        SET status = 'CANCELLED',
            errorMessage = 'Stopped by Emergency Kill Switch',
            completedAt = :completedAt
        WHERE status = 'RUNNING'
        """
    )
    suspend fun cancelActiveRuns(completedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM autonomous_task_runs WHERE runId = :runId")
    suspend fun deleteRun(runId: String)

    @Query("DELETE FROM autonomous_task_runs WHERE startedAt < :cutoffMs AND status != 'RUNNING'")
    suspend fun pruneOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM autonomous_task_runs")
    suspend fun clearAllRuns()
}

/**
 * DAO for caching, versioning, pinning, and restoring offline agent configurations locally.
 */
@Dao
interface OfflineAgentConfigDao {
    @Query("SELECT * FROM offline_agent_configs ORDER BY isPinnedOffline DESC, cachedAt DESC")
    fun observeAllConfigs(): Flow<List<OfflineAgentConfigEntity>>

    @Query("SELECT * FROM offline_agent_configs WHERE agentId = :agentId ORDER BY version DESC")
    fun observeConfigsForAgent(agentId: String): Flow<List<OfflineAgentConfigEntity>>

    @Query("SELECT * FROM offline_agent_configs WHERE isPinnedOffline = 1 ORDER BY cachedAt DESC")
    fun observePinnedOfflineConfigs(): Flow<List<OfflineAgentConfigEntity>>

    @Query("SELECT * FROM offline_agent_configs WHERE agentId = :agentId ORDER BY version DESC LIMIT 1")
    suspend fun getLatestConfigForAgent(agentId: String): OfflineAgentConfigEntity?

    @Query("SELECT * FROM offline_agent_configs WHERE configId = :configId LIMIT 1")
    suspend fun getConfigById(configId: String): OfflineAgentConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: OfflineAgentConfigEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfigs(configs: List<OfflineAgentConfigEntity>)

    @Query("UPDATE offline_agent_configs SET isPinnedOffline = :pinned WHERE configId = :configId")
    suspend fun setPinnedOffline(configId: String, pinned: Boolean)

    @Query("DELETE FROM offline_agent_configs WHERE configId = :configId")
    suspend fun deleteConfigById(configId: String)

    @Query("DELETE FROM offline_agent_configs WHERE agentId = :agentId")
    suspend fun deleteConfigsForAgent(agentId: String)

    @Query("DELETE FROM offline_agent_configs")
    suspend fun clearAllConfigs()
}
