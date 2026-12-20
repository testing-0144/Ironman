package com.example.agents

import com.example.services.ActionOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeAndroidUiController(
    private val ready: Boolean = true,
    private val screenText: String = "Active app: com.example.demo\n1. [Email] (input)\n2. [Continue] (clickable)",
    private val failOnClick: String? = null
) : AndroidUiController {
    val calls = mutableListOf<String>()

    override fun isAccessibilityReady(): Boolean = ready
    override fun readScreenSummary(): String = screenText
    override fun openApp(appName: String): ActionOutcome {
        calls.add("openApp:$appName")
        return ActionOutcome(true, true, "Opened $appName")
    }
    override fun openUrl(url: String): ActionOutcome {
        calls.add("openUrl:$url")
        return ActionOutcome(true, true, "Opened $url")
    }
    override fun click(target: String): ActionOutcome {
        calls.add("click:$target")
        return if (failOnClick != null && target.equals(failOnClick, ignoreCase = true)) {
            ActionOutcome(false, true, "No clickable element matched \"$target\"")
        } else {
            ActionOutcome(true, true, "Clicked \"$target\"")
        }
    }
    override fun clickById(viewId: String): ActionOutcome {
        calls.add("clickById:$viewId")
        return ActionOutcome(true, true, "Clicked ID $viewId")
    }
    override fun fillField(field: String, value: String): ActionOutcome {
        calls.add("fill:$field=${ControlProtocol.redactSensitiveValue(field, value)}")
        return ActionOutcome(true, true, "Filled $field")
    }
    override fun typeFocused(text: String): ActionOutcome {
        calls.add("type:$text")
        return ActionOutcome(true, true, "Typed $text")
    }
    override fun scroll(down: Boolean): ActionOutcome {
        calls.add("scroll:$down")
        return ActionOutcome(true, true, "Scrolled")
    }
    override fun pressBack(): ActionOutcome {
        calls.add("back")
        return ActionOutcome(true, true, "Back")
    }
    override fun pressHome(): ActionOutcome {
        calls.add("home")
        return ActionOutcome(true, true, "Home")
    }
    override fun openRecents(): ActionOutcome {
        calls.add("recents")
        return ActionOutcome(true, true, "Recents")
    }
    override fun openNotifications(): ActionOutcome {
        calls.add("notifications")
        return ActionOutcome(true, true, "Notifications")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AndroidControlAgentTest {

    @Test
    fun parseCommandsJson_handlesMarkdownFenceAndClampsWait() {
        val raw = """
            ```json
            {
              "steps": [
                {"action": "open_app", "target": "Settings"},
                {"action": "wait", "millis": 99999},
                {"action": "fill_field", "field": "Email", "value": "alex@example.com"},
                {"action": "click", "target": "Continue"},
                {"action": "unsupported_action"},
                {"action": "done", "summary": "Form ready"}
              ]
            }
            ```
        """.trimIndent()
        val parsed = ControlProtocol.parseCommandsJson(raw)
        assertEquals(5, parsed.size)
        assertEquals(ControlCommand.OpenApp("Settings"), parsed[0])
        assertEquals(ControlCommand.Wait(3000L), parsed[1])
        assertEquals(ControlCommand.FillField("Email", "alex@example.com"), parsed[2])
        assertEquals(ControlCommand.Click("Continue"), parsed[3])
        assertEquals(ControlCommand.Done("Form ready"), parsed[4])
    }

    @Test
    fun extractHeuristicCommands_parsesMultiStepDirectGoal() {
        val cmds = ControlProtocol.extractHeuristicCommands(
            "open Chrome, fill Search with Jetpack Compose, click Search, scroll down"
        )
        assertEquals(4, cmds.size)
        assertEquals(ControlCommand.OpenApp("Chrome"), cmds[0])
        assertEquals(ControlCommand.FillField("Search", "Jetpack Compose"), cmds[1])
        assertEquals(ControlCommand.Click("Search"), cmds[2])
        assertEquals(ControlCommand.Scroll(down = true), cmds[3])
    }

    @Test
    fun redactSensitiveValue_masksPasswordsAndOtps() {
        assertEquals("[REDACTED]", ControlProtocol.redactSensitiveValue("Password", "s3cr3t"))
        assertEquals("[REDACTED]", ControlProtocol.redactSensitiveValue("Login OTP", "482910"))
        assertEquals("[REDACTED]", ControlProtocol.redactSensitiveValue("Card CVV", "999"))
        assertEquals("\"alex@example.com\"", ControlProtocol.redactSensitiveValue("Email", "alex@example.com"))
    }

    @Test
    fun runGoal_executesPlannedStepsAndStopsOnFailure() = runTest {
        val controller = FakeAndroidUiController(failOnClick = "Missing")
        val agent = AndroidControlAgent(
            controller = controller,
            llmCall = {
                """{"steps":[{"action":"fill_field","field":"Email","value":"user@demo.com"},{"action":"click","target":"Missing"},{"action":"home"}]}"""
            },
            settleDelayMs = 0L
        )
        val trace = mutableListOf<List<ControlStepStatus>>()
        val result = agent.runGoal("Fill email and click missing") { trace.add(it) }

        assertFalse(result.success)
        assertEquals(listOf("fill:Email=\"user@demo.com\"", "click:Missing"), controller.calls)
        assertEquals(ControlStepState.OK, trace.last()[0].state)
        assertEquals(ControlStepState.FAILED, trace.last()[1].state)
        assertEquals(ControlStepState.PENDING, trace.last()[2].state)
    }

    @Test
    fun runGoal_dryRunSkipsExternalSideEffects() = runTest {
        val controller = FakeAndroidUiController()
        val agent = AndroidControlAgent(
            controller = controller,
            llmCall = { "" }, // falls back to deterministic heuristic
            settleDelayMs = 0L
        )
        val result = agent.runGoal(
            goal = "open Settings, scroll down",
            allowExternalSideEffects = false
        )
        assertTrue(result.success)
        assertTrue(controller.calls.isEmpty())
        assertTrue(result.toolActions.size == 2)
    }
}
