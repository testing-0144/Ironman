package com.example

import com.example.agents.AgentContext
import com.example.agents.AgentExecutionResult
import com.example.agents.BrowserAutomationAgent
import com.example.agents.CodingAgent
import com.example.agents.FileManagementAgent
import com.example.agents.MultiAgentOrchestrator
import com.example.agents.WorkspaceFileStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AgentFrameworkTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun workspaceFileStoreSanitizesPathTraversalAndRoundTrips() {
        val store = WorkspaceFileStore(tempFolder.newFolder("workspace"))
        val saved = store.saveFile("../../etc/passwd.txt", "hello ironman")
        assertTrue(saved.exists())
        assertFalse(saved.name.contains("/"))
        assertFalse(saved.name.contains(".."))
        assertEquals("hello ironman", store.readFile(saved.name))
        assertEquals(1, store.listFiles().size)
        assertTrue(store.deleteFile(saved.name))
        assertEquals(0, store.listFiles().size)
    }

    @Test
    fun threeAgentPipelineHandsOffBlackboardArtifactsEndToEnd() = runTest {
        val store = WorkspaceFileStore(tempFolder.newFolder("pipeline"))
        val llmStub: suspend (String) -> String = { prompt ->
            when {
                "Browser Automation Agent" in prompt -> "Check docs and extract API endpoints."
                "Principal Coding Agent" in prompt -> "FILENAME: sample_helper.kt\nfun greet() = \"Hello Ironman\""
                else -> "Synthesized pipeline result"
            }
        }

        val browser = BrowserAutomationAgent(llmCall = llmStub)
        val coding = CodingAgent(llmCall = llmStub)
        val fileAgent = FileManagementAgent(store = store, llmCall = llmStub)

        val orchestrator = MultiAgentOrchestrator(
            workers = mapOf(
                browser.name to browser,
                coding.name to coding,
                fileAgent.name to fileAgent
            ),
            planner = { goal, _ -> MultiAgentOrchestrator.buildStandardPipelinePlan(goal) },
            synthesizer = { _, results -> "Completed ${results.size} steps" }
        )

        val ctx = AgentContext(
            runId = "test1234",
            goal = "Build Kotlin greeting helper",
            allowExternalSideEffects = false
        )
        val (results, synthesis) = orchestrator.runMission(ctx.goal, ctx)

        assertEquals(3, results.size)
        assertTrue(results.all { it.success && it.verified })
        assertEquals("Completed 3 steps", synthesis)
        val savedName = ctx.getArtifact("saved_file")
        assertNotNull(savedName)
        assertEquals("sample_helper.kt", savedName)
        assertTrue(store.readFile(savedName!!)?.contains("fun greet()") == true)
    }

    @Test
    fun orchestratorRetriesFailedWorkerOnceBeforeSucceeding() = runTest {
        var calls = 0
        val flakyWorker = object : com.example.agents.SpecializedAgent {
            override val id = "flaky"
            override val name = "Coding Agent"
            override val role = "Test"
            override suspend fun execute(subTask: String, context: AgentContext): AgentExecutionResult {
                calls++
                return if (calls == 1) {
                    AgentExecutionResult(name, false, "Transient syntax error")
                } else {
                    AgentExecutionResult(name, true, "Fixed on retry", "code_artifact", "ok")
                }
            }
        }
        val orchestrator = MultiAgentOrchestrator(
            workers = mapOf(flakyWorker.name to flakyWorker),
            planner = { goal, _ ->
                com.example.ai.MultiAgentPlan(
                    summary = "Retry test",
                    steps = listOf(com.example.ai.PlannedSubTask("Coding Agent", goal, 1))
                )
            },
            synthesizer = { _, r -> r.first().summary }
        )
        val ctx = AgentContext("retry1", "Fix snippet")
        val (results, _) = orchestrator.runMission(ctx.goal, ctx)
        assertEquals(2, calls)
        assertTrue(results.first().success)
        assertEquals(2, results.first().attempts)
    }
}
