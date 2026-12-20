package com.example.agents

import com.example.ai.FirebaseAiEngine
import com.example.ai.MultiAgentPlan
import com.example.ai.PlannedSubTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared blackboard context enabling parallel and sequential agents to exchange
 * structured artifacts without direct coupling (LobsterAI blackboard pattern).
 */
class AgentContext(
    val runId: String,
    val goal: String,
    val allowExternalSideEffects: Boolean = true,
    val onEvent: (AgentEvent) -> Unit = {}
) {
    private val blackboard = ConcurrentHashMap<String, String>()

    fun putArtifact(key: String, value: String) {
        blackboard[key] = value
    }

    fun getArtifact(key: String): String? = blackboard[key]

    fun snapshotArtifacts(): Map<String, String> = blackboard.toMap()

    fun formatUpstreamSummary(maxCharsPerEntry: Int = 500): String {
        if (blackboard.isEmpty()) return ""
        return blackboard.entries.joinToString("\n\n") { (k, v) ->
            "[$k]\n${v.take(maxCharsPerEntry)}"
        }
    }
}

data class AgentExecutionResult(
    val agentName: String,
    val success: Boolean,
    val summary: String,
    val artifactKey: String? = null,
    val artifactContent: String? = null,
    val toolActions: List<String> = emptyList(),
    val attempts: Int = 1,
    val verified: Boolean = true
)

sealed interface AgentEvent {
    data class PlanCreated(val plan: MultiAgentPlan) : AgentEvent
    data class WorkerStarted(val stepOrder: Int, val agentName: String, val subTask: String) : AgentEvent
    data class WorkerRetrying(val stepOrder: Int, val agentName: String, val reason: String) : AgentEvent
    data class WorkerCompleted(val stepOrder: Int, val result: AgentExecutionResult) : AgentEvent
    data class SynthesisReady(val text: String) : AgentEvent
}

interface SpecializedAgent {
    val id: String
    val name: String
    val role: String
    suspend fun execute(subTask: String, context: AgentContext): AgentExecutionResult
}

/**
 * Generic fallback worker backed by Gemini for any built-in or custom user-created agent
 * that doesn't have a custom Kotlin tool runner attached.
 */
class GenericPromptAgent(
    override val id: String,
    override val name: String,
    override val role: String,
    private val systemPrompt: String,
    private val llmCall: suspend (String) -> String
) : SpecializedAgent {
    override suspend fun execute(subTask: String, context: AgentContext): AgentExecutionResult {
        val upstream = context.formatUpstreamSummary()
        val prompt = buildString {
            appendLine(systemPrompt)
            appendLine("Mission goal: ${context.goal}")
            appendLine("Assigned sub-task: $subTask")
            if (upstream.isNotBlank()) {
                appendLine()
                appendLine("Upstream agent blackboard:")
                appendLine(upstream)
            }
            appendLine()
            appendLine("Provide a concise, verified, actionable response (max 150 words).")
        }
        val output = llmCall(prompt)
        val key = "${name.lowercase().replace(" ", "_")}_output"
        return AgentExecutionResult(
            agentName = name,
            success = output.isNotBlank(),
            summary = output.trim(),
            artifactKey = key,
            artifactContent = output.trim(),
            verified = output.isNotBlank()
        )
    }
}

/**
 * Multi-agent DAG orchestrator supporting parallel group execution, shared blackboard
 * memory handoff, and single-retry self-correction (OpenUltron + LobsterAI pattern).
 */
