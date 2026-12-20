package com.example.agents

import android.content.Context
import com.example.services.ActionOutcome
import com.example.services.AndroidActionExecutor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject

sealed interface ControlCommand {
    data class OpenApp(val appName: String) : ControlCommand
    data class OpenUrl(val url: String) : ControlCommand
    data class Click(val target: String) : ControlCommand
    data class ClickId(val viewId: String) : ControlCommand
    data class FillField(val field: String, val value: String) : ControlCommand
    data class TypeFocused(val text: String) : ControlCommand
    data class Scroll(val down: Boolean) : ControlCommand
    data object Back : ControlCommand
    data object Home : ControlCommand
    data object Recents : ControlCommand
    data object Notifications : ControlCommand
    data class Wait(val millis: Long = 600L) : ControlCommand
    data class Done(val summary: String) : ControlCommand

    fun describe(): String = when (this) {
        is OpenApp -> "Open app \"$appName\""
        is OpenUrl -> "Open URL $url"
        is Click -> "Click \"$target\""
        is ClickId -> "Click ID \"$viewId\""
        is FillField -> "Fill \"$field\" = ${ControlProtocol.redactSensitiveValue(field, value)}"
        is TypeFocused -> "Type \"${text.take(30)}\""
        is Scroll -> if (down) "Scroll down" else "Scroll up"
        Back -> "Navigate Back"
        Home -> "Navigate Home"
        Recents -> "Open Recents"
        Notifications -> "Open Notifications"
        is Wait -> "Wait ${millis}ms"
        is Done -> "Done: $summary"
    }
}

enum class ControlStepState {
    PENDING,
    RUNNING,
    OK,
    FAILED,
    SKIPPED
}

data class ControlStepStatus(
    val index: Int,
    val label: String,
    val state: ControlStepState,
    val detail: String = ""
)

interface AndroidUiController {
    fun isAccessibilityReady(): Boolean
    fun readScreenSummary(): String
    fun openApp(appName: String): ActionOutcome
    fun openUrl(url: String): ActionOutcome
    fun click(target: String): ActionOutcome
    fun clickById(viewId: String): ActionOutcome
    fun fillField(field: String, value: String): ActionOutcome
    fun typeFocused(text: String): ActionOutcome
    fun scroll(down: Boolean): ActionOutcome
    fun pressBack(): ActionOutcome
    fun pressHome(): ActionOutcome
    fun openRecents(): ActionOutcome
    fun openNotifications(): ActionOutcome
}

class RealAndroidUiController(private val context: Context) : AndroidUiController {
    override fun isAccessibilityReady(): Boolean = AndroidActionExecutor.isAccessibilityReady()
    override fun readScreenSummary(): String = AndroidActionExecutor.readActiveScreen().message
    override fun openApp(appName: String): ActionOutcome = AndroidActionExecutor.launchAppByLabel(context, appName)
    override fun openUrl(url: String): ActionOutcome = AndroidActionExecutor.openUrl(context, url)
    override fun click(target: String): ActionOutcome = AndroidActionExecutor.clickElement(target)
    override fun clickById(viewId: String): ActionOutcome = AndroidActionExecutor.clickByViewId(viewId)
    override fun fillField(field: String, value: String): ActionOutcome = AndroidActionExecutor.fillField(field, value)
    override fun typeFocused(text: String): ActionOutcome = AndroidActionExecutor.typeIntoFocusedField(text)
    override fun scroll(down: Boolean): ActionOutcome = AndroidActionExecutor.scroll(down)
    override fun pressBack(): ActionOutcome = AndroidActionExecutor.pressBack()
    override fun pressHome(): ActionOutcome = AndroidActionExecutor.pressHome()
    override fun openRecents(): ActionOutcome = AndroidActionExecutor.openRecents()
    override fun openNotifications(): ActionOutcome = AndroidActionExecutor.openNotifications()
}

/**
 * Pure protocol helpers for parsing LLM action plans, deterministic direct commands,
 * and redacting sensitive form inputs (passwords, OTP, PIN, CVV, tokens).
 */
