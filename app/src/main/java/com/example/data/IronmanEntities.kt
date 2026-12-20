package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class MemoryCategory(val label: String) {
    SHORT_TERM("Short-term"),
    LONG_TERM("Long-term"),
    PREFERENCE("Preference"),
    PROJECT("Project"),
    TASK_HISTORY("Task History"),
    AGENT("Agent")
}

enum class ProviderType(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresApiKey: Boolean
) {
    FIREBASE_GEMINI(
        displayName = "Ironman Neural Core",
        defaultBaseUrl = "firebase://ai-logic",
        defaultModel = "gemini-4-hydrogen",
        requiresApiKey = false
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresApiKey = true
    ),
    ANTHROPIC(
        displayName = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-sonnet-4-20250514",
        requiresApiKey = true
    ),
    GEMINI_API(
        displayName = "Gemini API",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-2.5-flash",
        requiresApiKey = true
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "google/gemini-2.5-flash",
        requiresApiKey = true
    ),
    OLLAMA(
        displayName = "Ollama (Local)",
        defaultBaseUrl = "http://10.0.2.2:11434/v1",
        defaultModel = "llama3.2",
        requiresApiKey = false
    ),
    CUSTOM_OPENAI(
        displayName = "Custom OpenAI-Compat",
        defaultBaseUrl = "https://your-endpoint.com/v1",
        defaultModel = "default",
        requiresApiKey = false
    )
}

enum class AuthType(val label: String) {
    NONE("None"),
    BEARER("Bearer Token"),
    X_API_KEY("X-API-Key"),
    CUSTOM_HEADER("Custom Header")
}

enum class VoiceLanguage(val label: String, val localeTag: String) {
    ENGLISH("English", "en-US"),
    HINDI("Hindi", "hi-IN"),
    HINGLISH("Hinglish", "en-IN")
}

enum class TtsEngine(val label: String) {
    ANDROID_TTS("Android Speech Engine"),
    KOKORO_REMOTE("Kokoro Open TTS (Remote)")
}

enum class ThemeMode(val label: String) {
    DARK("Obsidian Dark"),
    LIGHT("Crystal Light")
}

enum class OrbState(val statusLabel: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    EXECUTING("Executing"),
    ERROR("Attention")
}

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val agentName: String = "Orchestrator",
    val providerLabel: String = "Ironman Core",
    val latencyMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = MemoryCategory.LONG_TERM.name,
    val tags: String = "",
    val importance: Int = 3, // 1..5
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_providers")
data class AiProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val providerType: String,
    val baseUrl: String,
    val endpointPath: String = "/chat/completions",
    val modelId: String,
    val authType: String = AuthType.BEARER.name,
    val customHeadersJson: String = "",
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048,
    val timeoutSeconds: Int = 30,
    val streamingEnabled: Boolean = true,
    val isDefault: Boolean = false,
    val isFallback: Boolean = false,
    val secretAlias: String = "",
    val lastTestStatus: String = "Untested",
    val lastLatencyMs: Long = 0L
)

data class AgentToolOption(
    val key: String,
    val label: String
)

val IRONMAN_AGENT_TOOLS = listOf(
    AgentToolOption("browser", "Browser"),
    AgentToolOption("coding", "Coding"),
    AgentToolOption("file_manager", "File Manager"),
    AgentToolOption("android_control", "Android Control"),
    AgentToolOption("web_search", "Web Search"),
    AgentToolOption("calculator", "Calculator"),
    AgentToolOption("clock", "Clock"),
    AgentToolOption("battery", "Battery"),
    AgentToolOption("mcp_http", "MCP HTTP"),
    AgentToolOption("custom_api", "Custom API")
)

@Entity(tableName = "agents")
data class AgentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String,
    val description: String,
    val systemPrompt: String,
    val iconKey: String,
    val isCustom: Boolean = false,
    val isEnabled: Boolean = true,
    val lastRunStatus: String = "Standby",
    val runCount: Int = 0,
    val allowedTools: String = "",
    val providerId: String = "",
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048,
    val timeoutSeconds: Int = 30,
    val maxRetries: Int = 1,
    val streamingEnabled: Boolean = true,
    val attachedFiles: String = "",
    val externalUrl: String = "",
    val githubUrl: String = ""
)

@Entity(tableName = "execution_logs")
data class ExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val agentName: String,
    val action: String,
    val detail: String,
    val status: String, // "SUCCESS", "DENIED", "PENDING", "ERROR", "CANCELLED"
    val requiresConfirmation: Boolean = false,
    val verified: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val runId: String,
    val stepOrder: Int,
    val agentName: String,
    val subTask: String,
    val resultSummary: String = "",
    val status: String = "QUEUED", // "QUEUED", "RUNNING", "DONE", "ERROR", "CANCELLED"
    val timestamp: Long = System.currentTimeMillis()
)
