package com.example.ai

import android.content.Context
import com.example.data.MemoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.exp
import kotlin.math.sqrt

// =========================================================================
// 1. MINERVA — Hybrid Semantic RAG Memory Retriever (TF + Recency + Importance)
// =========================================================================
data class ScoredMemory(
    val memory: MemoryEntity,
    val score: Double,
    val matchPercent: Int
)

object SemanticMemoryRetriever {
    private val stopWords = setOf(
        "the", "and", "for", "with", "that", "this", "from", "are", "was", "have",
        "has", "you", "your", "mera", "meri", "hai", "hain", "kya", "karo", "aur",
        "mein", "par", "ko", "ka", "ki", "ke", "to", "in", "on", "of", "is", "it"
    )

    fun tokenize(text: String): List<String> = text.lowercase()
        .split(Regex("[^a-z0-9_]+"))
        .filter { it.length >= 2 && it !in stopWords }

    fun retrieve(
        query: String,
        memories: List<MemoryEntity>,
        topK: Int = 6,
        nowMs: Long = System.currentTimeMillis()
    ): List<ScoredMemory> {
        if (memories.isEmpty()) return emptyList()
        val queryTokens = tokenize(query)
        val qFreq = queryTokens.groupingBy { it }.eachCount()

        val scored = memories.map { mem ->
            val docText = "${mem.title} ${mem.title} ${mem.tags} ${mem.content}"
            val docTokens = tokenize(docText)
            val dFreq = docTokens.groupingBy { it }.eachCount()

            val cosine = if (qFreq.isEmpty() || dFreq.isEmpty()) {
                0.0
            } else {
                val dot = qFreq.entries.sumOf { (tok, qv) ->
                    qv * (dFreq[tok] ?: 0)
                }.toDouble()
                val qNorm = sqrt(qFreq.values.sumOf { it * it }.toDouble())
                val dNorm = sqrt(dFreq.values.sumOf { it * it }.toDouble())
                if (qNorm == 0.0 || dNorm == 0.0) 0.0 else dot / (qNorm * dNorm)
            }

            // Substring bonus for exact tag/title hits
            val lowerQ = query.lowercase()
            val titleHit = if (query.length >= 3 && mem.title.lowercase().contains(lowerQ)) 0.25 else 0.0
            val importanceBoost = (mem.importance.coerceIn(1, 5) / 5.0) * 0.28
            val ageDays = ((nowMs - mem.timestamp).coerceAtLeast(0L)) / (1000.0 * 60 * 60 * 24)
            val recencyBoost = exp(-ageDays / 30.0) * 0.14

            val total = if (qFreq.isEmpty()) {
                importanceBoost * 2.0 + recencyBoost
            } else {
                (cosine * 1.45) + titleHit + importanceBoost + recencyBoost
            }
            val pct = (total.coerceIn(0.0, 1.0) * 100).toInt()
            ScoredMemory(mem, total, pct)
        }

        return scored.sortedByDescending { it.score }.take(topK)
    }

    fun formatForPrompt(scored: List<ScoredMemory>): String {
        if (scored.isEmpty()) return ""
        return scored.joinToString("\n") { s ->
            "- [${s.memory.category} • rel=${s.matchPercent}%] ${s.memory.title}: ${s.memory.content}"
        }
    }
}

// =========================================================================
// 2. JIWA + OPENJARVIS — Deterministic Fast Intent Router
// =========================================================================
enum class IronmanIntentType {
    CLOCK,
    BATTERY,
    CALC,
    SET_TIMER,
    SET_ALARM,
    DIAL_NUMBER,
    OPEN_APP,
    OPEN_URL,
    SEARCH_WEB,
    OPEN_IDE,
    MEMORY_SAVE,
    CHAT
}

data class RoutedIntent(
    val type: IronmanIntentType,
    val primaryArg: String = "",
    val secondaryArg: String = ""
)