object ControlProtocol {
    private val sensitiveKeywords = listOf("password", "passcode", "pin", "otp", "cvv", "secret", "token", "key")
    private val openAppRegex = Regex("""^(?:open|launch)\s+(?:app\s+)?(.+)$""", RegexOption.IGNORE_CASE)
    private val openUrlRegex = Regex("""^(?:go to|visit|open)\s+(https?://\S+|\S+\.(?:com|org|net|io|dev|ai|edu)\S*)$""", RegexOption.IGNORE_CASE)
    private val clickRegex = Regex("""^(?:click|tap|press)\s+(?:on\s+)?(?:the\s+)?["']?(.+?)["']?$""", RegexOption.IGNORE_CASE)
    private val fillRegex = Regex("""^(?:fill|enter|set|put)\s+["']?(.+?)["']?\s+(?:with|to|as|=)\s+["']?(.+?)["']?$""", RegexOption.IGNORE_CASE)
    private val typeRegex = Regex("""^type\s+["']?(.+?)["']?$""", RegexOption.IGNORE_CASE)

    fun redactSensitiveValue(field: String, value: String): String {
        val lower = field.lowercase()
        return if (sensitiveKeywords.any { lower.contains(it) }) {
            "[REDACTED]"
        } else {
            "\"${value.take(36)}\""
        }
    }

    fun isSensitiveField(field: String): Boolean {
        val lower = field.lowercase()
        return sensitiveKeywords.any { lower.contains(it) }
    }

