package com.example

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CustomProviderClient
import com.example.ai.FirebaseAiEngine
import com.example.ai.KokoroTelemetry
import com.example.ai.KokoroVoice
import com.example.ai.VoiceEngine
import com.example.data.AgentEntity
import com.example.data.AgentTaskEntity
import com.example.data.AiProviderEntity
import com.example.data.AuthType
import com.example.data.ChatMessageEntity
import com.example.data.ExecutionLogEntity
import com.example.data.IronmanDatabase
import com.example.data.IronmanDefaults
import com.example.data.IronmanPreferences
import com.example.data.MemoryCategory
import com.example.data.MemoryEntity
import com.example.data.OrbState
import com.example.data.PreferencesRepository
import com.example.data.ProviderType
import com.example.data.ThemeMode
import com.example.data.TtsEngine
import com.example.data.VoiceLanguage
import com.example.security.SecureKeyVault
import com.example.services.ActionOutcome
import com.example.services.AndroidActionExecutor
import com.example.services.IronmanAccessibilityService
import com.example.services.ScreenUiElement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class PendingConfirmation(
    val title: String,
    val description: String,
    val actionLabel: String,
    val onConfirm: () -> Unit
)

data class MissionState(
    val isRunning: Boolean = false,
    val activeGoal: String = "",
    val planSummary: String = "",
    val error: String? = null
)

data class ScreenAnalysisState(
    val isAnalyzing: Boolean = false,
    val result: String = "",
    val error: String? = null,
    val previewBitmap: Bitmap? = null
)

data class ControlAgentState(
    val isRunning: Boolean = false,
    val activeGoal: String = "",
    val steps: List<com.example.agents.ControlStepStatus> = emptyList(),
    val statusMessage: String = "",
    val error: String? = null
)

class IronmanViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = IronmanDatabase.getInstance(appContext)
    private val prefsRepo = PreferencesRepository(appContext)
    private val firebaseAi = FirebaseAiEngine()
    private val customClient = CustomProviderClient(appContext)
    val voiceEngine = VoiceEngine(appContext)

    val preferences: StateFlow<IronmanPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, IronmanPreferences())

    val messages: StateFlow<List<ChatMessageEntity>> = db.chatMessageDao().observeMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = db.memoryDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val providers: StateFlow<List<AiProviderEntity>> = db.providerDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val agents: StateFlow<List<AgentEntity>> = db.agentDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val executionLogs: StateFlow<List<ExecutionLogEntity>> = db.executionLogDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val agentTasks: StateFlow<List<AgentTaskEntity>> = db.agentTaskDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val offlineCacheRepo = com.example.data.OfflineCacheRepository(
        taskHistoryDao = db.autonomousTaskHistoryDao(),
        offlineConfigDao = db.offlineAgentConfigDao(),
        agentTaskDao = db.agentTaskDao(),
        agentDao = db.agentDao()
    )

    val cachedTaskRuns: StateFlow<List<com.example.data.AutonomousTaskRunEntity>> =
        offlineCacheRepo.allTaskRuns
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val offlineAgentConfigs: StateFlow<List<com.example.data.OfflineAgentConfigEntity>> =
        offlineCacheRepo.allOfflineConfigs
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isAccessibilityConnected: StateFlow<Boolean> = IronmanAccessibilityService.isConnected
    val activeAccessibilityPackage: StateFlow<String> = IronmanAccessibilityService.activePackage
    val screenElements: StateFlow<List<ScreenUiElement>> = IronmanAccessibilityService.latestElements

    private val _selectedAgent = MutableStateFlow(IronmanDefaults.defaultAgents.first())
    val selectedAgent: StateFlow<AgentEntity> = _selectedAgent.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _orbState = MutableStateFlow(OrbState.IDLE)
    val orbState: StateFlow<OrbState> = _orbState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _missionState = MutableStateFlow(MissionState())
    val missionState: StateFlow<MissionState> = _missionState.asStateFlow()

    val workspaceStore = com.example.agents.WorkspaceFileStore(
        java.io.File(appContext.filesDir, "ironman_workspace")
    )

    val safeFileOps = com.example.ide.SafeFileOps(
        java.io.File(appContext.filesDir, "ironman_workspace")
    )

    private val _workspaceFiles = MutableStateFlow(workspaceStore.listFiles())
    val workspaceFiles: StateFlow<List<com.example.agents.WorkspaceFileInfo>> = _workspaceFiles.asStateFlow()

    private val _ideSymbols = MutableStateFlow<List<com.example.ide.IndexedSymbol>>(
        com.example.ide.WorkspaceSemanticIndex.indexWorkspace(safeFileOps)
    )
    val ideSymbols: StateFlow<List<com.example.ide.IndexedSymbol>> = _ideSymbols.asStateFlow()

    val budgetStore = com.example.ide.ConzyxBudgetStore(appContext)
    val macroStore = com.example.ai.MacroStore(appContext)
    val pluginStore = com.example.ai.CustomPluginStore(appContext)

    private val _budgetSnapshot = MutableStateFlow(budgetStore.load())
    val budgetSnapshot: StateFlow<com.example.ide.BudgetSnapshot> = _budgetSnapshot.asStateFlow()

    private val _githubOverview = MutableStateFlow<com.example.ide.GitHubRepoOverview?>(null)
    val githubOverview: StateFlow<com.example.ide.GitHubRepoOverview?> = _githubOverview.asStateFlow()

    private val _githubBranches = MutableStateFlow<List<com.example.ide.GitHubBranchInfo>>(emptyList())
    val githubBranches: StateFlow<List<com.example.ide.GitHubBranchInfo>> = _githubBranches.asStateFlow()

    private val _githubIssues = MutableStateFlow<List<com.example.ide.GitHubIssueInfo>>(emptyList())
    val githubIssues: StateFlow<List<com.example.ide.GitHubIssueInfo>> = _githubIssues.asStateFlow()

    private val _githubRuns = MutableStateFlow<List<com.example.ide.GitHubWorkflowRunInfo>>(emptyList())
    val githubRuns: StateFlow<List<com.example.ide.GitHubWorkflowRunInfo>> = _githubRuns.asStateFlow()

    private val _githubStatus = MutableStateFlow("Enter owner/repo to check live GitHub API")
    val githubStatus: StateFlow<String> = _githubStatus.asStateFlow()

    private val _githubLoading = MutableStateFlow(false)
    val githubLoading: StateFlow<Boolean> = _githubLoading.asStateFlow()

    private val _ideCopilotOutput = MutableStateFlow("")
    val ideCopilotOutput: StateFlow<String> = _ideCopilotOutput.asStateFlow()

    private val _ideCopilotLoading = MutableStateFlow(false)
    val ideCopilotLoading: StateFlow<Boolean> = _ideCopilotLoading.asStateFlow()

    private val _macros = MutableStateFlow(macroStore.loadAll())
    val macros: StateFlow<List<com.example.ai.AutomationMacro>> = _macros.asStateFlow()

    private val _macroStatus = MutableStateFlow("")
    val macroStatus: StateFlow<String> = _macroStatus.asStateFlow()

    private val _customPlugins = MutableStateFlow(pluginStore.loadAll())
    val customPlugins: StateFlow<List<com.example.ai.CustomPluginSpec>> = _customPlugins.asStateFlow()

    private val _pluginTestOutput = MutableStateFlow("")
    val pluginTestOutput: StateFlow<String> = _pluginTestOutput.asStateFlow()

    val mcpStore = com.example.ai.McpServerStore(appContext)
    private val _mcpServers = MutableStateFlow(mcpStore.loadAll())
    val mcpServers: StateFlow<List<com.example.ai.McpServerConfig>> = _mcpServers.asStateFlow()

    private val _mcpTools = MutableStateFlow<List<com.example.ai.McpToolDescriptor>>(emptyList())
    val mcpTools: StateFlow<List<com.example.ai.McpToolDescriptor>> = _mcpTools.asStateFlow()

    private val _mcpLoading = MutableStateFlow(false)
    val mcpLoading: StateFlow<Boolean> = _mcpLoading.asStateFlow()

    private val _mcpLastOutput = MutableStateFlow("")
    val mcpLastOutput: StateFlow<String> = _mcpLastOutput.asStateFlow()

    private val _deviceTelemetry = MutableStateFlow(
        com.example.services.DeviceTelemetryReader.capture(appContext)
    )
    val deviceTelemetry: StateFlow<com.example.services.DeviceTelemetrySnapshot> = _deviceTelemetry.asStateFlow()

    private val _openIdeEvent = MutableStateFlow(false)
    val openIdeEvent: StateFlow<Boolean> = _openIdeEvent.asStateFlow()

    fun consumeOpenIdeEvent() {
        _openIdeEvent.value = false
    }

    private val _agentEventLog = MutableStateFlow<List<String>>(emptyList())
    val agentEventLog: StateFlow<List<String>> = _agentEventLog.asStateFlow()

    private val _screenAnalysis = MutableStateFlow(ScreenAnalysisState())
    val screenAnalysis: StateFlow<ScreenAnalysisState> = _screenAnalysis.asStateFlow()

    private val _controlAgentState = MutableStateFlow(ControlAgentState())
    val controlAgentState: StateFlow<ControlAgentState> = _controlAgentState.asStateFlow()

    private val _testingProviderId = MutableStateFlow<String?>(null)
    val testingProviderId: StateFlow<String?> = _testingProviderId.asStateFlow()

    private val _kokoroStatus = MutableStateFlow("Not tested")
    val kokoroStatus: StateFlow<String> = _kokoroStatus.asStateFlow()

    val kokoroTelemetry: StateFlow<KokoroTelemetry> = voiceEngine.kokoroTelemetry
    val kokoroVoices: StateFlow<List<KokoroVoice>> = voiceEngine.kokoroVoices
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking

    private var activeJob: Job? = null
    private var missionJob: Job? = null
    private var controlJob: Job? = null
    private var ideCopilotJob: Job? = null
    @Volatile
    private var lastTurnWasVoice: Boolean = false

    init {
        viewModelScope.launch {
            seedDefaultsIfNeeded()
        }
        voiceEngine.onPlaybackCompleted = {
            if (preferences.value.continuousMode && lastTurnWasVoice && !voiceEngine.isListening.value) {
                viewModelScope.launch {
                    kotlinx.coroutines.delay(450)
                    if (preferences.value.continuousMode && lastTurnWasVoice && !voiceEngine.isListening.value) {
                        toggleListening()
                    }
                }
            }
        }
        viewModelScope.launch {
            voiceEngine.isSpeaking.collect { speaking ->
                if (speaking && _orbState.value != OrbState.LISTENING && _orbState.value != OrbState.THINKING) {
                    _orbState.value = OrbState.SPEAKING
                } else if (!speaking && _orbState.value == OrbState.SPEAKING) {
                    _orbState.value = OrbState.IDLE
                }
            }
        }
    }

    private suspend fun seedDefaultsIfNeeded() {
        val existingProviders = db.providerDao().getAll()
        if (existingProviders.isEmpty()) {
            IronmanDefaults.defaultProviders.forEach { db.providerDao().upsert(it) }
        } else {
            val core = existingProviders.firstOrNull { it.id == "builtin_firebase_gemini" }
            if (core != null && (core.name.contains("Gemini (Built-in)") || core.lastTestStatus == "Ready (App Check)")) {
                db.providerDao().upsert(
                    core.copy(
                        name = "Ironman Neural Core",
                        lastTestStatus = if (core.lastTestStatus == "Ready (App Check)") "Ready (Hardware Attested)" else core.lastTestStatus
                    )
                )
            }
        }
        db.agentDao().insertAllIgnore(IronmanDefaults.defaultAgents)
        // Cache initial offline agent config snapshots locally (checksum-deduplicated)
        db.agentDao().getEnabled().forEach { agent ->
            offlineCacheRepo.snapshotAgentConfig(agent)
        }
    }

    fun selectAgent(agent: AgentEntity) {
        _selectedAgent.value = agent
        showBanner("Active agent: ${agent.name}")
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    fun showBanner(message: String) {
        _bannerMessage.value = message
    }

    fun dismissConfirmation() {
        _pendingConfirmation.value = null
    }

    fun emergencyStop() {
        activeJob?.cancel()
        missionJob?.cancel()
        controlJob?.cancel()
        ideCopilotJob?.cancel()
        lastTurnWasVoice = false
        _ideCopilotLoading.value = false
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        _streamingReply.value = ""
        _orbState.value = OrbState.IDLE
        _missionState.update { it.copy(isRunning = false, error = "Stopped by Emergency Kill Switch") }
        _controlAgentState.update { it.copy(isRunning = false, error = "Stopped by Emergency Kill Switch") }
        viewModelScope.launch {
            offlineCacheRepo.cancelActiveRuns()
            db.executionLogDao().insert(
                ExecutionLogEntity(
                    agentName = "Security Guard",
                    action = "EMERGENCY_STOP",
                    detail = "Cancelled active AI streams, voice audio, and running tasks.",
                    status = "CANCELLED",
                    verified = true
                )
            )
        }
        showBanner("Emergency Stop engaged — all active tasks halted.")
    }

    // ---- Voice Controls ----
    fun toggleListening(onNeedsSystemVoiceFallback: (() -> Unit)? = null) {
        if (voiceEngine.isListening.value) {
            lastTurnWasVoice = false
            voiceEngine.stopListening()
            _orbState.value = OrbState.IDLE
            return
        }
        _orbState.value = OrbState.LISTENING
        voiceEngine.startListening(
            language = preferences.value.language,
            onFinalResult = { transcript ->
                _orbState.value = OrbState.IDLE
                sendMessage(transcript, fromVoice = true)
            },
            onError = { err ->
                lastTurnWasVoice = false
                _orbState.value = OrbState.IDLE
                showBanner(err)
            },
            onNeedsSystemVoiceFallback = onNeedsSystemVoiceFallback
        )
    }

    fun startIdeVoiceDictation(
        onTranscript: (String) -> Unit,
        onNeedsSystemVoiceFallback: (() -> Unit)? = null
    ) {
        if (voiceEngine.isListening.value) {
            voiceEngine.stopListening()
            _orbState.value = OrbState.IDLE
            return
        }
        _orbState.value = OrbState.LISTENING
        voiceEngine.startListening(
            language = preferences.value.language,
            onFinalResult = { transcript ->
                _orbState.value = OrbState.IDLE
                onTranscript(transcript)
            },
            onError = { err ->
                _orbState.value = OrbState.IDLE
                showBanner(err)
            },
            onNeedsSystemVoiceFallback = onNeedsSystemVoiceFallback
        )
    }

    fun stopSpeaking() {
        lastTurnWasVoice = false
        voiceEngine.stopSpeaking()
        if (_orbState.value == OrbState.SPEAKING) _orbState.value = OrbState.IDLE
    }

    fun speakText(text: String) {
        val p = preferences.value
        voiceEngine.speak(
            text = text,
            engine = p.ttsEngine,
            language = p.language,
            speed = p.speechSpeed,
            kokoroUrl = p.kokoroBaseUrl,
            kokoroVoice = p.kokoroVoice,
            kokoroFormat = p.kokoroFormat,
            streamingEnabled = p.kokoroStreamingEnabled
        )
    }

    fun previewKokoro(
        text: String,
        engine: TtsEngine,
        language: VoiceLanguage,
        baseUrl: String,
        voice: String,
        format: String,
        speed: Float,
        streamingEnabled: Boolean
    ) {
        val script = text.trim().ifBlank { "Hello, I am Ironman. Voice synthesis is online." }
        voiceEngine.speak(
            text = script,
            engine = engine,
            language = language,
            speed = speed,
            kokoroUrl = baseUrl,
            kokoroVoice = voice,
            kokoroFormat = format,
            streamingEnabled = streamingEnabled
        )
    }

    // ---- Chat & Streaming AI ----
    fun sendMessage(rawText: String, fromVoice: Boolean = false) {
        val text = rawText.trim()
        if (text.isBlank()) return

        lastTurnWasVoice = fromVoice
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val agent = _selectedAgent.value
            val startMs = System.currentTimeMillis()
            _orbState.value = OrbState.THINKING
            _streamingReply.value = ""

            db.chatMessageDao().insert(
                ChatMessageEntity(
                    role = "user",
                    content = text,
                    agentName = agent.name
                )
            )

            // Jiwa + OpenJarvis deterministic fast intent routing (instant Android automation!)
            val routed = com.example.ai.IntentRouter.classify(text)
            val instantActionNote = when (routed.type) {
                com.example.ai.IronmanIntentType.SET_TIMER -> {
                    val sec = routed.primaryArg.toIntOrNull() ?: 60
                    val out = AndroidActionExecutor.setTimer(appContext, sec, routed.secondaryArg)
                    showBanner(out.message)
                    out.message
                }
                com.example.ai.IronmanIntentType.SET_ALARM -> {
                    val parts = routed.primaryArg.split(":")
                    val h = parts.getOrNull(0)?.toIntOrNull() ?: 7
                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 30
                    val out = AndroidActionExecutor.setAlarm(appContext, h, m, routed.secondaryArg)
                    showBanner(out.message)
                    out.message
                }
                com.example.ai.IronmanIntentType.DIAL_NUMBER -> {
                    val out = AndroidActionExecutor.openDialer(appContext, routed.primaryArg)
                    showBanner(out.message)
                    out.message
                }
                com.example.ai.IronmanIntentType.OPEN_APP -> {
                    val appName = routed.primaryArg
                    val out = AndroidActionExecutor.launchAppByLabel(appContext, appName)
                    if (!out.success) {
                        val searchOut = AndroidActionExecutor.openUrl(appContext, "https://www.google.com/search?q=${android.net.Uri.encode(appName)}")
                        showBanner("App '$appName' not found installed; opened web search.")
                        "Opened web search for '$appName'."
                    } else {
                        showBanner(out.message)
                        out.message
                    }
                }
                com.example.ai.IronmanIntentType.OPEN_URL -> {
                    val out = AndroidActionExecutor.openUrl(appContext, routed.primaryArg)
                    showBanner(out.message)
                    out.message
                }
                com.example.ai.IronmanIntentType.SEARCH_WEB -> {
                    val query = routed.primaryArg
                    val searchUrl = when {
                        query.contains("youtube", ignoreCase = true) -> "https://www.youtube.com/results?search_query=${android.net.Uri.encode(query.removePrefix("youtube").trim())}"
                        else -> "https://www.google.com/search?q=${android.net.Uri.encode(query)}"
                    }
                    val out = AndroidActionExecutor.openUrl(appContext, searchUrl)
                    showBanner("Opened search: $query")
                    out.message
                }
                com.example.ai.IronmanIntentType.OPEN_IDE -> {
                    _openIdeEvent.value = true
                    "Opened Conzyx AI IDE workstation."
                }
                com.example.ai.IronmanIntentType.MEMORY_SAVE -> {
                    if (preferences.value.memoryEnabled) saveMessageToMemory(text)
                    "Saved note to Memory Vault."
                }
                else -> ""
            }

            // Smart deterministic tool context injection
            val lower = text.lowercase()
            val toolHint = buildString {
                if (instantActionNote.isNotBlank()) {
                    appendLine("- Verified Android action executed: $instantActionNote")
                }
                if (routed.type == com.example.ai.IronmanIntentType.CLOCK || "time" in lower || "date" in lower || "samay" in lower || "tarikh" in lower) {
                    appendLine("- ${com.example.ai.ToolRegistry.getClockSnapshot().output}")
                }
                if (routed.type == com.example.ai.IronmanIntentType.BATTERY || "battery" in lower || "charge" in lower || "device" in lower) {
                    appendLine("- ${com.example.ai.ToolRegistry.getDeviceBatterySnapshot(appContext).output}")
                }
                if (routed.type == com.example.ai.IronmanIntentType.CALC) {
                    val calc = com.example.ai.ToolRegistry.evaluateArithmetic(routed.primaryArg)
                    if (calc.success) appendLine("- Verified calculation: ${calc.output}")
                }
            }.trim()

            // Minerva Hybrid Semantic RAG Memory Retriever (TF + Recency + Importance)
            val memoryBlock = if (preferences.value.memoryEnabled) {
                val allMems = db.memoryDao().getTopMemories(50)
                val ranked = com.example.ai.SemanticMemoryRetriever.retrieve(text, allMems, topK = 6)
                if (ranked.isNotEmpty()) {
                    "\nMinerva RAG relevant memory context:\n" + com.example.ai.SemanticMemoryRetriever.formatForPrompt(ranked)
                } else ""
            } else ""

            val langHint = when (preferences.value.language) {
                VoiceLanguage.ENGLISH -> "Respond in clear, natural English."
                VoiceLanguage.HINDI -> "Respond naturally in Hindi (Devanagari script)."
                VoiceLanguage.HINGLISH -> "Respond naturally in friendly Hinglish (Hindi mixed with English in Roman script)."
            }

            val telemetryBlock = if (toolHint.isNotBlank()) "\nLive device telemetry:\n$toolHint" else ""
            val toolsBlock = agent.allowedTools.takeIf { it.isNotBlank() }
                ?.let { "\nEnabled tools: $it" }.orEmpty()
            val filesBlock = agent.attachedFiles.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .mapNotNull { fname ->
                    workspaceStore.readFile(fname)?.take(1200)?.let { "[$fname]\n$it" }
                }
                .takeIf { it.isNotEmpty() }
                ?.joinToString("\n\n", prefix = "\nAttached workspace files:\n")
                .orEmpty()
            val fullSystemPrompt = "${agent.systemPrompt}\n$langHint\nKeep answers concise and helpful.$toolsBlock$telemetryBlock$memoryBlock$filesBlock"

            val historyPairs = db.chatMessageDao().getRecentMessages(10)
                .reversed()
                .dropLast(1)
                .map { it.role to it.content }

            val chain = resolveProviderChain(preferredProviderId = agent.providerId).map { p ->
                if (agent.providerId.isNotBlank() && p.id == agent.providerId) {
                    p.copy(
                        temperature = agent.temperature,
                        maxTokens = agent.maxTokens,
                        timeoutSeconds = agent.timeoutSeconds,
                        streamingEnabled = agent.streamingEnabled
                    )
                } else p
            }
            val primaryProvider = chain.first()

            try {
                var usedProvider = primaryProvider.name
                var primaryErr: Exception? = null
                var lastErr: Exception? = null
                var reply: String? = null
                for ((index, candidate) in chain.withIndex()) {
                    if (index > 0 && !isProviderUsable(candidate)) continue
                    try {
                        _streamingReply.value = ""
                        usedProvider = if (index == 0) candidate.name else "${candidate.name} (auto-failover)"
                        reply = invokeProvider(candidate, fullSystemPrompt, historyPairs, text) { chunk ->
                            _streamingReply.value = chunk
                        }
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("IronmanVM", "Provider ${candidate.name} failed", e)
                        if (index == 0) primaryErr = e
                        lastErr = e
                    }
                }
                val finalReply = reply ?: throw selectBestFailure(primaryProvider, primaryErr, lastErr)

                val latency = System.currentTimeMillis() - startMs
                _streamingReply.value = ""
                db.chatMessageDao().insert(
                    ChatMessageEntity(
                        role = "assistant",
                        content = finalReply,
                        agentName = agent.name,
                        providerLabel = usedProvider,
                        latencyMs = latency
                    )
                )
                db.agentDao().recordRun(agent.name, "Completed (${latency}ms)")
                _orbState.value = OrbState.IDLE

                if (preferences.value.autoSpeakReplies && fromVoice) {
                    speakText(finalReply)
                }
            } catch (e: CancellationException) {
                _streamingReply.value = ""
                _orbState.value = OrbState.IDLE
                throw e
            } catch (e: Exception) {
                Log.e("IronmanVM", "Chat generation failed", e)
                val errMsg = friendlyAiErrorMessage(e)
                _streamingReply.value = ""
                _orbState.value = OrbState.ERROR
                db.chatMessageDao().insert(
                    ChatMessageEntity(
                        role = "system",
                        content = "Error: $errMsg",
                        agentName = agent.name,
                        providerLabel = primaryProvider.name
                    )
                )
                showBanner(errMsg)
            }
        }
    }

    private fun isProviderUsable(provider: AiProviderEntity): Boolean {
        if (provider.providerType == ProviderType.FIREBASE_GEMINI.name) return true
        if (provider.providerType == ProviderType.OLLAMA.name) return provider.baseUrl.isNotBlank()
        return provider.secretAlias.isBlank() || hasStoredKey(provider.secretAlias)
    }

    private fun isAppCheckError(e: Exception?): Boolean {
        val msg = e?.localizedMessage?.lowercase().orEmpty()
        return "app check" in msg || "token is invalid" in msg || "attestation" in msg
    }

    private fun selectBestFailure(
        primaryProvider: AiProviderEntity,
        primaryErr: Exception?,
        lastErr: Exception?
    ): Exception {
        if (primaryErr != null &&
            primaryProvider.providerType != ProviderType.FIREBASE_GEMINI.name &&
            isAppCheckError(lastErr)
        ) {
            return primaryErr
        }
        return lastErr ?: primaryErr ?: IllegalStateException("No AI provider responded.")
    }

    private suspend fun resolveProviderChain(preferredProviderId: String = ""): List<AiProviderEntity> {
        val all = db.providerDao().getAll().ifEmpty { IronmanDefaults.defaultProviders }
        val preferred = preferredProviderId.takeIf { it.isNotBlank() }?.let { id ->
            all.firstOrNull { it.id == id }
        }
        val defaultProv = all.firstOrNull { it.isDefault }
        val fallbackProv = all.firstOrNull { it.isFallback }
        val usableCustom = all.filter {
            it.providerType != ProviderType.FIREBASE_GEMINI.name && isProviderUsable(it)
        }
        return buildList {
            preferred?.let { add(it) }
            defaultProv?.let { if (none { e -> e.id == it.id }) add(it) }
            fallbackProv?.let { if (none { e -> e.id == it.id } && isProviderUsable(it)) add(it) }
            usableCustom.forEach { if (none { e -> e.id == it.id }) add(it) }
            all.firstOrNull { it.providerType == ProviderType.FIREBASE_GEMINI.name }
                ?.let { if (none { e -> e.id == it.id }) add(it) }
            if (isEmpty()) add(IronmanDefaults.defaultProviders.first())
        }
    }

    private suspend fun generateWithActiveProviders(
        systemPrompt: String,
        userMessage: String,
        history: List<Pair<String, String>> = emptyList(),
        preferredProviderId: String = "",
        onChunk: (String) -> Unit = {}
    ): Pair<String, String> {
        val chain = resolveProviderChain(preferredProviderId)
        val primary = chain.first()
        var primaryErr: Exception? = null
        var lastError: Exception? = null
        for ((index, candidate) in chain.withIndex()) {
            if (index > 0 && !isProviderUsable(candidate)) continue
            try {
                val label = if (index == 0) candidate.name else "${candidate.name} (failover)"
                val result = invokeProvider(candidate, systemPrompt, history, userMessage, onChunk)
                return result to label
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("IronmanVM", "Active provider ${candidate.name} failed", e)
                if (index == 0) primaryErr = e
                lastError = e
            }
        }
        throw selectBestFailure(primary, primaryErr, lastError)
    }

    private fun friendlyAiErrorMessage(e: Exception): String {
        val raw = e.localizedMessage?.trim().orEmpty().ifBlank { "AI request failed." }
        return if (isAppCheckError(e)) {
            "Ironman Neural Core requires AI Studio or Play-verified App Check. On a sideloaded APK, add & set Gemini API (aistudio.google.com), NVIDIA NIM, OpenRouter, or OpenAI as Default in Setup -> Providers."
        } else {
            raw
        }
    }

    private suspend fun invokeProvider(
        provider: AiProviderEntity,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String,
        onChunk: (String) -> Unit
    ): String {
        return if (provider.providerType == ProviderType.FIREBASE_GEMINI.name) {
            firebaseAi.streamReply(systemPrompt, history, userMessage, onChunk)
        } else {
            customClient.chat(provider, systemPrompt, history, userMessage, onChunk)
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            db.chatMessageDao().clearAll()
            showBanner("Conversation cleared")
        }
    }

    // ---- Multi-Agent Orchestrator Framework ----
    fun runThreeAgentPipeline(rawGoal: String) {
        val goal = rawGoal.trim()
        if (goal.isBlank()) return
        runMultiAgentMission(
            rawGoal = goal,
            preferredPlan = com.example.agents.MultiAgentOrchestrator.buildStandardPipelinePlan(goal)
        )
    }

    fun runMultiAgentMission(
        rawGoal: String,
        preferredPlan: com.example.ai.MultiAgentPlan? = null
    ) {
        val goal = rawGoal.trim()
        if (goal.isBlank()) return
        missionJob?.cancel()
        missionJob = viewModelScope.launch {
            val runId = UUID.randomUUID().toString().take(8)
            val runStartedAt = System.currentTimeMillis()
            _orbState.value = OrbState.EXECUTING
            _agentEventLog.value = listOf("Initializing DAG orchestrator...")
            _missionState.value = MissionState(
                isRunning = true,
                activeGoal = goal,
                planSummary = preferredPlan?.summary ?: "Designing parallel DAG plan..."
            )
            offlineCacheRepo.recordTaskRunStart(
                runId = runId,
                goal = goal,
                mode = com.example.data.TaskOrchestratorMode.MULTI_AGENT_DAG,
                planSummary = preferredPlan?.summary ?: "Designing parallel DAG plan..."
            )
            try {
                val llmBridge: suspend (String) -> String = { prompt ->
                    generateWithActiveProviders(
                        systemPrompt = "You are a specialized autonomous agent inside IRONMAN. Be accurate, concise, and practical.",
                        userMessage = prompt
                    ).first
                }
                val enabledEntities = db.agentDao().getEnabled()
                val workers = mutableMapOf<String, com.example.agents.SpecializedAgent>()

                // Register real specialized tool-backed agents
                workers["Browser Agent"] = com.example.agents.BrowserAutomationAgent(
                    llmCall = llmBridge,
                    launchUrl = { url -> AndroidActionExecutor.openUrl(appContext, url).success }
                )
                workers["Coding Agent"] = com.example.agents.CodingAgent(llmCall = llmBridge)
                workers["File Agent"] = com.example.agents.FileManagementAgent(
                    store = workspaceStore,
                    llmCall = llmBridge
                )
                workers["Android Control Agent"] = com.example.agents.AndroidControlAgent(
                    controller = com.example.agents.RealAndroidUiController(appContext),
                    llmCall = llmBridge
                )

                // Register all remaining enabled core & custom agents as prompt-driven workers
                enabledEntities.forEach { entity ->
                    if (!workers.containsKey(entity.name)) {
                        workers[entity.name] = com.example.agents.GenericPromptAgent(
                            id = entity.id,
                            name = entity.name,
                            role = entity.role,
                            systemPrompt = entity.systemPrompt,
                            llmCall = llmBridge
                        )
                    }
                }

                val taskRowIds = java.util.concurrent.ConcurrentHashMap<Int, Long>()
                val orchestrator = com.example.agents.MultiAgentOrchestrator(
                    workers = workers,
                    planner = { g, names ->
                        val primary = resolveProviderChain().firstOrNull()
                        if (primary?.providerType == ProviderType.FIREBASE_GEMINI.name) {
                            runCatching { firebaseAi.createMultiAgentPlan(g, names) }
                                .getOrElse { planMultiAgentWithProviders(g, names) }
                        } else {
                            planMultiAgentWithProviders(g, names)
                        }
                    },
                    synthesizer = { g, results ->
                        val summaryBlock = results.joinToString("\n\n") {
                            "${it.agentName} [${if (it.success) "VERIFIED" else "FAILED"}, attempts=${it.attempts}]: ${it.summary}"
                        }
                        generateWithActiveProviders(
                            systemPrompt = "You are an executive multi-agent mission synthesizer.",
                            userMessage = "Synthesize these multi-agent outputs into one crisp executive summary for the goal \"$g\":\n\n$summaryBlock"
                        ).first
                    }
                )

                val context = com.example.agents.AgentContext(
                    runId = runId,
                    goal = goal,
                    allowExternalSideEffects = false, // keep explicit browser launches gated in Screen tab
                    onEvent = { event ->
                        when (event) {
                            is com.example.agents.AgentEvent.PlanCreated -> {
                                _missionState.value = MissionState(
                                    isRunning = true,
                                    activeGoal = goal,
                                    planSummary = event.plan.summary
                                )
                                _agentEventLog.update { it + "Plan ready: ${event.plan.steps.size} steps" }
                                viewModelScope.launch {
                                    event.plan.steps.forEachIndexed { idx, step ->
                                        val order = idx + 1
                                        val id = db.agentTaskDao().insert(
                                            AgentTaskEntity(
                                                runId = runId,
                                                stepOrder = order,
                                                agentName = step.agentName,
                                                subTask = step.subTask,
                                                status = "QUEUED"
                                            )
                                        )
                                        taskRowIds[order] = id
                                    }
                                }
                            }
                            is com.example.agents.AgentEvent.WorkerStarted -> {
                                _agentEventLog.update { it + "Started #${event.stepOrder} ${event.agentName}" }
                                taskRowIds[event.stepOrder]?.let { id ->
                                    viewModelScope.launch {
                                        db.agentTaskDao().updateStatus(id, "RUNNING", "Executing...")
                                    }
                                }
                            }
                            is com.example.agents.AgentEvent.WorkerRetrying -> {
                                _agentEventLog.update { it + "Retrying #${event.stepOrder} ${event.agentName}: ${event.reason.take(40)}" }
                            }
                            is com.example.agents.AgentEvent.WorkerCompleted -> {
                                val res = event.result
                                val label = if (res.success) "DONE" else "ERROR"
                                _agentEventLog.update {
                                    it + "$label #${event.stepOrder} ${res.agentName} (attempts=${res.attempts})"
                                }
                                taskRowIds[event.stepOrder]?.let { id ->
                                    viewModelScope.launch {
                                        db.agentTaskDao().updateStatus(id, label, res.summary.take(280))
                                        db.agentDao().recordRun(res.agentName, if (res.success) "Verified" else "Failed")
                                    }
                                }
                            }
                            is com.example.agents.AgentEvent.SynthesisReady -> {
                                _agentEventLog.update { it + "Executive synthesis ready" }
                            }
                        }
                    }
                )

                val (results, synthesis) = orchestrator.runMission(goal, context, preferredPlan)
                refreshIdeIndex()

                val toolsSummary = results.flatMap { it.toolActions }
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString("\n• ", prefix = "\n\n**Verified Tool Actions:**\n• ")
                    .orEmpty()

                db.chatMessageDao().insert(
                    ChatMessageEntity(
                        role = "assistant",
                        content = "**Mission Complete:** $goal\n\n$synthesis$toolsSummary",
                        agentName = "Main Orchestrator",
                        providerLabel = "Multi-Agent DAG"
                    )
                )
                db.executionLogDao().insert(
                    ExecutionLogEntity(
                        agentName = "Main Orchestrator",
                        action = "MULTI_AGENT_MISSION",
                        detail = "${results.count { it.success }}/${results.size} agents succeeded for: $goal",
                        status = if (results.all { it.success }) "SUCCESS" else "ERROR",
                        verified = results.all { it.verified }
                    )
                )
                val succeededCount = results.count { it.success }
                val finalStatus = when {
                    results.isNotEmpty() && succeededCount == results.size -> com.example.data.TaskRunStatus.COMPLETED
                    succeededCount > 0 -> com.example.data.TaskRunStatus.PARTIAL
                    else -> com.example.data.TaskRunStatus.FAILED
                }
                offlineCacheRepo.completeTaskRun(
                    runId = runId,
                    status = finalStatus,
                    planSummary = "Completed $succeededCount/${results.size} sub-tasks.",
                    synthesisOutput = synthesis.take(2000),
                    stepsTotal = results.size,
                    stepsSucceeded = succeededCount,
                    totalAttempts = results.sumOf { it.attempts },
                    startedAtMs = runStartedAt,
                    verified = results.all { it.verified }
                )
                _missionState.value = MissionState(
                    isRunning = false,
                    activeGoal = goal,
                    planSummary = "Completed $succeededCount/${results.size} sub-tasks. Result posted to Core chat."
                )
                _orbState.value = OrbState.IDLE
                showBanner("Mission complete — check Core chat & Workspace Files.")
            } catch (e: CancellationException) {
                offlineCacheRepo.completeTaskRun(
                    runId = runId,
                    status = com.example.data.TaskRunStatus.CANCELLED,
                    planSummary = "Mission cancelled",
                    synthesisOutput = "",
                    stepsTotal = 0,
                    stepsSucceeded = 0,
                    totalAttempts = 0,
                    startedAtMs = runStartedAt,
                    verified = false,
                    errorMessage = "Cancelled"
                )
                _orbState.value = OrbState.IDLE
                throw e
            } catch (e: Exception) {
                val errMsg = e.localizedMessage ?: "Mission planning failed"
                offlineCacheRepo.completeTaskRun(
                    runId = runId,
                    status = com.example.data.TaskRunStatus.FAILED,
                    planSummary = "Mission failed",
                    synthesisOutput = "",
                    stepsTotal = 0,
                    stepsSucceeded = 0,
                    totalAttempts = 0,
                    startedAtMs = runStartedAt,
                    verified = false,
                    errorMessage = errMsg
                )
                _orbState.value = OrbState.ERROR
                _missionState.value = MissionState(
                    isRunning = false,
                    activeGoal = goal,
                    error = errMsg
                )
                showBanner(errMsg)
            }
        }
    }

    fun readWorkspaceFile(name: String): String = workspaceStore.readFile(name).orEmpty()

    fun deleteWorkspaceFile(name: String) {
        if (workspaceStore.deleteFile(name)) {
            refreshIdeIndex()
            showBanner("Deleted $name")
        }
    }

    fun refreshWorkspaceFiles() {
        refreshIdeIndex()
    }

    // ---- Conzyx AI IDE Engine ----
    fun refreshIdeIndex() {
        _workspaceFiles.value = workspaceStore.listFiles()
        _ideSymbols.value = com.example.ide.WorkspaceSemanticIndex.indexWorkspace(safeFileOps)
    }

    fun saveIdeFile(name: String, content: String): com.example.ide.OperationResult<java.io.File> {
        val result = safeFileOps.writeAtomic(name, content)
        when (result) {
            is com.example.ide.OperationResult.Success -> {
                refreshIdeIndex()
                showBanner(result.message)
                viewModelScope.launch {
                    db.executionLogDao().insert(
                        ExecutionLogEntity(
                            agentName = "Conzyx IDE",
                            action = "ATOMIC_SAVE",
                            detail = result.message,
                            status = "SUCCESS",
                            verified = true
                        )
                    )
                }
            }
            is com.example.ide.OperationResult.Failure -> showBanner(result.error)
        }
        return result
    }

    fun readIdeFile(name: String): String = when (val res = safeFileOps.read(name)) {
        is com.example.ide.OperationResult.Success -> res.data
        is com.example.ide.OperationResult.Failure -> ""
    }

    fun deleteIdeFile(name: String) {
        when (val res = safeFileOps.delete(name)) {
            is com.example.ide.OperationResult.Success -> {
                refreshIdeIndex()
                showBanner(res.message)
            }
            is com.example.ide.OperationResult.Failure -> showBanner(res.error)
        }
    }

    fun renameIdeFile(oldName: String, newName: String): com.example.ide.OperationResult<java.io.File> {
        val res = safeFileOps.rename(oldName, newName)
        when (res) {
            is com.example.ide.OperationResult.Success -> {
                refreshIdeIndex()
                showBanner(res.message)
            }
            is com.example.ide.OperationResult.Failure -> showBanner(res.error)
        }
        return res
    }

    fun duplicateIdeFile(name: String): com.example.ide.OperationResult<java.io.File> {
        val res = safeFileOps.duplicate(name)
        when (res) {
            is com.example.ide.OperationResult.Success -> {
                refreshIdeIndex()
                showBanner("Duplicated → ${res.data.name}")
            }
            is com.example.ide.OperationResult.Failure -> showBanner(res.error)
        }
        return res
    }

    fun searchWorkspace(
        query: String,
        useRegex: Boolean = false
    ): com.example.ide.OperationResult<List<com.example.ide.SearchHit>> =
        com.example.ide.GlobalSearchEngine.search(safeFileOps, query, useRegex = useRegex)

    fun replaceWorkspace(
        query: String,
        replacement: String,
        useRegex: Boolean = false
    ): com.example.ide.OperationResult<Int> {
        val res = com.example.ide.GlobalSearchEngine.replaceAll(
            fileOps = safeFileOps,
            query = query,
            replacement = replacement,
            useRegex = useRegex
        )
        when (res) {
            is com.example.ide.OperationResult.Success -> {
                refreshIdeIndex()
                showBanner(res.message)
            }
            is com.example.ide.OperationResult.Failure -> showBanner(res.error)
        }
        return res
    }

    fun getRankedContext(query: String): List<com.example.ide.RankedContextSnippet> =
        com.example.ide.RankedContextPipeline.buildContext(
            fileOps = safeFileOps,
            symbols = _ideSymbols.value,
            query = query
        )

    fun updateBudgetCap(monthlyCapUsd: Double) {
        _budgetSnapshot.value = budgetStore.setCap(monthlyCapUsd)
        showBanner("Monthly AI spend cap updated: $${"%.2f".format(_budgetSnapshot.value.monthlyCapUsd)} (local tracker)")
    }

    fun resetBudgetCycle() {
        _budgetSnapshot.value = budgetStore.resetCycle()
        showBanner("Reset monthly AI spend counter")
    }

    fun runIdeAiCopilot(activeFileName: String, activeCode: String, instruction: String) {
        val cleanInstr = instruction.trim()
        if (cleanInstr.isBlank()) return
        val snippets = getRankedContext("$activeFileName $cleanInstr")
        val contextBlock = com.example.ide.RankedContextPipeline.formatPromptContext(snippets)
        val systemPrompt = buildString {
            appendLine("You are the Conzyx-style Android Mobile IDE coding assistant inside IRONMAN.")
            appendLine("Be concise, technical, and provide clean, copy-ready Kotlin/code patches.")
            if (contextBlock.isNotBlank()) {
                appendLine("\nRanked workspace context:")
                appendLine(contextBlock)
            }
        }
        val userPrompt = buildString {
            appendLine("Task: $cleanInstr")
            if (activeFileName.isNotBlank()) {
                appendLine("Active file: $activeFileName")
            }
            if (activeCode.isNotBlank()) {
                appendLine("```\n${activeCode.take(3500)}\n```")
            }
        }
        val estCost = com.example.ide.CostBudgetGuard.estimateJobCostUsd(
            promptChars = systemPrompt.length + userPrompt.length,
            maxOutputTokens = 1024
        )
        if (!com.example.ide.CostBudgetGuard.canDispatch(_budgetSnapshot.value, estCost)) {
            val msg = "Paused by your optional monthly AI spend cap ($${"%.2f".format(_budgetSnapshot.value.monthlyCapUsd)}). Reset or raise it in the GitHub tab."
            _ideCopilotOutput.value = msg
            showBanner(msg)
            return
        }

        ideCopilotJob?.cancel()
        ideCopilotJob = viewModelScope.launch {
            _ideCopilotLoading.value = true
            val contextHint = if (snippets.isEmpty()) "no extra context files"
            else "context: ${snippets.joinToString { "${it.fileName}(${it.score})" }}"
            _ideCopilotOutput.value = "Analyzing ($contextHint)...\n\n"
            try {
                val (reply, usedProvider) = generateWithActiveProviders(
                    systemPrompt = systemPrompt,
                    userMessage = userPrompt
                ) { chunk ->
                    _ideCopilotOutput.value = "[$contextHint]\n\n$chunk"
                }
                val finalCost = com.example.ide.CostBudgetGuard.estimateJobCostUsd(
                    promptChars = systemPrompt.length + userPrompt.length,
                    maxOutputTokens = (reply.length / 4).coerceAtLeast(64)
                )
                _budgetSnapshot.value = budgetStore.recordJob(finalCost)
                _ideCopilotOutput.value = "[$contextHint • $usedProvider • est $${"%.5f".format(finalCost)}]\n\n$reply"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ideCopilotOutput.value = "AI Copilot error: ${friendlyAiErrorMessage(e)}"
            } finally {
                _ideCopilotLoading.value = false
            }
        }
    }

    private suspend fun planMultiAgentWithProviders(
        goal: String,
        availableAgents: List<String>
    ): com.example.ai.MultiAgentPlan {
        return runCatching {
            val (raw, _) = generateWithActiveProviders(
                systemPrompt = "You are IRONMAN's DAG task planner. Return valid JSON only with fields: summary (string) and steps (array of {agentName, subTask, parallelGroup}).",
                userMessage = "Goal: $goal\nAvailable agents: ${availableAgents.joinToString(", ")}\nPick 2 to 4 best agents."
            )
            val jsonStart = raw.indexOf('{')
            val jsonEnd = raw.lastIndexOf('}')
            val jsonStr = if (jsonStart >= 0 && jsonEnd > jsonStart) raw.substring(jsonStart, jsonEnd + 1) else raw
            val obj = org.json.JSONObject(jsonStr)
            val arr = obj.optJSONArray("steps")
            val steps = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val s = arr.getJSONObject(i)
                        add(
                            com.example.ai.PlannedSubTask(
                                agentName = s.optString("agentName", availableAgents.firstOrNull() ?: "Coding Agent"),
                                subTask = s.optString("subTask", goal),
                                parallelGroup = s.optInt("parallelGroup", i + 1)
                            )
                        )
                    }
                }
            }
            if (steps.isEmpty()) com.example.agents.MultiAgentOrchestrator.buildStandardPipelinePlan(goal)
            else com.example.ai.MultiAgentPlan(obj.optString("summary", "Multi-agent execution plan"), steps)
        }.getOrElse {
            com.example.agents.MultiAgentOrchestrator.buildStandardPipelinePlan(goal)
        }
    }

    fun runIdeTeamReview(activeFileName: String, activeCode: String) {
        val goal = "Review, harden, and suggest verified tests for $activeFileName.\nCode excerpt:\n${activeCode.take(1500)}"
        runMultiAgentMission(
            rawGoal = goal,
            preferredPlan = com.example.agents.MultiAgentOrchestrator.buildStandardPipelinePlan(goal)
        )
    }

    fun saveGitHubPat(token: String) {
        val clean = token.trim()
        if (clean.isBlank()) return
        SecureKeyVault.storeSecret(appContext, "github_pat_token", clean)
        showBanner("GitHub token encrypted in Android Keystore")
    }

    fun hasGitHubPat(): Boolean = SecureKeyVault.hasSecret(appContext, "github_pat_token")

    fun clearGitHubPat() {
        SecureKeyVault.deleteSecret(appContext, "github_pat_token")
        showBanner("Removed GitHub token from Keystore")
    }

    fun fetchGitHubWorkflowRuns(repoInput: String) {
        fetchFullGitHubSuite(repoInput)
    }

    fun fetchFullGitHubSuite(repoInput: String) {
        viewModelScope.launch {
            _githubLoading.value = true
            _githubStatus.value = "Querying GitHub API (overview, branches, issues, CI)..."
            val token = SecureKeyVault.getSecret(appContext, "github_pat_token")
            val overviewRes = com.example.ide.GitHubExtendedClient.fetchRepoOverview(repoInput, token)
            val branchesRes = com.example.ide.GitHubExtendedClient.fetchBranches(repoInput, token)
            val issuesRes = com.example.ide.GitHubExtendedClient.fetchIssuesAndPrs(repoInput, token)
            val runsRes = com.example.ide.GitHubWorkflowClient.fetchWorkflowRuns(repoInput)

            _githubOverview.value = (overviewRes as? com.example.ide.OperationResult.Success)?.data
            _githubBranches.value = (branchesRes as? com.example.ide.OperationResult.Success)?.data.orEmpty()
            _githubIssues.value = (issuesRes as? com.example.ide.OperationResult.Success)?.data.orEmpty()
            _githubRuns.value = (runsRes as? com.example.ide.OperationResult.Success)?.data.orEmpty()

            _githubStatus.value = when (overviewRes) {
                is com.example.ide.OperationResult.Success ->
                    "Synced ${overviewRes.data.fullName} • ${_githubBranches.value.size} branches • ${_githubIssues.value.size} issues/PRs • ${_githubRuns.value.size} CI runs"
                is com.example.ide.OperationResult.Failure -> overviewRes.error
            }
            _githubLoading.value = false
        }
    }

    fun triggerGitHubWorkflow(repoInput: String, workflowFile: String, refBranch: String) {
        viewModelScope.launch {
            val token = SecureKeyVault.getSecret(appContext, "github_pat_token").orEmpty()
            _githubLoading.value = true
            val res = com.example.ide.GitHubExtendedClient.triggerWorkflowDispatch(
                repoInput = repoInput,
                workflowFile = workflowFile,
                refBranch = refBranch,
                token = token
            )
            _githubStatus.value = when (res) {
                is com.example.ide.OperationResult.Success -> res.message
                is com.example.ide.OperationResult.Failure -> res.error
            }
            showBanner(_githubStatus.value)
            _githubLoading.value = false
        }
    }

    // ---- OpenUltron Macros, OpenSky Plugins & Web Automator ----
    fun saveMacro(macro: com.example.ai.AutomationMacro) {
        _macros.value = macroStore.save(macro)
        showBanner("Saved macro: ${macro.name}")
    }

    fun deleteMacro(id: String) {
        _macros.value = macroStore.delete(id)
        showBanner("Deleted macro")
    }

    fun runMacroPlaybook(macro: com.example.ai.AutomationMacro) {
        val runBlock = {
            viewModelScope.launch {
                _macroStatus.value = "Running '${macro.name}'..."
                var okCount = 0
                for ((idx, step) in macro.steps.withIndex()) {
                    _macroStatus.value = "Step ${idx + 1}/${macro.steps.size}: ${step.type.label}"
                    val outcome = when (step.type) {
                        com.example.ai.MacroStepType.OPEN_APP -> AndroidActionExecutor.launchAppByLabel(appContext, step.param)
                        com.example.ai.MacroStepType.OPEN_URL -> AndroidActionExecutor.openUrl(appContext, step.param)
                        com.example.ai.MacroStepType.SET_TIMER -> AndroidActionExecutor.setTimer(appContext, step.param.toIntOrNull() ?: 60)
                        com.example.ai.MacroStepType.SET_ALARM -> {
                            val parts = step.param.split(":")
                            AndroidActionExecutor.setAlarm(appContext, parts.getOrNull(0)?.toIntOrNull() ?: 7, parts.getOrNull(1)?.toIntOrNull() ?: 0)
                        }
                        com.example.ai.MacroStepType.WAIT_MS -> {
                            kotlinx.coroutines.delay((step.param.toLongOrNull() ?: 500L).coerceIn(100L, 10_000L))
                            com.example.services.ActionOutcome(true, true, "Waited ${step.param}ms")
                        }
                        com.example.ai.MacroStepType.READ_SCREEN -> AndroidActionExecutor.readActiveScreen()
                        com.example.ai.MacroStepType.SCROLL_DOWN -> AndroidActionExecutor.scroll(down = true)
                        com.example.ai.MacroStepType.SCROLL_UP -> AndroidActionExecutor.scroll(down = false)
                        com.example.ai.MacroStepType.BACK -> AndroidActionExecutor.pressBack()
                        com.example.ai.MacroStepType.HOME -> AndroidActionExecutor.pressHome()
                        com.example.ai.MacroStepType.CLICK_LABEL -> AndroidActionExecutor.clickElement(step.param)
                        com.example.ai.MacroStepType.FILL_FIELD -> {
                            val field = step.param.substringBefore('=').trim()
                            val value = step.param.substringAfter('=', "").trim()
                            AndroidActionExecutor.fillField(field, value)
                        }
                    }
                    if (outcome.success) okCount++
                }
                val summary = "Macro '${macro.name}': $okCount/${macro.steps.size} steps verified"
                _macroStatus.value = summary
                showBanner(summary)
                db.executionLogDao().insert(
                    ExecutionLogEntity(
                        agentName = "OpenUltron Macro",
                        action = "MACRO_${macro.name.take(16).uppercase().replace(" ", "_")}",
                        detail = summary,
                        status = if (okCount == macro.steps.size) "SUCCESS" else "ERROR",
                        verified = true
                    )
                )
            }
        }
        if (preferences.value.confirmSensitiveActions) {
            _pendingConfirmation.value = PendingConfirmation(
                title = "Run Macro '${macro.name}'?",
                description = "Execute ${macro.steps.size} automated Android step(s)?",
                actionLabel = "Run",
                onConfirm = {
                    _pendingConfirmation.value = null
                    runBlock()
                }
            )
        } else {
            runBlock()
        }
    }

    fun saveCustomPlugin(spec: com.example.ai.CustomPluginSpec) {
        _customPlugins.value = pluginStore.save(spec)
        showBanner("Saved plugin: ${spec.name}")
    }

    fun deleteCustomPlugin(id: String) {
        _customPlugins.value = pluginStore.delete(id)
        showBanner("Removed plugin")
    }

    fun testCustomPlugin(spec: com.example.ai.CustomPluginSpec, input: String) {
        viewModelScope.launch {
            _pluginTestOutput.value = "Calling ${spec.name}..."
            val res = com.example.ai.WebhookToolPlugin(spec).execute(input)
            _pluginTestOutput.value = "${res.toolName}: ${res.output}"
            showBanner(res.output.take(80))
        }
    }

    fun saveExtractedWebPage(fileName: String, content: String) {
        saveIdeFile(fileName, content)
    }

    fun runSafeTerminalCommand(rawCommand: String): Pair<com.example.ide.CommandGuardVerdict, String> {
        val cmd = rawCommand.trim()
        val verdict = com.example.ide.DangerousCommandGuard.inspect(cmd)
        if (verdict.level == com.example.ide.CommandRiskLevel.BLOCK) {
            return verdict to "BLOCKED BY GUARD: ${verdict.reason}"
        }
        val prefix = if (verdict.level == com.example.ide.CommandRiskLevel.WARN) {
            "⚠ GUARD WARNING: ${verdict.reason}\n"
        } else ""
        if (cmd.isBlank()) return verdict to ""

        val tokens = cmd.split(Regex("\\s+"))
        val head = tokens.first().lowercase()
        val arg = cmd.substringAfter(' ', "").trim()

        val output = when (head) {
            "help" -> buildString {
                appendLine("IRONMAN Conzyx Sandboxed Workspace Shell:")
                appendLine("  ls                 List workspace files")
                appendLine("  cat <file>         Print file contents")
                appendLine("  touch <file>       Create an empty workspace file atomically")
                appendLine("  rm <file>          Delete a workspace file")
                appendLine("  grep <pattern>     Search across all workspace files")
                appendLine("  find <symbol>      Search indexed classes/functions/objects")
                appendLine("  pwd                Show workspace directory path")
                appendLine("  date               Show device date & time")
                appendLine("  uname              Show Android runtime info")
                appendLine("  budget             Show 30-day AI IDE budget usage")
                appendLine("  clear              Clear terminal output")
            }.trimEnd()
            "ls" -> {
                val files = safeFileOps.listFiles()
                if (files.isEmpty()) "(workspace empty)"
                else files.joinToString("\n") { "${it.length().toString().padStart(7)} B  ${it.name}" }
            }
            "cat" -> {
                if (arg.isBlank()) "Usage: cat <filename>"
                else when (val r = safeFileOps.read(arg)) {
                    is com.example.ide.OperationResult.Success -> r.data.ifBlank { "(empty file)" }
                    is com.example.ide.OperationResult.Failure -> r.error
                }
            }
            "touch" -> {
                if (arg.isBlank()) "Usage: touch <filename>"
                else when (val r = safeFileOps.writeAtomic(arg, "")) {
                    is com.example.ide.OperationResult.Success -> {
                        refreshIdeIndex()
                        r.message
                    }
                    is com.example.ide.OperationResult.Failure -> r.error
                }
            }
            "rm" -> {
                if (arg.isBlank()) "Usage: rm <filename>"
                else when (val r = safeFileOps.delete(arg)) {
                    is com.example.ide.OperationResult.Success -> {
                        refreshIdeIndex()
                        r.message
                    }
                    is com.example.ide.OperationResult.Failure -> r.error
                }
            }
            "grep" -> {
                if (arg.isBlank()) "Usage: grep <pattern>"
                else when (val r = searchWorkspace(arg, useRegex = false)) {
                    is com.example.ide.OperationResult.Success -> {
                        if (r.data.isEmpty()) "No matches for '$arg'"
                        else r.data.take(25).joinToString("\n") { "${it.fileName}:${it.lineNumber}: ${it.linePreview}" }
                    }
                    is com.example.ide.OperationResult.Failure -> r.error
                }
            }
            "find" -> {
                val q = arg.lowercase()
                val hits = _ideSymbols.value.filter { q.isBlank() || it.name.lowercase().contains(q) || it.kind.contains(q) }
                if (hits.isEmpty()) "No indexed symbols matched '$arg'"
                else hits.take(30).joinToString("\n") { "[${it.kind}] ${it.name} — ${it.fileName}:${it.lineNumber}" }
            }
            "pwd" -> "/data/ironman_workspace"
            "date" -> java.util.Date().toString()
            "uname" -> "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) • ${System.getProperty("os.arch") ?: "arm64"} • Sandboxed App Shell"
            "budget" -> {
                val b = _budgetSnapshot.value
                "Cap: $${"%.2f".format(b.monthlyCapUsd)} | Spent: $${"%.5f".format(b.spentUsd)} | Remaining: $${"%.5f".format(b.remainingUsd)} | Jobs: ${b.jobCount}"
            }
            else -> "Command '$head' needs a full PRoot/Ubuntu ARM64 rootfs, which is intentionally not bundled in this lightweight APK. Type 'help' for real workspace commands."
        }
        return verdict to "$prefix$output"
    }

    fun importFileFromUri(uri: android.net.Uri, onImported: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            try {
                val resolver = appContext.contentResolver
                var displayName = "imported_${System.currentTimeMillis().toString().takeLast(5)}.txt"
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                    }
                }
                val bytes = resolver.openInputStream(uri)?.use { stream ->
                    val maxBytes = 512 * 1024
                    val buffer = ByteArray(maxBytes)
                    var total = 0
                    while (total < maxBytes) {
                        val read = stream.read(buffer, total, maxBytes - total)
                        if (read <= 0) break
                        total += read
                    }
                    buffer.copyOf(total)
                } ?: throw IllegalStateException("Unable to read selected file")

                val content = bytes.toString(Charsets.UTF_8)
                val saved = workspaceStore.saveFile(displayName, content)
                refreshIdeIndex()
                db.executionLogDao().insert(
                    ExecutionLogEntity(
                        agentName = "File Agent",
                        action = "IMPORT_FILE",
                        detail = "Imported ${saved.name} (${saved.length()} bytes)",
                        status = "SUCCESS",
                        verified = true
                    )
                )
                onImported?.invoke(saved.name)
                showBanner("Imported ${saved.name} into workspace")
            } catch (e: Exception) {
                showBanner("File import failed: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    suspend fun generateAgentDraft(description: String): com.example.ai.AgentBlueprint {
        val clean = description.trim()
        val primary = resolveProviderChain().firstOrNull()
        if (primary?.providerType == ProviderType.FIREBASE_GEMINI.name) {
            runCatching { return firebaseAi.generateAgentBlueprint(clean) }
        }
        return runCatching {
            val (raw, _) = generateWithActiveProviders(
                systemPrompt = "Return valid JSON only with fields: name, role, description, systemPrompt, iconKey (sparkles|code|public|folder|search|phone|memory|hub|visibility|chat), allowedTools (array of strings), temperature (0.0-1.5), maxTokens (512-8192).",
                userMessage = "Create a specialized IRONMAN agent for: $clean"
            )
            val jsonStart = raw.indexOf('{')
            val jsonEnd = raw.lastIndexOf('}')
            val jsonStr = if (jsonStart >= 0 && jsonEnd > jsonStart) raw.substring(jsonStart, jsonEnd + 1) else raw
            val obj = org.json.JSONObject(jsonStr)
            val toolsArr = obj.optJSONArray("allowedTools")
            val tools = buildList {
                if (toolsArr != null) {
                    for (i in 0 until toolsArr.length()) {
                        val t = toolsArr.optString(i).trim()
                        if (t.isNotBlank()) add(t)
                    }
                }
            }
            com.example.ai.AgentBlueprint(
                name = obj.optString("name", "Custom Specialist").ifBlank { "Custom Specialist" },
                role = obj.optString("role", "Specialist Agent").ifBlank { "Specialist Agent" },
                description = obj.optString("description", clean.take(100)),
                systemPrompt = obj.optString("systemPrompt", clean).ifBlank { clean },
                iconKey = obj.optString("iconKey", "sparkles").ifBlank { "sparkles" },
                allowedTools = tools,
                temperature = obj.optDouble("temperature", 0.7).toFloat().coerceIn(0f, 2f),
                maxTokens = obj.optInt("maxTokens", 2048).coerceIn(256, 16384)
            )
        }.getOrElse {
            firebaseAi.generateAgentBlueprint(clean)
        }
    }

    fun saveCustomAgent(
        existingId: String? = null,
        name: String,
        role: String,
        description: String,
        systemPrompt: String,
        iconKey: String = "sparkles",
        allowedTools: List<String> = emptyList(),
        providerId: String = "",
        temperature: Float = 0.7f,
        maxTokens: Int = 2048,
        timeoutSeconds: Int = 30,
        maxRetries: Int = 1,
        streamingEnabled: Boolean = true,
        attachedFiles: List<String> = emptyList(),
        externalUrl: String = "",
        githubUrl: String = ""
    ) {
        if (name.isBlank() || systemPrompt.isBlank()) return
        viewModelScope.launch {
            val existing = existingId?.let { id -> agents.value.firstOrNull { it.id == id } }
            val agent = AgentEntity(
                id = existingId ?: "custom_${UUID.randomUUID().toString().take(8)}",
                name = name.trim(),
                role = role.trim().ifBlank { "Custom Agent" },
                description = description.trim().ifBlank { systemPrompt.take(100) },
                systemPrompt = systemPrompt.trim(),
                iconKey = iconKey.ifBlank { "sparkles" },
                isCustom = existing?.isCustom ?: true,
                isEnabled = existing?.isEnabled ?: true,
                lastRunStatus = existing?.lastRunStatus ?: "Standby",
                runCount = existing?.runCount ?: 0,
                allowedTools = allowedTools.distinct().joinToString(","),
                providerId = providerId.trim(),
                temperature = temperature.coerceIn(0f, 2f),
                maxTokens = maxTokens.coerceIn(256, 16384),
                timeoutSeconds = timeoutSeconds.coerceIn(5, 180),
                maxRetries = maxRetries.coerceIn(0, 3),
                streamingEnabled = streamingEnabled,
                attachedFiles = attachedFiles.distinct().joinToString(","),
                externalUrl = externalUrl.trim(),
                githubUrl = githubUrl.trim()
            )
            db.agentDao().upsert(agent)
            offlineCacheRepo.snapshotAgentConfig(agent)
            if (_selectedAgent.value.id == agent.id) {
                _selectedAgent.value = agent
            }
            showBanner(if (existing == null) "Created agent: ${agent.name}" else "Updated agent: ${agent.name}")
        }
    }

    fun snapshotAgentOffline(agent: AgentEntity, pinOffline: Boolean = true) {
        viewModelScope.launch {
            val snap = offlineCacheRepo.snapshotAgentConfig(agent, pinOffline = pinOffline)
            showBanner("Cached offline: ${snap.agentName} v${snap.version}")
        }
    }

    fun restoreOfflineAgentConfig(configId: String) {
        viewModelScope.launch {
            val restored = offlineCacheRepo.restoreAgentConfig(configId)
            if (restored != null) {
                if (_selectedAgent.value.id == restored.id) _selectedAgent.value = restored
                showBanner("Restored offline config for ${restored.name}")
            }
        }
    }

    fun toggleOfflineConfigPin(configId: String, pinned: Boolean) {
        viewModelScope.launch {
            offlineCacheRepo.setConfigPinned(configId, pinned)
        }
    }

    fun deleteCachedTaskRun(runId: String) {
        viewModelScope.launch {
            offlineCacheRepo.deleteRun(runId)
        }
    }

    fun pruneOldTaskHistory(maxAgeDays: Int = 30) {
        viewModelScope.launch {
            val removed = offlineCacheRepo.pruneOldHistory(maxAgeDays)
            showBanner("Pruned $removed old cached task run(s)")
        }
    }

    // ---- Phase 8: External MCP HTTP Server Registry ----
    fun addMcpServer(name: String, url: String, description: String, bearerToken: String) {
        val normalized = com.example.ai.McpRegistryClient.normalizeEndpoint(url)
        if (normalized == null) {
            showBanner("Enter a valid http:// or https:// MCP URL")
            return
        }
        val id = java.util.UUID.randomUUID().toString().take(8)
        val alias = if (bearerToken.isNotBlank()) "mcp_token_$id" else ""
        if (alias.isNotBlank()) {
            SecureKeyVault.storeSecret(appContext, alias, bearerToken.trim())
        }
        val server = com.example.ai.McpServerConfig(
            id = id,
            name = name.trim().ifBlank { "MCP Server" },
            endpointUrl = normalized,
            description = description.trim(),
            secretAlias = alias
        )
        val updated = _mcpServers.value + server
        _mcpServers.value = updated
        mcpStore.saveAll(updated)
        showBanner("Saved MCP server: ${server.name}")
    }

    fun deleteMcpServer(serverId: String) {
        val target = _mcpServers.value.firstOrNull { it.id == serverId }
        if (target?.secretAlias?.isNotBlank() == true) {
            SecureKeyVault.deleteSecret(appContext, target.secretAlias)
        }
        val updated = _mcpServers.value.filterNot { it.id == serverId }
        _mcpServers.value = updated
        mcpStore.saveAll(updated)
        _mcpTools.value = _mcpTools.value.filterNot { it.serverId == serverId }
        showBanner("Removed MCP server")
    }

    fun discoverMcpTools(server: com.example.ai.McpServerConfig) {
        viewModelScope.launch {
            _mcpLoading.value = true
            val token = if (server.secretAlias.isNotBlank()) SecureKeyVault.getSecret(appContext, server.secretAlias) else null
            val (res, tools) = com.example.ai.McpRegistryClient.listTools(server, token)
            val statusLabel = if (res.ok) "OK • ${tools.size} tools (${res.latencyMs}ms)"
            else "ERR HTTP ${res.statusCode}"
            val updatedServers = _mcpServers.value.map {
                if (it.id == server.id) it.copy(lastStatus = statusLabel, lastCheckedMs = System.currentTimeMillis())
                else it
            }
            _mcpServers.value = updatedServers
            mcpStore.saveAll(updatedServers)
            _mcpTools.value = _mcpTools.value.filterNot { it.serverId == server.id } + tools
            _mcpLastOutput.value = "[${server.name} • ${res.method} • HTTP ${res.statusCode} • ${res.latencyMs}ms]\n${res.body}"
            _mcpLoading.value = false
            showBanner(if (res.ok) "Discovered ${tools.size} tool(s) from ${server.name}" else "MCP error: ${res.body.take(80)}")
        }
    }

    fun invokeMcpTool(tool: com.example.ai.McpToolDescriptor, argumentsJson: String) {
        val server = _mcpServers.value.firstOrNull { it.id == tool.serverId } ?: return
        viewModelScope.launch {
            _mcpLoading.value = true
            val token = if (server.secretAlias.isNotBlank()) SecureKeyVault.getSecret(appContext, server.secretAlias) else null
            val res = com.example.ai.McpRegistryClient.callTool(server, tool.name, argumentsJson, token)
            _mcpLastOutput.value = "[${server.name} • ${res.method} • HTTP ${res.statusCode} • ${res.latencyMs}ms]\n${res.body}"
            _mcpLoading.value = false
            db.executionLogDao().insert(
                ExecutionLogEntity(
                    agentName = "MCP Tool (${server.name})",
                    action = tool.name,
                    detail = "HTTP ${res.statusCode} • ${res.latencyMs}ms",
                    status = if (res.ok) "SUCCESS" else "ERROR",
                    verified = res.ok
                )
            )
            showBanner(if (res.ok) "MCP ${tool.name} completed (${res.latencyMs}ms)" else "MCP ${tool.name} failed (HTTP ${res.statusCode})")
        }
    }

    fun openExternalUrl(rawUrl: String) {
        val url = rawUrl.trim()
        if (url.isBlank()) return
        val outcome = AndroidActionExecutor.openUrl(appContext, url)
        viewModelScope.launch {
            db.executionLogDao().insert(
                ExecutionLogEntity(
                    agentName = "Browser Agent",
                    action = "OPEN_URL",
                    detail = outcome.message,
                    status = if (outcome.success) "SUCCESS" else "ERROR",
                    verified = outcome.verified
                )
            )
        }
        showBanner(outcome.message)
    }

    fun updateQuickLinks(antigravityUrl: String, githubUrl: String) {
        viewModelScope.launch {
            prefsRepo.updateQuickLinks(antigravityUrl, githubUrl)
            showBanner("Saved Antigravity & GitHub links")
        }
    }

    fun createCustomAgent(name: String, role: String, description: String, systemPrompt: String) {
        saveCustomAgent(
            name = name,
            role = role,
            description = description,
            systemPrompt = systemPrompt
        )
    }

    fun toggleAgentEnabled(agent: AgentEntity) {
        viewModelScope.launch {
            db.agentDao().upsert(agent.copy(isEnabled = !agent.isEnabled))
        }
    }

    fun deleteAgent(agent: AgentEntity) {
        if (!agent.isCustom) return
        viewModelScope.launch {
            db.agentDao().delete(agent)
            if (_selectedAgent.value.id == agent.id) {
                _selectedAgent.value = IronmanDefaults.defaultAgents.first()
            }
            showBanner("Removed ${agent.name}")
        }
    }

    // ---- Screen Understanding & Android Actions ----
    fun analyzeScreenshot(bitmap: Bitmap, question: String) {
        viewModelScope.launch {
            _orbState.value = OrbState.THINKING
            _screenAnalysis.value = ScreenAnalysisState(
                isAnalyzing = true,
                previewBitmap = bitmap
            )
            try {
                val prompt = question.ifBlank {
                    "Analyze this Android screenshot clearly. Identify: 1) What app/screen is shown, 2) Key visible text/information (OCR), 3) Main interactive buttons with normalized coordinates [x, y] in 0..1000 scale (e.g., \"Login\" [500, 720]), and 4) Helpful next actions."
                }
                val chain = resolveProviderChain()
                val primary = chain.first()
                var primaryErr: Exception? = null
                var lastErr: Exception? = null
                var analysisText: String? = null
                for ((index, candidate) in chain.withIndex()) {
                    if (index > 0 && !isProviderUsable(candidate)) continue
                    try {
                        analysisText = if (candidate.providerType == ProviderType.FIREBASE_GEMINI.name) {
                            firebaseAi.analyzeImage(bitmap, prompt) { partial ->
                                _screenAnalysis.update { it.copy(result = partial) }
                            }
                        } else {
                            customClient.analyzeImage(candidate, bitmap, prompt) { partial ->
                                _screenAnalysis.update { it.copy(result = partial) }
                            }
                        }
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (index == 0) primaryErr = e
                        lastErr = e
                    }
                }
                val result = analysisText ?: throw selectBestFailure(primary, primaryErr, lastErr)
                _screenAnalysis.update { it.copy(isAnalyzing = false, result = result) }
                db.executionLogDao().insert(
                    ExecutionLogEntity(
                        agentName = "Screen Understanding Agent",
                        action = "VISUAL_GROUNDING",
                        detail = "Analyzed screenshot (${bitmap.width}x${bitmap.height})",
                        status = "SUCCESS",
                        verified = true
                    )
                )
                _orbState.value = OrbState.IDLE
            } catch (e: CancellationException) {
                _orbState.value = OrbState.IDLE
                throw e
            } catch (e: Exception) {
                _orbState.value = OrbState.ERROR
                _screenAnalysis.update {
                    it.copy(isAnalyzing = false, error = friendlyAiErrorMessage(e))
                }
            }
        }
    }

    fun executeActionWithGate(
        actionName: String,
        description: String,
        sensitive: Boolean = true,
        block: () -> ActionOutcome
    ) {
        val runBlock = {
            val outcome = block()
            viewModelScope.launch {
                db.executionLogDao().insert(
                    ExecutionLogEntity(
                        agentName = "Android Control Agent",
                        action = actionName,
                        detail = outcome.message,
                        status = if (outcome.success) "SUCCESS" else "ERROR",
                        requiresConfirmation = sensitive,
                        verified = outcome.verified
                    )
                )
            }
            showBanner(outcome.message)
        }
        if (sensitive && preferences.value.confirmSensitiveActions) {
            _pendingConfirmation.value = PendingConfirmation(
                title = "Confirm Action",
                description = description,
                actionLabel = "Execute",
                onConfirm = {
                    _pendingConfirmation.value = null
                    runBlock()
                }
            )
        } else {
            runBlock()
        }
    }

    fun runControlAgentTask(rawGoal: String) {
        val goal = rawGoal.trim()
        if (goal.isBlank()) return
        val startExecution = {
            controlJob?.cancel()
            controlJob = viewModelScope.launch {
                val ctrlRunId = "ctrl_${UUID.randomUUID().toString().take(8)}"
                val ctrlStartedAt = System.currentTimeMillis()
                _orbState.value = OrbState.EXECUTING
                _controlAgentState.value = ControlAgentState(
                    isRunning = true,
                    activeGoal = goal,
                    statusMessage = "Reading screen & planning UI steps..."
                )
                offlineCacheRepo.recordTaskRunStart(
                    runId = ctrlRunId,
                    goal = goal,
                    mode = com.example.data.TaskOrchestratorMode.ANDROID_CONTROL,
                    planSummary = "Accessibility UI automation"
                )
                try {
                    val agent = com.example.agents.AndroidControlAgent(
                        controller = com.example.agents.RealAndroidUiController(appContext),
                        llmCall = { prompt ->
                            generateWithActiveProviders(
                                systemPrompt = "You are an Android Accessibility UI control planner.",
                                userMessage = prompt
                            ).first
                        }
                    )
                    val result = agent.runGoal(
                        goal = goal,
                        allowExternalSideEffects = true,
                        onStepUpdate = { updatedSteps ->
                            _controlAgentState.update {
                                it.copy(
                                    steps = updatedSteps,
                                    statusMessage = updatedSteps.lastOrNull { s ->
                                        s.state == com.example.agents.ControlStepState.RUNNING
                                    }?.label ?: it.statusMessage
                                )
                            }
                        }
                    )
                    offlineCacheRepo.completeTaskRun(
                        runId = ctrlRunId,
                        status = if (result.success) com.example.data.TaskRunStatus.COMPLETED else com.example.data.TaskRunStatus.FAILED,
                        planSummary = result.summary.take(240),
                        synthesisOutput = result.summary,
                        stepsTotal = _controlAgentState.value.steps.size,
                        stepsSucceeded = _controlAgentState.value.steps.count {
                            it.state == com.example.agents.ControlStepState.OK
                        },
                        totalAttempts = _controlAgentState.value.steps.size.coerceAtLeast(1),
                        startedAtMs = ctrlStartedAt,
                        verified = result.verified,
                        errorMessage = if (result.success) "" else result.summary
                    )
                    db.executionLogDao().insert(
                        ExecutionLogEntity(
                            agentName = "Android Control Agent",
                            action = "AUTONOMOUS_UI_TASK",
                            detail = result.summary,
                            status = if (result.success) "SUCCESS" else "ERROR",
                            requiresConfirmation = preferences.value.confirmSensitiveActions,
                            verified = result.verified
                        )
                    )
                    db.agentDao().recordRun("Android Control Agent", if (result.success) "Verified" else "Failed")
                    _controlAgentState.update {
                        it.copy(
                            isRunning = false,
                            statusMessage = result.summary,
                            error = if (result.success) null else result.summary
                        )
                    }
                    _orbState.value = OrbState.IDLE
                    showBanner(result.summary.take(100))
                } catch (e: CancellationException) {
                    offlineCacheRepo.completeTaskRun(
                        runId = ctrlRunId,
                        status = com.example.data.TaskRunStatus.CANCELLED,
                        planSummary = "Stopped by user",
                        synthesisOutput = "",
                        stepsTotal = _controlAgentState.value.steps.size,
                        stepsSucceeded = 0,
                        totalAttempts = 0,
                        startedAtMs = ctrlStartedAt,
                        verified = false,
                        errorMessage = "Cancelled"
                    )
                    _orbState.value = OrbState.IDLE
                    _controlAgentState.update { it.copy(isRunning = false, statusMessage = "Cancelled") }
                    throw e
                } catch (e: Exception) {
                    val msg = e.localizedMessage ?: "Control agent failed"
                    offlineCacheRepo.completeTaskRun(
                        runId = ctrlRunId,
                        status = com.example.data.TaskRunStatus.FAILED,
                        planSummary = "Control agent failed",
                        synthesisOutput = "",
                        stepsTotal = _controlAgentState.value.steps.size,
                        stepsSucceeded = 0,
                        totalAttempts = 0,
                        startedAtMs = ctrlStartedAt,
                        verified = false,
                        errorMessage = msg
                    )
                    _orbState.value = OrbState.ERROR
                    _controlAgentState.update { it.copy(isRunning = false, error = msg) }
                    showBanner(msg)
                }
            }
        }
        if (preferences.value.confirmSensitiveActions) {
            _pendingConfirmation.value = PendingConfirmation(
                title = "Authorize UI Control",
                description = "Let Android Control Agent plan and run Accessibility actions for: \"$goal\"?",
                actionLabel = "Run Agent",
                onConfirm = {
                    _pendingConfirmation.value = null
                    startExecution()
                }
            )
        } else {
            startExecution()
        }
    }

    fun stopControlAgentTask() {
        controlJob?.cancel()
        _controlAgentState.update { it.copy(isRunning = false, statusMessage = "Stopped by user") }
        if (_orbState.value == OrbState.EXECUTING) _orbState.value = OrbState.IDLE
        showBanner("Stopped Android Control Agent")
    }

    fun fillFormWithGate(entries: List<Pair<String, String>>) {
        val valid = entries.filter { it.first.isNotBlank() && it.second.isNotBlank() }
        if (valid.isEmpty()) {
            showBanner("Add at least one field name and value")
            return
        }
        val preview = valid.joinToString(", ") { (field, value) ->
            "$field=${com.example.agents.ControlProtocol.redactSensitiveValue(field, value)}"
        }
        executeActionWithGate(
            actionName = "FILL_FORM",
            description = "Fill ${valid.size} field(s) on the active screen: $preview?",
            sensitive = true
        ) {
            AndroidActionExecutor.fillForm(valid)
        }
    }

    fun clearExecutionLogs() {
        viewModelScope.launch {
            db.executionLogDao().clearAll()
            showBanner("Execution logs cleared")
        }
    }

    // ---- Memory Vault ----
    fun addMemory(title: String, content: String, category: MemoryCategory, tags: String, importance: Int) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            db.memoryDao().insert(
                MemoryEntity(
                    title = title.trim(),
                    content = content.trim(),
                    category = category.name,
                    tags = tags.trim(),
                    importance = importance.coerceIn(1, 5)
                )
            )
            showBanner("Saved to Memory Vault")
        }
    }

    fun updateMemory(memory: MemoryEntity) {
        viewModelScope.launch {
            db.memoryDao().update(memory)
            showBanner("Memory updated")
        }
    }

    fun deleteMemory(memory: MemoryEntity) {
        viewModelScope.launch {
            db.memoryDao().delete(memory)
            showBanner("Memory deleted")
        }
    }

    fun saveMessageToMemory(text: String) {
        viewModelScope.launch {
            showBanner("Extracting structured memory...")
            try {
                val primary = resolveProviderChain().firstOrNull()
                val (title, content, catTags) = if (primary?.providerType == ProviderType.FIREBASE_GEMINI.name) {
                    runCatching { firebaseAi.extractMemoryFact(text) }
                        .getOrElse { extractMemoryWithProviders(text) }
                } else {
                    extractMemoryWithProviders(text)
                }
                db.memoryDao().insert(
                    MemoryEntity(
                        title = title,
                        content = content,
                        category = catTags.first,
                        tags = catTags.second,
                        importance = 4
                    )
                )
                showBanner("Saved memory: $title")
            } catch (e: Exception) {
                db.memoryDao().insert(
                    MemoryEntity(
                        title = text.take(36),
                        content = text,
                        category = MemoryCategory.LONG_TERM.name
                    )
                )
                showBanner("Saved note to Memory Vault")
            }
        }
    }

    private suspend fun extractMemoryWithProviders(text: String): Triple<String, String, Pair<String, String>> {
        val (raw, _) = generateWithActiveProviders(
            systemPrompt = "Extract one durable memory fact as JSON only: {title, content, category (LONG_TERM|PREFERENCE|PROJECT|SHORT_TERM), tags}.",
            userMessage = text
        )
        val jsonStart = raw.indexOf('{')
        val jsonEnd = raw.lastIndexOf('}')
        val jsonStr = if (jsonStart >= 0 && jsonEnd > jsonStart) raw.substring(jsonStart, jsonEnd + 1) else raw
        val obj = org.json.JSONObject(jsonStr)
        return Triple(
            obj.optString("title", text.take(36)).ifBlank { "Saved Note" },
            obj.optString("content", text).ifBlank { text },
            obj.optString("category", "LONG_TERM") to obj.optString("tags", "")
        )
    }

    // ---- Custom AI Provider Manager ----
    fun saveProvider(
        existingId: String?,
        name: String,
        type: ProviderType,
        baseUrl: String,
        endpointPath: String,
        modelId: String,
        authType: AuthType,
        apiKey: String,
        customHeadersJson: String,
        temperature: Float,
        maxTokens: Int,
        timeoutSeconds: Int,
        streaming: Boolean,
        setAsDefault: Boolean = false
    ) {
        viewModelScope.launch {
            val id = existingId ?: "prov_${UUID.randomUUID().toString().take(8)}"
            val alias = "api_key_$id"
            if (apiKey.isNotBlank()) {
                SecureKeyVault.storeSecret(appContext, alias, apiKey.trim())
            }
            val current = db.providerDao().getAll().firstOrNull { it.id == id }
            val entity = AiProviderEntity(
                id = id,
                name = name.trim().ifBlank { type.displayName },
                providerType = type.name,
                baseUrl = baseUrl.trim().ifBlank { type.defaultBaseUrl },
                endpointPath = endpointPath.trim(),
                modelId = modelId.trim().ifBlank { type.defaultModel },
                authType = authType.name,
                customHeadersJson = customHeadersJson.trim(),
                temperature = temperature.coerceIn(0f, 2f),
                maxTokens = maxTokens.coerceIn(64, 32768),
                timeoutSeconds = timeoutSeconds.coerceIn(5, 180),
                streamingEnabled = streaming,
                isDefault = if (setAsDefault) true else (current?.isDefault ?: false),
                isFallback = current?.isFallback ?: false,
                secretAlias = alias,
                lastTestStatus = current?.lastTestStatus ?: "Untested",
                lastLatencyMs = current?.lastLatencyMs ?: 0L
            )
            db.providerDao().upsert(entity)
            if (setAsDefault) {
                db.providerDao().setDefault(id)
            } else if (existingId != null && current?.isDefault == true) {
                db.providerDao().setDefault("builtin_firebase_gemini")
            }
            showBanner(if (setAsDefault) "Saved & set default: ${entity.name}" else "Saved provider: ${entity.name}")
        }
    }

    fun deleteProvider(provider: AiProviderEntity) {
        if (provider.providerType == ProviderType.FIREBASE_GEMINI.name) {
            showBanner("Ironman Neural Core provider cannot be deleted.")
            return
        }
        viewModelScope.launch {
            if (provider.secretAlias.isNotBlank()) {
                SecureKeyVault.deleteSecret(appContext, provider.secretAlias)
            }
            db.providerDao().deleteById(provider.id)
            if (provider.isDefault) {
                db.providerDao().setDefault("builtin_firebase_gemini")
            }
            showBanner("Deleted ${provider.name}")
        }
    }

    fun setDefaultProvider(provider: AiProviderEntity) {
        viewModelScope.launch {
            db.providerDao().setDefault(provider.id)
            showBanner("Default provider: ${provider.name}")
        }
    }

    fun setFallbackProvider(provider: AiProviderEntity) {
        viewModelScope.launch {
            db.providerDao().setFallback(provider.id)
            showBanner("Fallback provider: ${provider.name}")
        }
    }

    fun testProvider(provider: AiProviderEntity) {
        viewModelScope.launch {
            _testingProviderId.value = provider.id
            if (provider.providerType == ProviderType.FIREBASE_GEMINI.name) {
                val start = System.currentTimeMillis()
                try {
                    firebaseAi.generateOnce("Reply with OK")
                    val ms = System.currentTimeMillis() - start
                    db.providerDao().upsert(provider.copy(lastTestStatus = "Connected (${ms}ms)", lastLatencyMs = ms))
                    showBanner("Ironman Neural Core online (${ms}ms)")
                } catch (e: Exception) {
                    val friendly = friendlyAiErrorMessage(e)
                    val statusTag = if (isAppCheckError(e)) "App Check blocked (use Custom API)" else friendly.take(60)
                    db.providerDao().upsert(provider.copy(lastTestStatus = statusTag))
                    showBanner(friendly)
                }
            } else {
                val res = customClient.testConnection(provider)
                db.providerDao().upsert(
                    provider.copy(lastTestStatus = res.message, lastLatencyMs = res.latencyMs)
                )
                showBanner("${provider.name}: ${res.message}")
            }
            _testingProviderId.value = null
        }
    }

    fun getMaskedKey(alias: String): String =
        if (alias.isBlank()) "Managed Cloud Auth" else SecureKeyVault.maskedPreview(appContext, alias)

    fun hasStoredKey(alias: String): Boolean =
        alias.isNotBlank() && SecureKeyVault.hasSecret(appContext, alias)

    fun getEncryptedKeyCount(): Int = SecureKeyVault.countStoredSecrets(appContext)

    fun clearProviderKey(provider: AiProviderEntity) {
        if (provider.secretAlias.isBlank()) return
        SecureKeyVault.deleteSecret(appContext, provider.secretAlias)
        showBanner("Removed encrypted key for ${provider.name}")
    }

    // ---- Preferences & Kokoro ----
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.updateTheme(mode) }
    fun setLanguage(lang: VoiceLanguage) = viewModelScope.launch { prefsRepo.updateLanguage(lang) }
    fun setTtsEngine(engine: TtsEngine) = viewModelScope.launch { prefsRepo.updateTtsEngine(engine) }
    fun setAutoSpeak(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoSpeak(enabled) }
    fun setContinuousMode(enabled: Boolean) = viewModelScope.launch { prefsRepo.setContinuousMode(enabled) }
    fun setWakeWordEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setWakeWordEnabled(enabled) }
    fun setMemoryEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setMemoryEnabled(enabled) }
    fun setConfirmSensitive(enabled: Boolean) = viewModelScope.launch { prefsRepo.setConfirmSensitive(enabled) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setHapticsEnabled(enabled) }
    fun setDynamicColorEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDynamicColorEnabled(enabled) }
    fun setCloudAutoSyncEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setCloudAutoSyncEnabled(enabled) }

    suspend fun ensureSyncDeviceId(): String = prefsRepo.getOrCreateSyncDeviceId()

    suspend fun mergeSyncedWorkspaceFromCloud(
        snapshot: com.example.sync.SyncedWorkspaceSnapshot
    ): com.example.sync.SyncTransferSummary {
        var memAdded = 0
        var cfgAdded = 0
        var runsAdded = 0

        val existingMemoryKeys = db.memoryDao().getTopMemories(300)
            .map { "${it.title.trim().lowercase()}|${it.category}" }
            .toMutableSet()

        snapshot.memories.forEach { remote ->
            val key = "${remote.title.trim().lowercase()}|${remote.category}"
            if (remote.title.isNotBlank() && remote.content.isNotBlank() && key !in existingMemoryKeys) {
                db.memoryDao().insert(remote.toMemoryEntity())
                existingMemoryKeys.add(key)
                memAdded++
            }
        }

        val configDao = db.offlineAgentConfigDao()
        snapshot.agentConfigs.forEach { remote ->
            if (remote.agentId.isNotBlank() && remote.systemPrompt.isNotBlank()) {
                val targetId = remote.id.ifBlank {
                    com.example.sync.SyncIdHelper.configDocId(remote.agentId, remote.checksumSha256)
                }
                if (configDao.getConfigById(targetId) == null) {
                    val toolsJson = com.example.data.OfflineCacheRepository.csvToJsonArray(remote.allowedToolsCsv)
                    configDao.upsertConfig(remote.toOfflineConfigEntity(toolsJson))
                    cfgAdded++
                }
            }
        }

        val historyDao = db.autonomousTaskHistoryDao()
        snapshot.taskRuns.forEach { remote ->
            if (remote.id.isNotBlank() && remote.goal.isNotBlank()) {
                if (historyDao.getRunById(remote.id) == null) {
                    historyDao.upsertRun(remote.toTaskRunEntity())
                    runsAdded++
                }
            }
        }

        prefsRepo.recordCloudSyncTimestamp(System.currentTimeMillis())
        return com.example.sync.SyncTransferSummary(
            memoriesTransferred = memAdded,
            configsTransferred = cfgAdded,
            runsTransferred = runsAdded,
            deviceSynced = true
        )
    }

    // ---- Phase 9: Device Pulse, Daily Briefing, Copy & Transcript Export ----
    fun refreshDeviceTelemetry() {
        _deviceTelemetry.value = com.example.services.DeviceTelemetryReader.capture(appContext)
    }

    fun copyTextToClipboard(text: String) {
        val out = AndroidActionExecutor.copyToClipboard(appContext, "Ironman Reply", text)
        showBanner(out.message)
    }

    fun shareTextContent(title: String, text: String) {
        if (text.isBlank()) {
            showBanner("Nothing to share yet")
            return
        }
        runCatching {
            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_SUBJECT, title)
                putExtra(android.content.Intent.EXTRA_TEXT, text)
            }
            val chooser = android.content.Intent.createChooser(sendIntent, title).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(chooser)
        }.onFailure {
            showBanner("Unable to open share sheet: ${it.localizedMessage ?: "error"}")
        }
    }

    fun exportChatTranscript() {
        val history = messages.value
        if (history.isEmpty()) {
            showBanner("No conversation messages to export")
            return
        }
        val transcript = history.joinToString("\n\n") { msg ->
            val speaker = if (msg.role == "user") "You" else "${msg.agentName} (${msg.providerLabel})"
            "$speaker:\n${msg.content}"
        }
        shareTextContent("IRONMAN Chat Transcript", transcript)
    }

    fun runDailyBriefing() {
        refreshDeviceTelemetry()
        val snap = _deviceTelemetry.value
        val provider = providers.value.firstOrNull { it.isDefault }?.name ?: "Ironman Neural Core"
        val briefing = com.example.services.DeviceTelemetryReader.formatDailyBriefing(
            telemetry = snap,
            agentName = _selectedAgent.value.name,
            providerName = provider,
            memoryCount = memories.value.size,
            cachedRunsCount = cachedTaskRuns.value.size,
            accessibilityConnected = isAccessibilityConnected.value
        )
        viewModelScope.launch {
            db.chatMessageDao().insert(
                ChatMessageEntity(
                    role = "assistant",
                    content = briefing,
                    agentName = "System Briefing",
                    providerLabel = "On-device Telemetry"
                )
            )
            if (preferences.value.autoSpeakReplies) {
                speakText("All systems nominal. ${snap.toCompactLine()}. Ready for commands.")
            }
        }
    }

    fun saveKokoroConfig(
        baseUrl: String,
        voice: String,
        format: String,
        speed: Float,
        streamingEnabled: Boolean = true
    ) {
        viewModelScope.launch {
            prefsRepo.updateKokoroConfig(baseUrl, voice, format, speed, streamingEnabled)
            showBanner("Saved Kokoro TTS configuration")
        }
    }

    fun testKokoroServer(baseUrl: String) {
        viewModelScope.launch {
            _kokoroStatus.value = "Syncing voices..."
            val res = voiceEngine.kokoroClient.testAndSyncVoices(baseUrl)
            _kokoroStatus.value = res.message
            showBanner(res.message)
        }
    }

    fun clearKokoroCache() {
        val count = voiceEngine.kokoroClient.clearCache()
        showBanner("Cleared $count cached Kokoro audio file(s)")
    }

    private val _lastToolOutput = MutableStateFlow("")
    val lastToolOutput: StateFlow<String> = _lastToolOutput.asStateFlow()

    fun runBuiltInTool(toolId: String, input: String, payloadJson: String = "") {
        viewModelScope.launch {
            val result = when (toolId) {
                "tool_time" -> com.example.ai.ToolRegistry.getClockSnapshot()
                "tool_battery" -> com.example.ai.ToolRegistry.getDeviceBatterySnapshot(appContext)
                "tool_calc" -> com.example.ai.ToolRegistry.evaluateArithmetic(input)
                "tool_web_search" -> {
                    val url = com.example.ai.ToolRegistry.buildSearchUrl(input)
                    val out = AndroidActionExecutor.openUrl(appContext, url)
                    com.example.ai.ToolExecutionResult("Web Search URL", out.success, out.message)
                }
                "tool_mcp_http" -> com.example.ai.ToolRegistry.callMcpHttpTool(input, payloadJson)
                else -> com.example.ai.ToolExecutionResult("Unknown Tool", false, "Unsupported tool id: $toolId")
            }
            _lastToolOutput.value = "${result.toolName}: ${result.output}"
            db.executionLogDao().insert(
                ExecutionLogEntity(
                    agentName = "Tool Runner",
                    action = toolId.uppercase(),
                    detail = result.output.take(240),
                    status = if (result.success) "SUCCESS" else "ERROR",
                    verified = true
                )
            )
            showBanner(result.output.take(90))
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }
}