object IntentRouter {
    private val timerRegex = Regex("""(?i)\btimer\s+(?:for\s+)?(\d+)\s*(sec|secs|second|seconds|min|mins|minute|minutes|hr|hrs|hour|hours)?""")
    private val alarmRegex = Regex("""(?i)\balarm\s+(?:for|at)?\s*(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""")
    private val dialRegex = Regex("""(?i)^(?:call|dial)\s+([+\d\s()-]{5,20})$""")
    private val openUrlRegex = Regex("""(?i)^(?:open|visit|browse)\s+(https?://\S+|[a-z0-9-]+\.[a-z]{2,}\S*)$""")
    private val openAppRegex = Regex("""(?i)^(?:open|launch|start)\s+app\s+(.+)$|^(?:open|launch)\s+([a-zA-Z0-9\s]{2,24})$""")
    private val searchRegex = Regex("""(?i)^(?:search|google|find online)\s+(.+)$""")
    private val calcRegex = Regex("""(?i)^(?:calc|calculate|math)\s+(.+)$""")

    fun classify(rawInput: String): RoutedIntent {
        val text = rawInput.trim()
        val lower = text.lowercase()

        if (lower.startsWith("remember ") || lower.startsWith("note that ") || lower.startsWith("yaad rakh")) {
            return RoutedIntent(IronmanIntentType.MEMORY_SAVE, primaryArg = text)
        }
        if (lower.contains("open ide") || lower.contains("open conzyx") || lower.contains("code editor kholo")) {
            return RoutedIntent(IronmanIntentType.OPEN_IDE)
        }
        calcRegex.find(text)?.let {
            return RoutedIntent(IronmanIntentType.CALC, primaryArg = it.groupValues[1].trim())
        }
        timerRegex.find(text)?.let { m ->
            val value = m.groupValues[1].toIntOrNull() ?: 60
            val unit = m.groupValues[2].lowercase()
            val seconds = when {
                unit.startsWith("h") -> value * 3600
                unit.startsWith("m") -> value * 60
                else -> value
            }
            return RoutedIntent(IronmanIntentType.SET_TIMER, primaryArg = seconds.toString(), secondaryArg = "Ironman Timer")
        }
        alarmRegex.find(text)?.let { m ->
            var hour = m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: 7
            val minute = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
            val ampm = m.groupValues[3].lowercase()
            if (ampm == "pm" && hour in 1..11) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            return RoutedIntent(IronmanIntentType.SET_ALARM, primaryArg = "$hour:$minute", secondaryArg = "Ironman Alarm")
        }
        dialRegex.find(text)?.let {
            return RoutedIntent(IronmanIntentType.DIAL_NUMBER, primaryArg = it.groupValues[1].trim())
        }
        openUrlRegex.find(text)?.let {
            return RoutedIntent(IronmanIntentType.OPEN_URL, primaryArg = it.groupValues[1].trim())
        }
        searchRegex.find(text)?.let {
            return RoutedIntent(IronmanIntentType.SEARCH_WEB, primaryArg = it.groupValues[1].trim())
        }
        if (lower == "time" || lower == "what time is it" || lower == "date" || lower == "samay kya hai") {
            return RoutedIntent(IronmanIntentType.CLOCK)
        }
        if (lower == "battery" || lower == "battery level" || lower == "charge status") {
            return RoutedIntent(IronmanIntentType.BATTERY)
        }
        openAppRegex.find(text)?.let { m ->
            val name = m.groupValues[1].ifBlank { m.groupValues[2] }.trim()
            if (name.isNotBlank() && !name.contains("ide", ignoreCase = true) && !name.contains("conzyx", ignoreCase = true)) {
                return RoutedIntent(IronmanIntentType.OPEN_APP, primaryArg = name)
            }
        }
        if (lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("search ") || lower.startsWith("find ")) {
            val query = text.substringAfter(" ").trim()
            if (query.isNotBlank()) {
                if (lower.startsWith("open ") && (query.contains(".") || query.contains("http"))) {
                    return RoutedIntent(IronmanIntentType.OPEN_URL, primaryArg = query)
                }
                return RoutedIntent(IronmanIntentType.SEARCH_WEB, primaryArg = query)
            }
        }
        return RoutedIntent(IronmanIntentType.CHAT, primaryArg = text)
    }
}

// =========================================================================
// 3. FREEFALL — Normalized VLM Coordinate Grounding (0..1000 -> Screen px)
// =========================================================================
data class GroundedTapTarget(
    val label: String,
    val normX: Int,
    val normY: Int
) {
    fun toScreenPixels(widthPx: Int, heightPx: Int): Pair<Float, Float> {
        val px = (normX.coerceIn(0, 1000) / 1000f) * widthPx.coerceAtLeast(1)
        val py = (normY.coerceIn(0, 1000) / 1000f) * heightPx.coerceAtLeast(1)
        return px to py
    }
}

