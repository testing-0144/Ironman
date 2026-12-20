package com.example.agents

import java.io.File

data class WorkspaceFileInfo(
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

/**
 * Sandboxed workspace file manager enabling real file create, read, list, and delete
 * operations inside app-private storage (zero broad storage permissions, path-traversal safe).
 */
class WorkspaceFileStore(private val workspaceDir: File) {
    init {
        if (!workspaceDir.exists()) workspaceDir.mkdirs()
    }

    fun sanitizeFileName(raw: String): String {
        val leaf = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = leaf.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace("..", "_")
            .trim('.', '_')
        return cleaned.ifBlank { "note_${System.currentTimeMillis()}.txt" }.take(64)
    }

    fun saveFile(rawName: String, content: String): File {
        val safeName = sanitizeFileName(rawName)
        val target = File(workspaceDir, safeName)
        target.writeText(content, Charsets.UTF_8)
        return target
    }

    fun readFile(rawName: String): String? {
        val safeName = sanitizeFileName(rawName)
        val target = File(workspaceDir, safeName)
        return if (target.exists() && target.isFile) target.readText(Charsets.UTF_8) else null
    }

    fun listFiles(): List<WorkspaceFileInfo> {
        return workspaceDir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?.map { WorkspaceFileInfo(it.name, it.length(), it.lastModified()) }
            ?: emptyList()
    }

    fun deleteFile(rawName: String): Boolean {
        val safeName = sanitizeFileName(rawName)
        val target = File(workspaceDir, safeName)
        return target.exists() && target.delete()
    }
}

/**
 * Specialized File Management Agent that persists upstream blackboard artifacts (e.g.,
 * Coding Agent outputs or Browser Agent research briefs) or generated summaries into
 * IRONMAN's sandboxed workspace and verifies byte size on disk.
 */
class FileManagementAgent(
    private val store: WorkspaceFileStore,
    private val llmCall: suspend (String) -> String
) : SpecializedAgent {
    override val id = "agent_file"
    override val name = "File Agent"
    override val role = "File Management"

    override suspend fun execute(subTask: String, context: AgentContext): AgentExecutionResult {
        val codeArtifact = context.getArtifact("code_artifact")
        val browserArtifact = context.getArtifact("browser_research")
        val suggestedName = context.getArtifact("suggested_filename")

        val fileName = suggestedName ?: run {
            val slug = context.goal
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(28)
                .ifBlank { "mission" }
            "${slug}_${context.runId.take(4)}.md"
        }

        val contentToWrite = when {
            !codeArtifact.isNullOrBlank() -> codeArtifact
            !browserArtifact.isNullOrBlank() -> browserArtifact
            else -> {
                val upstream = context.formatUpstreamSummary()
                llmCall(
                    """
                    You are IRONMAN's File Management Agent.
                    Organize a crisp markdown document for:
                    Goal: ${context.goal}
                    Task: $subTask
                    Upstream notes: $upstream
                    """.trimIndent()
                ).trim()
            }
        }

        val saved = store.saveFile(fileName, contentToWrite)
        val exists = saved.exists() && saved.length() > 0L

        return AgentExecutionResult(
            agentName = name,
            success = exists,
            summary = if (exists) {
                "Saved & verified ${saved.name} (${saved.length()} bytes) in workspace."
            } else {
                "Failed to verify saved file ${saved.name}."
            },
            artifactKey = "saved_file",
            artifactContent = saved.name,
            toolActions = listOf("Wrote ${saved.name} (${saved.length()} bytes)"),
            verified = exists
        )
    }
}
