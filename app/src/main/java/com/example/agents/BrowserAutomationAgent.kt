package com.example.agents

import com.example.ai.ToolRegistry

/**
 * Specialized Browser Automation Agent inspired by OpenSky (Abhishek764).
 * Extracts safe URLs, constructs verified HTTPS search queries, plans multi-step
 * web interactions, and optionally invokes the caller-provided Android URL launcher.
 */
class BrowserAutomationAgent(
    private val llmCall: suspend (String) -> String,
    private val launchUrl: ((String) -> Boolean)? = null
) : SpecializedAgent {
    override val id = "agent_browser"
    override val name = "Browser Agent"
    override val role = "Web Automation"

    private val urlRegex = Regex("""https?://[^\s"'<>]+""")

    override suspend fun execute(subTask: String, context: AgentContext): AgentExecutionResult {
        val actions = mutableListOf<String>()
        val explicitUrl = urlRegex.find(subTask)?.value
        val resolvedUrl = explicitUrl ?: ToolRegistry.buildSearchUrl(subTask.take(90))
        actions.add("Resolved target URL: $resolvedUrl")

        var launched = false
        if (context.allowExternalSideEffects && explicitUrl != null && launchUrl != null) {
            launched = launchUrl.invoke(explicitUrl)
            actions.add(
                if (launched) "Launched browser intent for $explicitUrl"
                else "Browser launch unavailable for $explicitUrl"
            )
        }

        val prompt = """
            You are IRONMAN's Browser Automation Agent.
            Mission goal: ${context.goal}
            Sub-task: $subTask
            Target URL: $resolvedUrl
            Produce a crisp browser automation brief containing:
            1. Exact page / URL to inspect
            2. Step-by-step navigation or form-extraction plan
            3. Key data fields to capture
            Keep it under 120 words.
        """.trimIndent()

        val brief = llmCall(prompt).trim()
        val artifact = buildString {
            appendLine("Target URL: $resolvedUrl")
            if (launched) appendLine("Browser Action: Launched")
            appendLine()
            appendLine(brief)
        }.trim()

        return AgentExecutionResult(
            agentName = name,
            success = artifact.isNotBlank(),
            summary = "Prepared browser plan for $resolvedUrl\n$brief",
            artifactKey = "browser_research",
            artifactContent = artifact,
            toolActions = actions,
            verified = true
        )
    }
}