object FreefallCoordinateGrounder {
    // Matches patterns like: "Checkout" [520, 840] OR [x=500, y=300] OR bbox [100, 200, 500, 300]
    private val labelBoxRegex = Regex("""(?:"([^"]+)"|'([^']+)'|([A-Za-z][A-Za-z0-9 _-]{1,28}))\s*(?:at|:)?\s*\[\s*(\d{1,4})\s*,\s*(\d{1,4})(?:\s*,\s*(\d{1,4})\s*,\s*(\d{1,4}))?\s*]""")

    fun parseTargets(vlmText: String, maxTargets: Int = 6): List<GroundedTapTarget> {
        if (vlmText.isBlank()) return emptyList()
        val seen = mutableSetOf<String>()
        val results = mutableListOf<GroundedTapTarget>()
        for (m in labelBoxRegex.findAll(vlmText)) {
            if (results.size >= maxTargets) break
            val rawLabel = m.groupValues[1].ifBlank { m.groupValues[2] }.ifBlank { m.groupValues[3] }.trim()
            val n1 = m.groupValues[4].toIntOrNull() ?: continue
            val n2 = m.groupValues[5].toIntOrNull() ?: continue
            val n3 = m.groupValues[6].toIntOrNull()
            val n4 = m.groupValues[7].toIntOrNull()
            val (cx, cy) = if (n3 != null && n4 != null) {
                ((n1 + n3) / 2) to ((n2 + n4) / 2)
            } else {
                n1 to n2
            }
            if (cx !in 0..1000 || cy !in 0..1000) continue
            val key = "${rawLabel.lowercase()}:$cx:$cy"
            if (seen.add(key)) {
                results.add(GroundedTapTarget(rawLabel.ifBlank { "Target" }, cx, cy))
            }
        }
        return results
    }
}

// =========================================================================
// 4. OPENSKY (SAAD) — Dynamic Modular Tool Plugin Interface & Store
// =========================================================================
interface AgentToolPlugin {
    val id: String
    val name: String
    val description: String
    suspend fun execute(input: String): ToolExecutionResult
}

data class CustomPluginSpec(
    val id: String = "plg_${UUID.randomUUID().toString().take(8)}",
    val name: String,
    val description: String,
    val endpointUrl: String,
    val method: String = "POST",
    val defaultPayloadJson: String = """{"query":"{{input}}"}"""
)

class WebhookToolPlugin(
    private val spec: CustomPluginSpec,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : AgentToolPlugin {
    override val id: String = spec.id
    override val name: String = spec.name
    override val description: String = spec.description

    override suspend fun execute(input: String): ToolExecutionResult = withContext(Dispatchers.IO) {
        val url = spec.endpointUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@withContext ToolExecutionResult(spec.name, false, "Plugin URL must start with http:// or https://")
        }
        runCatching {
            val reqBuilder = Request.Builder().url(url)
            if (spec.method.equals("GET", ignoreCase = true)) {
                reqBuilder.get()
            } else {
                val safeInput = JSONObject.quote(input).removeSurrounding("\"")
                val payload = spec.defaultPayloadJson.replace("{{input}}", safeInput)
                reqBuilder.post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            }
            client.newCall(reqBuilder.build()).execute().use { res ->
                val body = res.body?.string().orEmpty().take(400)
                ToolExecutionResult(
                    toolName = spec.name,
                    success = res.isSuccessful,
                    output = "HTTP ${res.code}: ${body.ifBlank { "(empty)" }}"
                )
            }
        }.getOrElse {
            ToolExecutionResult(spec.name, false, "Plugin error: ${it.localizedMessage ?: "unreachable"}")
        }
    }
}

class CustomPluginStore(context: Context) {
    private val prefs = context.getSharedPreferences("ironman_custom_plugins", Context.MODE_PRIVATE)

