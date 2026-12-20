package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AgentEntity
import com.example.data.AgentTaskEntity
import com.example.data.AutonomousTaskRunEntity
import com.example.data.IronmanDatabase
import com.example.data.OfflineCacheRepository
import com.example.data.TaskOrchestratorMode
import com.example.data.TaskRunStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomOfflineCacheTest {

    private lateinit var db: IronmanDatabase
    private lateinit var repo: OfflineCacheRepository

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            IronmanDatabase::class.java
        ).allowMainThreadQueries().build()
        repo = OfflineCacheRepository(
            taskHistoryDao = db.autonomousTaskHistoryDao(),
            offlineConfigDao = db.offlineAgentConfigDao(),
            agentTaskDao = db.agentTaskDao(),
            agentDao = db.agentDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun taskHistory_insertCompleteRelationSearchCancelAndPrune() = runBlocking {
        val runId = "run_001"
        repo.recordTaskRunStart(runId, "Audit Gradle caching strategy", TaskOrchestratorMode.MULTI_AGENT_DAG, "Planning")
        db.agentTaskDao().insert(AgentTaskEntity(runId = runId, stepOrder = 1, agentName = "Coding Agent", subTask = "Check build.gradle", status = "DONE"))
        db.agentTaskDao().insert(AgentTaskEntity(runId = runId, stepOrder = 2, agentName = "File Agent", subTask = "Write report", status = "DONE"))

        val withSteps = repo.observeRunWithSteps(runId).first()
        assertNotNull(withSteps)
        assertEquals(2, withSteps!!.steps.size)
        assertEquals("RUNNING", withSteps.run.status)

        repo.completeTaskRun(
            runId = runId,
            status = TaskRunStatus.COMPLETED,
            planSummary = "2/2 steps finished",
            synthesisOutput = "Caching enabled cleanly",
            stepsTotal = 2,
            stepsSucceeded = 2,
            totalAttempts = 2,
            startedAtMs = System.currentTimeMillis() - 1500,
            estimatedCostUsd = 0.002,
            verified = true
        )
        assertEquals(1, repo.completedRunCount.first())
        val searchHits = repo.searchRuns("Gradle").first()
        assertEquals(1, searchHits.size)
        assertEquals("COMPLETED", searchHits.first().status)

        // Active run cancellation test
        repo.recordTaskRunStart("run_live", "Long UI loop", TaskOrchestratorMode.ANDROID_CONTROL)
        repo.cancelActiveRuns()
        val cancelled = db.autonomousTaskHistoryDao().getRunById("run_live")
        assertEquals("CANCELLED", cancelled?.status)

        // Pruning old runs test
        val oldTs = System.currentTimeMillis() - (45L * 24 * 60 * 60 * 1000)
        db.autonomousTaskHistoryDao().upsertRun(
            AutonomousTaskRunEntity(runId = "run_old", goal = "Stale task", status = "COMPLETED", startedAt = oldTs)
        )
        val pruned = repo.pruneOldHistory(maxAgeDays = 30)
        assertEquals(1, pruned)
        assertNull(db.autonomousTaskHistoryDao().getRunById("run_old"))
    }

    @Test
    fun offlineAgentConfig_checksumDeduplicationVersioningPinAndRestore() = runBlocking {
        val base = AgentEntity(
            id = "custom_arch",
            name = "Architect",
            role = "System Designer",
            description = "Designs clean modules",
            systemPrompt = "Draft modular Kotlin plans.",
            iconKey = "code",
            isCustom = true,
            allowedTools = "coding,file_manager,coding",
            temperature = 0.4f,
            attachedFiles = "arch.md"
        )
        val snap1 = repo.snapshotAgentConfig(base, pinOffline = false)
        assertEquals(1, snap1.version)
        assertEquals("[\"coding\",\"file_manager\"]", snap1.allowedToolsJson)

        // Identical config should NOT create a duplicate version
        val dup = repo.snapshotAgentConfig(base, pinOffline = true)
        assertEquals(snap1.configId, dup.configId)
        assertTrue(dup.isPinnedOffline)

        // Changed prompt increments version cleanly
        val updated = base.copy(systemPrompt = "Draft modular Kotlin + Room plans.")
        val snap2 = repo.snapshotAgentConfig(updated)
        assertEquals(2, snap2.version)
        assertEquals(2, repo.observeConfigsForAgent(base.id).first().size)
        // New versions inherit offline pin status from the previous latest snapshot
        assertTrue(snap2.isPinnedOffline)
        assertEquals(2, repo.pinnedOfflineConfigs.first().size)
        repo.setConfigPinned(snap1.configId, false)
        assertEquals(1, repo.pinnedOfflineConfigs.first().size)

        // Restore v1 back into live agents table
        val restored = repo.restoreAgentConfig(snap1.configId)
        assertNotNull(restored)
        assertEquals("Draft modular Kotlin plans.", restored!!.systemPrompt)
        assertEquals("coding,file_manager", restored.allowedTools)
        assertTrue(db.agentDao().getEnabled().any { it.id == base.id && it.systemPrompt == "Draft modular Kotlin plans." })
    }
}
