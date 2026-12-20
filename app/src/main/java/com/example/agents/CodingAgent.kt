package com.example.agents

/**
 * Specialized Coding Agent generating clean, structured code artifacts, filenames,
 * and technical notes ready for downstream verification or saving by FileManagementAgent.
 */
class CodingAgent(
    private val llmCall: suspend (String) -> String
) : SpecializedAgent {
    override val id = "agent_coding"
    override val name = "Coding Agent"
    override val role = "Engineering & Code"

    override suspend fun execute(subTask: String, context: AgentContext): AgentExecutionResult {
        val upstream = context.formatUpstreamSummary(maxCharsPerEntry = 600)
        val prompt = buildString {
            appendLine("You are IRONMAN's Principal Coding Agent.")
            appendLine("Mission goal: ${context.goal}")
            appendLine("Task: $subTask")
            if (upstream.isNotBlank()) {
                appendLine()
                appendLine("Context from upstream agents:")
                appendLine(upstream)
            }
            appendLine()
            appendLine("Format your output cleanly:")
            appendLine("FILENAME: <suggested_file_name.ext>")
            appendLine("<clean, complete, well-commented code or technical specification>")
        }

        val rawOutput = llmCall(prompt).trim()
        val filename = extractSuggestedFilename(rawOutput) ?: "ironman_snippet.md"
        context.putArtifact("suggested_filename", filename)

        return AgentExecutionResult(
            agentName = name,
            success = rawOutput.isNotBlank(),
            summary = "Generated coding artifact ($filename)\n${rawOutput.take(260)}",
            artifactKey = "code_artifact",
            artifactContent = rawOutput,
            toolActions = listOf("Drafted code artifact: $filename"),
            verified = rawOutput.isNotBlank()
        )
    }

    private fun extractSuggestedFilename(output: String): String? {
        val match = Regex("""(?im)^FILENAME:\s*([A-Za-z0-9_.\-]+)""").find(output)
        return match?.groupValues?.getOrNull(1)?.trim()
    }
}