class MultiAgentOrchestrator(
    private val workers: Map<String, SpecializedAgent>,
    private val planner: suspend (goal: String, availableAgentNames: List<String>) -> MultiAgentPlan,
    private val synthesizer: suspend (goal: String, results: List<AgentExecutionResult>) -> String
) {
    suspend fun runMission(
        goal: String,
        context: AgentContext,
        preferredPlan: MultiAgentPlan? = null
    ): Pair<List<AgentExecutionResult>, String> {
        val availableNames = workers.keys.toList()
        val plan = preferredPlan ?: planner(goal, availableNames)
        context.onEvent(AgentEvent.PlanCreated(plan))

        val indexedSteps = plan.steps.mapIndexed { index, step -> (index + 1) to step }
        val grouped = indexedSteps.groupBy { it.second.parallelGroup }.toSortedMap()
        val allResults = mutableListOf<AgentExecutionResult>()

        for ((_, groupSteps) in grouped) {
            currentCoroutineContext().ensureActive()
            val groupResults = coroutineScope {
                groupSteps.map { (order, step) ->
                    async {
                        runSingleStepWithRetry(order, step, context)
                    }
                }.awaitAll()
            }
            groupResults.forEach { result ->
                if (!result.artifactKey.isNullOrBlank() && !result.artifactContent.isNullOrBlank()) {
                    context.putArtifact(result.artifactKey, result.artifactContent)
                }
            }
            allResults.addAll(groupResults)
        }

        val synthesis = synthesizer(goal, allResults)
        context.onEvent(AgentEvent.SynthesisReady(synthesis))
        return allResults to synthesis
    }

    private suspend fun runSingleStepWithRetry(
        order: Int,
        step: PlannedSubTask,
        context: AgentContext
    ): AgentExecutionResult {
        val worker = workers[step.agentName]
            ?: workers.entries.firstOrNull { it.key.contains(step.agentName, ignoreCase = true) }?.value
            ?: workers.values.first()

        context.onEvent(AgentEvent.WorkerStarted(order, worker.name, step.subTask))

        var lastError = ""
        for (attempt in 1..2) {
            currentCoroutineContext().ensureActive()
            val effectiveTask = if (attempt == 1) {
                step.subTask
            } else {
                context.onEvent(AgentEvent.WorkerRetrying(order, worker.name, lastError))
                "${step.subTask}\n\n[Retry after error: $lastError. Adjust strategy and produce a clean verified result.]"
            }
            try {
                val res = worker.execute(effectiveTask, context).copy(attempts = attempt)
                if (res.success || attempt == 2) {
                    context.onEvent(AgentEvent.WorkerCompleted(order, res))
                    return res
                }
                lastError = res.summary
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "Worker error"
                if (attempt == 2) {
                    val failed = AgentExecutionResult(
                        agentName = worker.name,
                        success = false,
                        summary = "Failed after $attempt attempts: $lastError",
                        attempts = attempt,
                        verified = false
                    )
                    context.onEvent(AgentEvent.WorkerCompleted(order, failed))
                    return failed
                }
            }
        }
        return AgentExecutionResult(worker.name, false, "Unexpected execution termination", verified = false)
    }

    companion object {
        /**
         * Creates a ready-to-use 3-agent pipeline (Browser -> Coding -> File Manager)
         * demonstrating real tool handoff over the shared blackboard.
         */
        fun buildStandardPipelinePlan(goal: String): MultiAgentPlan = MultiAgentPlan(
            summary = "3-Agent Pipeline: Browser research -> Coding artifact -> File Manager save",
            steps = listOf(
                PlannedSubTask(
                    agentName = "Browser Agent",
                    subTask = "Identify target URLs and prepare a structured web research plan for: $goal",
                    parallelGroup = 1
                ),
                PlannedSubTask(
                    agentName = "Coding Agent",
                    subTask = "Draft clean implementation code or technical spec for: $goal",
                    parallelGroup = 2
                ),
                PlannedSubTask(
                    agentName = "File Agent",
                    subTask = "Persist the generated code/report artifact to workspace storage for: $goal",
                    parallelGroup = 3
                )
            )
        )
    }
}

/**
 * Convenience factory bridging FirebaseAiEngine into the orchestrator framework.
 */
fun createDefaultLlmBridge(firebaseAi: FirebaseAiEngine): suspend (String) -> String = { prompt ->
    firebaseAi.generateOnce(prompt)
}