    private fun stripCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    /**
     * Parses a JSON array or `{"steps": [...]}` object of UI control commands.
     */
    fun parseCommandsJson(raw: String): List<ControlCommand> {
        val cleaned = stripCodeFences(raw)
        if (cleaned.isBlank()) return emptyList()

        val jsonStart = cleaned.indexOfFirst { it == '[' || it == '{' }
        if (jsonStart < 0) return emptyList()
        val slice = cleaned.substring(jsonStart)

        val arr = runCatching {
            if (slice.startsWith("[")) JSONArray(slice)
            else {
                val obj = JSONObject(slice)
                obj.optJSONArray("steps") ?: obj.optJSONArray("actions")
            }
        }.getOrNull() ?: return emptyList()

        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val action = obj.optString("action").ifBlank { obj.optString("type") }.trim().lowercase()
                val cmd: ControlCommand? = when (action) {
                    "open_app", "launch_app" -> obj.optString("target").ifBlank { obj.optString("app") }
                        .trim().takeIf { it.isNotBlank() }?.let { ControlCommand.OpenApp(it) }
                    "open_url", "browse" -> obj.optString("url").ifBlank { obj.optString("target") }
                        .trim().takeIf { it.isNotBlank() }?.let { ControlCommand.OpenUrl(it) }
                    "click", "tap" -> obj.optString("target").ifBlank { obj.optString("label") }
                        .trim().takeIf { it.isNotBlank() }?.let { ControlCommand.Click(it) }
                    "click_id" -> obj.optString("view_id").ifBlank { obj.optString("target") }
                        .trim().takeIf { it.isNotBlank() }?.let { ControlCommand.ClickId(it) }
                    "fill", "fill_field", "set_text" -> {
                        val field = obj.optString("field").ifBlank { obj.optString("target") }.trim()
                        val value = obj.optString("value").ifBlank { obj.optString("text") }
                        if (field.isNotBlank()) ControlCommand.FillField(field, value) else null
                    }
                    "type", "type_focused" -> obj.optString("text").ifBlank { obj.optString("value") }
                        .takeIf { it.isNotBlank() }?.let { ControlCommand.TypeFocused(it) }
                    "scroll", "scroll_down" -> ControlCommand.Scroll(down = true)
                    "scroll_up" -> ControlCommand.Scroll(down = false)
                    "back" -> ControlCommand.Back
                    "home" -> ControlCommand.Home
                    "recents" -> ControlCommand.Recents
                    "notifications" -> ControlCommand.Notifications
                    "wait" -> {
                        val ms = obj.optLong("millis", 600L).coerceIn(100L, 3000L)
                        ControlCommand.Wait(ms)
                    }
                    "done" -> ControlCommand.Done(obj.optString("summary").ifBlank { "Task completed" })
                    else -> null
                }
                if (cmd != null) add(cmd)
            }
        }
    }

    /**
     * Deterministic fallback parser for direct multi-step instructions such as:
     * "open Chrome, fill Search with Kotlin, click Search"
     */
    fun extractHeuristicCommands(goal: String): List<ControlCommand> {
        val clauses = goal.split(Regex("""\s*(?:,|;|\bthen\b|\band then\b|\band\b)\s*""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        return buildList {
            for (clause in clauses) {
                val lower = clause.lowercase()
                when {
                    lower == "go back" || lower == "back" || lower == "press back" -> add(ControlCommand.Back)
                    lower == "go home" || lower == "home" || lower == "press home" -> add(ControlCommand.Home)
                    lower.contains("recent") -> add(ControlCommand.Recents)
                    lower.contains("notification") -> add(ControlCommand.Notifications)
                    lower.contains("scroll down") || lower == "scroll" -> add(ControlCommand.Scroll(down = true))
                    lower.contains("scroll up") -> add(ControlCommand.Scroll(down = false))
                    fillRegex.matches(clause) -> {
                        val m = fillRegex.find(clause)!!
                        add(ControlCommand.FillField(m.groupValues[1].trim(), m.groupValues[2].trim()))
                    }
                    openUrlRegex.matches(clause) -> {
                        val m = openUrlRegex.find(clause)!!
                        add(ControlCommand.OpenUrl(m.groupValues[1].trim()))
                    }
                    openAppRegex.matches(clause) -> {
                        val m = openAppRegex.find(clause)!!
                        add(ControlCommand.OpenApp(m.groupValues[1].trim()))
                    }
                    clickRegex.matches(clause) -> {
                        val m = clickRegex.find(clause)!!
                        add(ControlCommand.Click(m.groupValues[1].trim()))
                    }
                    typeRegex.matches(clause) -> {
                        val m = typeRegex.find(clause)!!
                        add(ControlCommand.TypeFocused(m.groupValues[1].trim()))
                    }
                }
            }
        }
    }
}

/**
 * Specialized Android Control Agent (OpenUltron + Freefall architecture).
 * Plans and executes safe AccessibilityService actions to navigate apps,
 * click elements, scroll, and fill forms with step-by-step verification.
 */
class AndroidControlAgent(
    private val controller: AndroidUiController,
    private val llmCall: suspend (String) -> String,
    private val maxSteps: Int = 8,
    private val settleDelayMs: Long = 500L
) : SpecializedAgent {
    override val id = "agent_android_control"
    override val name = "Android Control Agent"
    override val role = "UI Navigation & Forms"

    suspend fun planCommands(goal: String): List<ControlCommand> {
        val screenSummary = if (controller.isAccessibilityReady()) {
            controller.readScreenSummary()
        } else {
            "Accessibility Service is currently disabled. Only app/URL launches are available."
        }
        val prompt = """
            You are IRONMAN's Android Control Agent.
            Convert the user's goal into a safe JSON action plan.
            Return ONLY valid JSON: {"steps":[{"action":"...","target":"...","field":"...","value":"...","url":"...","text":"...","millis":500,"summary":"..."}]}
            Allowed actions: open_app, open_url, click, click_id, fill_field, type_focused, scroll_down, scroll_up, back, home, recents, notifications, wait, done.
            Rules:
            - Maximum $maxSteps steps.
            - Never invent fake passwords or submit financial transactions without explicit user text.
            - Use exact labels or view IDs seen in the current screen snapshot when available.

            Current screen:
            $screenSummary

            User goal: $goal
        """.trimIndent()

        val rawPlan = runCatching { llmCall(prompt) }.getOrDefault("")
        val parsed = ControlProtocol.parseCommandsJson(rawPlan)
        if (parsed.isNotEmpty()) return parsed.take(maxSteps)
        return ControlProtocol.extractHeuristicCommands(goal).take(maxSteps)
    }

    suspend fun runGoal(
        goal: String,
        allowExternalSideEffects: Boolean = true,
        onStepUpdate: (List<ControlStepStatus>) -> Unit = {}
    ): AgentExecutionResult {
        val commands = planCommands(goal)
        if (commands.isEmpty()) {
            return AgentExecutionResult(
                agentName = name,
                success = false,
                summary = "Could not build an action plan for \"$goal\". Try phrasing like: \"Open Settings, scroll down, click Battery\".",
                verified = true
            )
        }

        val statuses = commands.mapIndexed { idx, cmd ->
            ControlStepStatus(idx + 1, cmd.describe(), ControlStepState.PENDING)
        }.toMutableList()
        onStepUpdate(statuses.toList())

        val actionsLog = mutableListOf<String>()
        var succeeded = 0
        var failed = 0

        for ((index, cmd) in commands.withIndex()) {
            currentCoroutineContext().ensureActive()

            if (!allowExternalSideEffects && cmd !is ControlCommand.Wait && cmd !is ControlCommand.Done) {
                statuses[index] = statuses[index].copy(
                    state = ControlStepState.SKIPPED,
                    detail = "Dry-run plan only (external side effects disabled)"
                )
                actionsLog.add("Planned: ${cmd.describe()}")
                onStepUpdate(statuses.toList())
                continue
            }

            statuses[index] = statuses[index].copy(state = ControlStepState.RUNNING, detail = "Executing...")
            onStepUpdate(statuses.toList())

            try {
                if (cmd is ControlCommand.Wait) {
                    delay(cmd.millis)
                    statuses[index] = statuses[index].copy(state = ControlStepState.OK, detail = "Settled")
                    actionsLog.add("Waited ${cmd.millis}ms")
                    succeeded++
                    onStepUpdate(statuses.toList())
                    continue
                }
                if (cmd is ControlCommand.Done) {
                    statuses[index] = statuses[index].copy(state = ControlStepState.OK, detail = cmd.summary)
                    actionsLog.add("Done: ${cmd.summary}")
                    succeeded++
                    onStepUpdate(statuses.toList())
                    break
                }

                val outcome = executeCommand(cmd)
                if (outcome.success) {
                    succeeded++
                    statuses[index] = statuses[index].copy(state = ControlStepState.OK, detail = outcome.message)
                    actionsLog.add("✓ ${outcome.message}")
                } else {
                    failed++
                    statuses[index] = statuses[index].copy(state = ControlStepState.FAILED, detail = outcome.message)
                    actionsLog.add("✗ ${outcome.message}")
                    onStepUpdate(statuses.toList())
                    break
                }
                onStepUpdate(statuses.toList())

                if (index < commands.lastIndex && settleDelayMs > 0L) {
                    delay(settleDelayMs)
                }
            } catch (e: CancellationException) {
                statuses[index] = statuses[index].copy(state = ControlStepState.SKIPPED, detail = "Cancelled")
                onStepUpdate(statuses.toList())
                throw e
            }
        }

        val summary = if (!allowExternalSideEffects) {
            "Prepared ${commands.size}-step UI plan for \"$goal\" (confirmation required before execution)."
        } else if (failed == 0) {
            "Executed $succeeded/${commands.size} UI step(s) for \"$goal\"."
        } else {
            "Completed $succeeded step(s) before stopping: ${statuses.firstOrNull { it.state == ControlStepState.FAILED }?.detail.orEmpty()}"
        }

        return AgentExecutionResult(
            agentName = name,
            success = failed == 0,
            summary = summary,
            artifactKey = "android_control_trace",
            artifactContent = actionsLog.joinToString("\n"),
            toolActions = actionsLog,
            verified = true
        )
    }

    private fun executeCommand(cmd: ControlCommand): ActionOutcome = when (cmd) {
        is ControlCommand.OpenApp -> controller.openApp(cmd.appName)
        is ControlCommand.OpenUrl -> controller.openUrl(cmd.url)
        is ControlCommand.Click -> controller.click(cmd.target)
        is ControlCommand.ClickId -> controller.clickById(cmd.viewId)
        is ControlCommand.FillField -> controller.fillField(cmd.field, cmd.value)
        is ControlCommand.TypeFocused -> controller.typeFocused(cmd.text)
        is ControlCommand.Scroll -> controller.scroll(cmd.down)
        ControlCommand.Back -> controller.pressBack()
        ControlCommand.Home -> controller.pressHome()
        ControlCommand.Recents -> controller.openRecents()
        ControlCommand.Notifications -> controller.openNotifications()
        is ControlCommand.Wait -> ActionOutcome(true, true, "Waited ${cmd.millis}ms")
        is ControlCommand.Done -> ActionOutcome(true, true, cmd.summary)
    }

    override suspend fun execute(subTask: String, context: AgentContext): AgentExecutionResult {
        return runGoal(
            goal = subTask,
            allowExternalSideEffects = context.allowExternalSideEffects
        )
    }
}
