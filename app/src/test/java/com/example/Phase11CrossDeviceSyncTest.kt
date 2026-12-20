package com.example

import com.example.data.MemoryCategory
import com.example.data.MemoryEntity
import com.example.data.OfflineCacheRepository
import com.example.data.TaskOrchestratorMode
import com.example.data.TaskRunStatus
import com.example.sync.SyncIdHelper
import com.example.sync.SyncedAgentConfigDoc
import com.example.sync.SyncedMemoryDoc
import com.example.sync.SyncedTaskRunDoc
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase11CrossDeviceSyncTest {

    private val idPattern = Regex("^[a-zA-Z0-9_\\-]+$")

    @Test
    fun syncIdHelperProducesRulesSafeIdentifiers() {
        val memId = SyncIdHelper.memoryDocId(
            MemoryEntity(
                id = 7L,
                title = "Build / Release Notes: Ironman!",
                content = "Check Play policy compliance",
                category = MemoryCategory.PROJECT.name
            )
        )
        assertTrue(idPattern.matches(memId))
        assertTrue(memId.length <= 128)

        val cfgId = SyncIdHelper.configDocId("custom agent: coder/v2", "abcdef0123456789")
        assertTrue(idPattern.matches(cfgId))
        assertTrue(cfgId.length <= 128)

        val runId = SyncIdHelper.taskRunDocId("run 2026/12/20 @home!")
        assertTrue(idPattern.matches(runId))
        assertTrue(runId.length <= 128)
    }

    @Test
    fun syncedMemoryDocMapsSafelyWithUnknownCategoryFallback() {
        val now = Timestamp(Date(1_760_000_000_000L))
        val doc = SyncedMemoryDoc(
            id = "mem_abc",
            title = "Cross-Device Memory",
            content = "Synced cleanly between Pixel Fold and Tablet",
            category = "FUTURE_UNKNOWN_CATEGORY",
            tags = "sync,cloud",
            importance = 99L,
            sourceDeviceId = "dev_1",
            createdAt = now,
            updatedAt = now
        )
        val entity = doc.toMemoryEntity()
        assertEquals(MemoryCategory.LONG_TERM.name, entity.category)
        assertEquals(5, entity.importance)
        assertEquals("Cross-Device Memory", entity.title)
        assertEquals(1_760_000_000_000L, entity.timestamp)
    }

    @Test
    fun syncedAgentConfigDocOmitsLocalSecretsAndRestoresTools() {
        val doc = SyncedAgentConfigDoc(
            id = "cfg_arch_1",
            agentId = "custom_arch",
            agentName = "Architect",
            version = 3L,
            role = "Systems Lead",
            systemPrompt = "Design modular Compose apps.",
            allowedToolsCsv = "coding,file_manager",
            temperature = 0.5,
            maxTokens = 4096L,
            timeoutSeconds = 45L,
            maxRetries = 2L,
            streamingEnabled = true,
            pinnedOffline = true,
            checksumSha256 = "hash1234",
            sourceDeviceId = "dev_pixel"
        )
        val toolsJson = OfflineCacheRepository.csvToJsonArray(doc.allowedToolsCsv)
        val offline = doc.toOfflineConfigEntity(toolsJson)

        assertEquals("", offline.providerId)
        assertTrue(offline.isPinnedOffline)
        assertEquals("custom_arch", offline.agentId)
        assertEquals(3, offline.version)
        assertEquals("coding,file_manager", OfflineCacheRepository.jsonArrayToCsv(offline.allowedToolsJson))
    }

    @Test
    fun syncedTaskRunDocHandlesEnumDriftSafely() {
        val doc = SyncedTaskRunDoc(
            id = "run_99",
            goal = "Verify sync rules",
            orchestratorMode = "UNKNOWN_MODE",
            status = "UNKNOWN_STATUS",
            stepsTotal = 4L,
            stepsSucceeded = 4L,
            durationMs = 1500L,
            verified = false,
            sourceDeviceId = "dev_1"
        )
        val entity = doc.toTaskRunEntity()
        assertEquals(TaskOrchestratorMode.MULTI_AGENT_DAG.name, entity.orchestratorMode)
        assertEquals(TaskRunStatus.COMPLETED.name, entity.status)
        assertFalse(entity.verified)
        assertEquals(1500L, entity.durationMs)
    }
}
