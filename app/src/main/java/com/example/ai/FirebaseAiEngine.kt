package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FirebaseAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class PlannedSubTask(
    val agentName: String,
    val subTask: String,
    val parallelGroup: Int
)

data class MultiAgentPlan(
    val summary: String,
    val steps: List<PlannedSubTask>
)

data class ProposedDeviceAction(
    val shouldAct: Boolean,
    val actionType: String, // "NONE", "OPEN_URL", "OPEN_APP", "READ_SCREEN", "SCROLL_DOWN", "SCROLL_UP", "BACK"
    val target: String,
    val reason: String,
    val requiresConfirmation: Boolean
)

data class AgentBlueprint(
    val name: String,
    val role: String,
    val description: String,
    val systemPrompt: String,
    val iconKey: String = "sparkles",
    val allowedTools: List<String> = emptyList(),
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048,
    val timeoutSeconds: Int = 30,
    val maxRetries: Int = 1,
    val streamingEnabled: Boolean = true,
    val externalUrl: String = "",
    val githubUrl: String = ""
)

class FirebaseAiEngine {
    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val planSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Brief overview of the execution plan"),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "agentName" to Schema.string(description = "Exact name of the selected agent"),
                        "subTask" to Schema.string(description = "Concise, self-contained task instruction"),
                        "parallelGroup" to Schema.integer(description = "Group number; tasks with same group run in parallel")
                    )
                ),
                description = "2 to 4 concrete steps assigned to available agents"
            )
        )
    )

    private fun createPlanModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryPlanModel: GenerativeModel by lazy {
        createPlanModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackPlanModel: GenerativeModel by lazy {
        createPlanModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val memorySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short 3-5 word title for this memory"),
            "content" to Schema.string(description = "Durable fact or preference worth saving"),
            "category" to Schema.enumeration(
                values = listOf("LONG_TERM", "PREFERENCE", "PROJECT", "SHORT_TERM"),
                description = "Best fitting memory category"
            ),
            "tags" to Schema.string(description = "Comma-separated keywords")
        )
    )

    private fun createMemoryModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = memorySchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryMemoryModel by lazy {
        createMemoryModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val fallbackMemoryModel by lazy {
        createMemoryModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val agentBlueprintSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Concise 2-3 word specialized agent name"),
            "role" to Schema.string(description = "Short specialist role title"),
            "description" to Schema.string(description = "One-line summary of what this agent does"),
            "systemPrompt" to Schema.string(description = "Detailed, actionable system prompt defining expertise, tone, and constraints"),
            "iconKey" to Schema.enumeration(
                values = listOf("sparkles", "code", "public", "folder", "search", "phone", "memory", "hub", "visibility", "chat"),
                description = "Best matching icon key"
            ),
            "allowedTools" to Schema.array(
                items = Schema.enumeration(
                    values = listOf("browser", "coding", "file_manager", "android_control", "web_search", "calculator", "clock", "battery", "mcp_http", "custom_api"),
                    description = "Allowed tool identifier"
                ),
                description = "Tools this specialized agent should have enabled"
            ),
            "temperature" to Schema.double(description = "Sampling temperature from 0.0 to 1.5"),
            "maxTokens" to Schema.integer(description = "Recommended max tokens between 512 and 8192"),
            "timeoutSeconds" to Schema.integer(description = "Timeout in seconds between 10 and 120"),
            "maxRetries" to Schema.integer(description = "Retry count between 0 and 3"),
            "externalUrl" to Schema.string(description = "Optional HTTPS URL mentioned in the prompt, or empty string"),
            "githubUrl" to Schema.string(description = "Optional GitHub URL mentioned in the prompt, or empty string")
        )
    )

    private fun createBlueprintModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentBlueprintSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryBlueprintModel by lazy {
        createBlueprintModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val fallbackBlueprintModel by lazy {
        createBlueprintModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryChatModel,
        fallback: GenerativeModel = fallbackChatModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        systemPrompt: String,
        historyPairs: List<Pair<String, String>>,
        userMessage: String,
        onChunk: (String) -> Unit
    ): String {
        val history: List<Content> = buildList {
            add(content("user") { text("System instructions:\n$systemPrompt") })
            add(content("model") { text("Understood. I will follow these instructions.") })
            historyPairs.forEach { (role, text) ->
                val mappedRole = if (role == "assistant" || role == "model") "model" else "user"
                add(content(mappedRole) { text(text) })
            }
        }
        return try {
            runWithFallback { model ->
                val chat = model.startChat(history = history)
                val sb = StringBuilder()
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        onChunk(sb.toString())
                    }
                }
                sb.toString()
            }
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val lower = msg.lowercase()
            if ("app check" in lower || "token is invalid" in lower || "api_key" in lower || "quota" in lower) {
                val fallbackMsg = "Notice: Firebase AI authentication / App Check check failed ($msg). For sideloaded APKs, please open Settings -> AI Providers and configure NVIDIA NIM, Groq, or OpenAI for unconstrained access."
                onChunk(fallbackMsg)
                fallbackMsg
            } else {
                throw e
            }
        }
    }

    suspend fun generateOnce(prompt: String): String {
        return runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            sb.toString()
        }
    }

    suspend fun analyzeImage(
        bitmap: Bitmap,
        instruction: String,
        onChunk: (String) -> Unit
    ): String {
        val prompt = content {
            text(instruction)
            image(bitmap)
        }
        return runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onChunk(sb.toString())
                }
            }
            sb.toString()
        }
    }

    suspend fun createMultiAgentPlan(
        goal: String,
        availableAgents: List<String>
    ): MultiAgentPlan {
        val prompt = """
            You are IRONMAN's DAG task orchestrator.
            Goal: $goal
            Available agents: ${availableAgents.joinToString(", ")}
            Break this goal into 2 to 4 concrete sub-tasks assigned to the best matching agents from the list.
            Assign parallelGroup=1 for independent tasks that can run simultaneously, and higher numbers for synthesis/follow-up steps.
        """.trimIndent()

        val rawJson = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        val json = JSONObject(rawJson)
        val summary = json.optString("summary", "Coordinated multi-agent plan")
        val arr = json.optJSONArray("steps")
        val steps = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        PlannedSubTask(
                            agentName = obj.optString("agentName", availableAgents.firstOrNull() ?: "Main Orchestrator"),
                            subTask = obj.optString("subTask", goal),
                            parallelGroup = obj.optInt("parallelGroup", 1)
                        )
                    )
                }
            }
        }
        return MultiAgentPlan(summary, steps)
    }

    suspend fun extractMemoryFact(text: String): Triple<String, String, Pair<String, String>> {
        val prompt = """
            Extract the single most useful durable memory fact from this text:
            "$text"
        """.trimIndent()
        val rawJson = runWithFallback(primaryMemoryModel, fallbackMemoryModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        val json = JSONObject(rawJson)
        return Triple(
            json.optString("title", "Saved Note"),
            json.optString("content", text),
            json.optString("category", "LONG_TERM") to json.optString("tags", "")
        )
    }

    suspend fun generateAgentBlueprint(naturalLanguageSpec: String): AgentBlueprint {
        val prompt = """
            You are IRONMAN's Agent Architect.
            Turn the user's natural-language request (English, Hindi, or Hinglish) into a complete custom specialized AI agent configuration.
            User request: "$naturalLanguageSpec"
            Pick only relevant allowedTools from: browser, coding, file_manager, android_control, web_search, calculator, clock, battery, mcp_http, custom_api.
            Keep systemPrompt sharp, structured, and ready for production use.
        """.trimIndent()
        return runCatching {
            val rawJson = runWithFallback(primaryBlueprintModel, fallbackBlueprintModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            val json = JSONObject(rawJson)
            val toolsArr = json.optJSONArray("allowedTools")
            val tools = buildList {
                if (toolsArr != null) {
                    for (i in 0 until toolsArr.length()) {
                        val t = toolsArr.optString(i).trim()
                        if (t.isNotBlank()) add(t)
                    }
                }
            }
            AgentBlueprint(
                name = json.optString("name", "Custom Specialist").trim(),
                role = json.optString("role", "Specialist Agent").trim(),
                description = json.optString("description", naturalLanguageSpec.take(100)).trim(),
                systemPrompt = json.optString("systemPrompt", naturalLanguageSpec).trim(),
                iconKey = json.optString("iconKey", "sparkles").trim(),
                allowedTools = tools,
                temperature = json.optDouble("temperature", 0.7).toFloat().coerceIn(0f, 2f),
                maxTokens = json.optInt("maxTokens", 2048).coerceIn(256, 16384),
                timeoutSeconds = json.optInt("timeoutSeconds", 30).coerceIn(5, 180),
                maxRetries = json.optInt("maxRetries", 1).coerceIn(0, 3),
                streamingEnabled = true,
                externalUrl = json.optString("externalUrl", "").trim(),
                githubUrl = json.optString("githubUrl", "").trim()
            )
        }.getOrElse {
            fallbackAgentBlueprint(naturalLanguageSpec)
        }
    }

    private fun fallbackAgentBlueprint(spec: String): AgentBlueprint {
        val lower = spec.lowercase()
        val tools = buildList {
            if ("browser" in lower || "web" in lower || "url" in lower) add("browser")
            if ("search" in lower || "research" in lower) add("web_search")
            if ("code" in lower || "kotlin" in lower || "debug" in lower || "github" in lower) add("coding")
            if ("file" in lower || "doc" in lower || "note" in lower || "save" in lower) add("file_manager")
            if ("click" in lower || "screen" in lower || "android" in lower || "app" in lower) add("android_control")
            if ("api" in lower || "http" in lower || "custom" in lower) add("custom_api")
            if ("mcp" in lower) add("mcp_http")
            if ("calc" in lower || "math" in lower) add("calculator")
        }
        val urlMatch = Regex("""https?://[^\s"'<>]+""").findAll(spec).map { it.value }.toList()
        val github = urlMatch.firstOrNull { "github.com" in it.lowercase() }.orEmpty()
        val otherUrl = when {
            "antigravity" in lower -> urlMatch.firstOrNull { "antigravity" in it.lowercase() } ?: "https://antigravity.google"
            else -> urlMatch.firstOrNull { "github.com" !in it.lowercase() }.orEmpty()
        }
        val temp = when {
            "code" in lower || "debug" in lower || "strict" in lower || "exact" in lower -> 0.25f
            "creative" in lower || "story" in lower || "brainstorm" in lower -> 1.0f
            else -> 0.6f
        }
        val icon = when {
            "code" in lower || "github" in lower -> "code"
            "browser" in lower || "web" in lower -> "public"
            "file" in lower -> "folder"
            "search" in lower -> "search"
            "android" in lower || "phone" in lower -> "phone"
            else -> "sparkles"
        }
        val shortName = spec.trim().split(Regex("\\s+")).take(3).joinToString(" ")
            .replaceFirstChar { it.uppercase() }
            .ifBlank { "Custom Specialist" }
        return AgentBlueprint(
            name = shortName,
            role = "Custom Specialist",
            description = spec.trim().take(120),
            systemPrompt = "You are a specialized AI agent inside IRONMAN.\nGoal & behavior: ${spec.trim()}\nAlways respond concisely, verify tool outcomes, and never expose private keys.",
            iconKey = icon,
            allowedTools = tools.distinct(),
            temperature = temp,
            maxTokens = 2048,
            timeoutSeconds = 30,
            maxRetries = 1,
            streamingEnabled = true,
            externalUrl = otherUrl,
            githubUrl = github
        )
    }
}