    fun loadAll(): List<CustomPluginSpec> {
        val raw = prefs.getString("plugins_json", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CustomPluginSpec(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            description = o.optString("description"),
                            endpointUrl = o.optString("endpointUrl"),
                            method = o.optString("method", "POST"),
                            defaultPayloadJson = o.optString("defaultPayloadJson", """{"query":"{{input}}"}""")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(spec: CustomPluginSpec): List<CustomPluginSpec> {
        val list = loadAll().filterNot { it.id == spec.id } + spec
        persist(list)
        return list
    }

    fun delete(id: String): List<CustomPluginSpec> {
        val list = loadAll().filterNot { it.id == id }
        persist(list)
        return list
    }

    private fun persist(list: List<CustomPluginSpec>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("description", p.description)
                    .put("endpointUrl", p.endpointUrl)
                    .put("method", p.method)
                    .put("defaultPayloadJson", p.defaultPayloadJson)
            )
        }
        prefs.edit().putString("plugins_json", arr.toString()).apply()
    }
}

// =========================================================================
// 5. OPENULTRON — Reusable Multi-Step Automation Macros / Playbooks
// =========================================================================
enum class MacroStepType(val label: String) {
    OPEN_APP("Open App"),
    OPEN_URL("Open URL"),
    SET_TIMER("Set Timer (sec)"),
    SET_ALARM("Set Alarm (HH:MM)"),
    WAIT_MS("Wait (ms)"),
    READ_SCREEN("Read Screen"),
    SCROLL_DOWN("Scroll Down"),
    SCROLL_UP("Scroll Up"),
    BACK("Press Back"),
    HOME("Go Home"),
    CLICK_LABEL("Click Label"),
    FILL_FIELD("Fill Field (field=val)")
}

data class MacroStep(
    val type: MacroStepType,
    val param: String = ""
)

data class AutomationMacro(
    val id: String = "mac_${UUID.randomUUID().toString().take(8)}",
    val name: String,
    val description: String,
    val steps: List<MacroStep>
)

class MacroStore(context: Context) {
    private val prefs = context.getSharedPreferences("ironman_macros", Context.MODE_PRIVATE)

    val starterMacros = listOf(
        AutomationMacro(
            id = "starter_focus_timer",
            name = "25m Focus Sprint",
            description = "Starts a 25-minute timer and returns Home cleanly.",
            steps = listOf(
                MacroStep(MacroStepType.SET_TIMER, "1500"),
                MacroStep(MacroStepType.HOME, "")
            )
        ),
        AutomationMacro(
            id = "starter_inspect_screen",
            name = "Read & Scroll Screen",
            description = "Reads visible Accessibility UI nodes, scrolls down, and re-reads.",
            steps = listOf(
                MacroStep(MacroStepType.READ_SCREEN, ""),
                MacroStep(MacroStepType.SCROLL_DOWN, ""),
                MacroStep(MacroStepType.WAIT_MS, "600"),
                MacroStep(MacroStepType.READ_SCREEN, "")
            )
        ),
        AutomationMacro(
            id = "starter_open_conzyx",
            name = "Open Conzyx GitHub",
            description = "Launches the browser directly to sunmughan/Conzyx repository.",
            steps = listOf(
                MacroStep(MacroStepType.OPEN_URL, "https://github.com/sunmughan/Conzyx")
            )
        )
    )

    fun loadAll(): List<AutomationMacro> {
        val raw = prefs.getString("macros_json", null) ?: return starterMacros
        val saved = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val stepsArr = o.optJSONArray("steps") ?: JSONArray()
                    val steps = buildList {
                        for (j in 0 until stepsArr.length()) {
                            val s = stepsArr.optJSONObject(j) ?: continue
                            val type = runCatching { MacroStepType.valueOf(s.optString("type")) }.getOrNull() ?: continue
                            add(MacroStep(type, s.optString("param")))
                        }
                    }
                    if (steps.isNotEmpty()) {
                        add(
                            AutomationMacro(
                                id = o.optString("id"),
                                name = o.optString("name"),
                                description = o.optString("description"),
                                steps = steps
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
        return if (saved.isEmpty()) starterMacros else saved
    }

    fun save(macro: AutomationMacro): List<AutomationMacro> {
        val current = loadAll().filterNot { it.id == macro.id }
        val updated = listOf(macro) + current
        persist(updated)
        return updated
    }

    fun delete(id: String): List<AutomationMacro> {
        val updated = loadAll().filterNot { it.id == id }
        persist(updated)
        return updated
    }

    private fun persist(list: List<AutomationMacro>) {
        val arr = JSONArray()
        list.forEach { m ->
            val stepsArr = JSONArray()
            m.steps.forEach { s ->
                stepsArr.put(JSONObject().put("type", s.type.name).put("param", s.param))
            }
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("name", m.name)
                    .put("description", m.description)
                    .put("steps", stepsArr)
            )
        }
        prefs.edit().putString("macros_json", arr.toString()).apply()
    }
}
