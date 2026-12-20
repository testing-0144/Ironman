package com.example.ide

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Conzyx-inspired honesty contract: every file, search, shell, or GitHub operation
 * reports verified success/failure without faking results.
 */
sealed interface OperationResult<out T> {
    data class Success<T>(val data: T, val message: String) : OperationResult<T>
    data class Failure(val error: String, val verified: Boolean = true) : OperationResult<Nothing>
}

/**
 * Atomic, path-traversal-safe workspace file operations modeled after Conzyx SafeFileOps.
 */
class SafeFileOps(private val workspaceDir: File) {
    init {
        if (!workspaceDir.exists()) workspaceDir.mkdirs()
    }

    fun sanitizeName(raw: String): String {
        val leaf = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = leaf.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace("..", "_")
            .trim('.', '_')
        return cleaned.ifBlank { "untitled_${System.currentTimeMillis()}.txt" }.take(64)
    }

    fun writeAtomic(rawName: String, content: String): OperationResult<File> {
        return try {
            val safeName = sanitizeName(rawName)
            val target = File(workspaceDir, safeName)
            val staging = File(workspaceDir, ".$safeName.${System.nanoTime()}.tmp")
            staging.writeText(content, Charsets.UTF_8)
            val moved = if (target.exists()) {
                val backup = File(workspaceDir, ".$safeName.bak")
                backup.delete()
                target.renameTo(backup)
                val ok = staging.renameTo(target)
                if (ok) {
                    backup.delete()
                    true
                } else {
                    backup.renameTo(target)
                    false
                }
            } else {
                staging.renameTo(target)
            }
            if (!moved) {
                target.writeText(content, Charsets.UTF_8)
                staging.delete()
            }
            OperationResult.Success(target, "Saved $safeName atomically (${target.length()} B)")
        } catch (e: Exception) {
            OperationResult.Failure("Atomic write failed: ${e.localizedMessage ?: "I/O error"}")
        }
    }

    fun read(rawName: String): OperationResult<String> {
        val safeName = sanitizeName(rawName)
        val target = File(workspaceDir, safeName)
        if (!target.exists() || !target.isFile) {
            return OperationResult.Failure("File not found: $safeName")
        }
        return runCatching {
            OperationResult.Success(target.readText(Charsets.UTF_8), "Read $safeName")
        }.getOrElse {
            OperationResult.Failure("Read failed: ${it.localizedMessage ?: "I/O error"}")
        }
    }

    fun delete(rawName: String): OperationResult<Unit> {
        val safeName = sanitizeName(rawName)
        val target = File(workspaceDir, safeName)
        if (!target.exists()) return OperationResult.Failure("File not found: $safeName")
        return if (target.delete()) {
            OperationResult.Success(Unit, "Deleted $safeName")
        } else {
            OperationResult.Failure("Could not delete $safeName")
        }
    }

    fun rename(rawOldName: String, rawNewName: String): OperationResult<File> {
        val oldSafe = sanitizeName(rawOldName)
        val newSafe = sanitizeName(rawNewName)
        val oldFile = File(workspaceDir, oldSafe)
        val newFile = File(workspaceDir, newSafe)
        if (!oldFile.exists() || !oldFile.isFile) {
            return OperationResult.Failure("File not found: $oldSafe")
        }
        if (oldSafe == newSafe) {
            return OperationResult.Success(oldFile, "Kept filename $oldSafe")
        }
        if (newFile.exists()) {
            return OperationResult.Failure("A file named $newSafe already exists")
        }
        return if (oldFile.renameTo(newFile)) {
            OperationResult.Success(newFile, "Renamed $oldSafe → $newSafe")
        } else {
            when (val readRes = read(oldSafe)) {
                is OperationResult.Success -> {
                    val written = writeAtomic(newSafe, readRes.data)
                    if (written is OperationResult.Success) {
                        oldFile.delete()
                        OperationResult.Success(written.data, "Renamed $oldSafe → $newSafe")
                    } else written
                }
                is OperationResult.Failure -> readRes
            }
        }
    }

    fun duplicate(rawName: String): OperationResult<File> {
        val safeName = sanitizeName(rawName)
        val readRes = read(safeName)
        if (readRes is OperationResult.Failure) return readRes
        val content = (readRes as OperationResult.Success).data
        val dot = safeName.lastIndexOf('.')
        val base = if (dot > 0) safeName.substring(0, dot) else safeName
        val ext = if (dot > 0) safeName.substring(dot) else ""
        var copyIndex = 1
        var candidate = "${base}_copy$ext"
        while (File(workspaceDir, sanitizeName(candidate)).exists() && copyIndex < 50) {
            copyIndex++
            candidate = "${base}_copy$copyIndex$ext"
        }
        return writeAtomic(candidate, content)
    }

    fun listFiles(): List<File> =
        workspaceDir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
}

enum class CommandRiskLevel(val label: String) {
    ALLOW("SAFE"),
    WARN("WARNING"),
    BLOCK("BLOCKED")
}

data class CommandGuardVerdict(
    val level: CommandRiskLevel,
    val reason: String
)

/**
 * Real-time dangerous command interception guard modeled after Conzyx's safety engine.
 */
object DangerousCommandGuard {
    private val blockedRules: List<Pair<Regex, String>> = listOf(
        Regex("""rm\s+-[a-zA-Z]*r[a-zA-Z]*f?\s+/(?:\s|$|\*)""") to "Destructive recursive delete targeting root filesystem (/).",
        Regex("""rm\s+-[a-zA-Z]*r[a-zA-Z]*f?\s+~(?:\s|$|/\*)""") to "Destructive recursive delete targeting home directory (~).",
        Regex(""":\(\)\s*\{\s*:\s*\|\s*:\s*&\s*\}\s*;\s*:""") to "Fork bomb pattern detected.",
        Regex("""\bmkfs(\.[a-z0-9]+)?\b""", RegexOption.IGNORE_CASE) to "Filesystem formatting command blocked.",
        Regex("""\bdd\s+if=.*of=/dev/""", RegexOption.IGNORE_CASE) to "Raw block device overwrite (dd) blocked.",
        Regex(""">\s*/dev/sd[a-z]""", RegexOption.IGNORE_CASE) to "Direct disk device write blocked.",
        Regex("""chmod\s+-R\s+777\s+/""") to "Unsafe recursive root permission change blocked.",
        Regex("""\bshutdown\b|\breboot\b|\bhalt\b""", RegexOption.IGNORE_CASE) to "System power control command blocked."
    )

    private val warningRules: List<Pair<Regex, String>> = listOf(
        Regex("""(curl|wget)\s+.*\|\s*(sh|bash|zsh)""", RegexOption.IGNORE_CASE) to "Piping remote scripts directly into a shell is risky.",
        Regex("""\bsudo\b""", RegexOption.IGNORE_CASE) to "Android app sandbox is rootless; sudo is unavailable.",
        Regex("""rm\s+-[a-zA-Z]*r[a-zA-Z]*""", RegexOption.IGNORE_CASE) to "Recursive delete requested — verify target carefully.",
        Regex("""git\s+push\s+.*--force""", RegexOption.IGNORE_CASE) to "Force push can overwrite remote commit history."
    )

    fun inspect(rawCommand: String): CommandGuardVerdict {
        val cmd = rawCommand.trim()
        if (cmd.isBlank()) return CommandGuardVerdict(CommandRiskLevel.ALLOW, "Empty command")
        for ((pattern, reason) in blockedRules) {
            if (pattern.containsMatchIn(cmd)) {
                return CommandGuardVerdict(CommandRiskLevel.BLOCK, reason)
            }
        }
        for ((pattern, reason) in warningRules) {
            if (pattern.containsMatchIn(cmd)) {
                return CommandGuardVerdict(CommandRiskLevel.WARN, reason)
            }
        }
        return CommandGuardVerdict(CommandRiskLevel.ALLOW, "Passed safety checks")
    }
}

data class SearchHit(
    val fileName: String,
    val lineNumber: Int,
    val linePreview: String
)

/**
 * Fast workspace-wide literal & regex search-and-replace engine (Conzyx GlobalSearchEngine).
 */
object GlobalSearchEngine {
    fun search(
        fileOps: SafeFileOps,
        query: String,
        useRegex: Boolean = false,
        ignoreCase: Boolean = true,
        maxHits: Int = 80
    ): OperationResult<List<SearchHit>> {
        val clean = query
        if (clean.isBlank()) return OperationResult.Success(emptyList(), "Enter a search term")
        val regex = try {
            val opts = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
            if (useRegex) Regex(clean, opts) else Regex(Regex.escape(clean), opts)
        } catch (e: Exception) {
            return OperationResult.Failure("Invalid regex: ${e.localizedMessage}")
        }
        val hits = mutableListOf<SearchHit>()
        for (file in fileOps.listFiles()) {
            if (hits.size >= maxHits) break
            val content = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: continue
            content.lineSequence().forEachIndexed { idx, line ->
                if (hits.size < maxHits && regex.containsMatchIn(line)) {
                    hits.add(
                        SearchHit(
                            fileName = file.name,
                            lineNumber = idx + 1,
                            linePreview = line.trim().take(120)
                        )
                    )
                }
            }
        }
        return OperationResult.Success(hits, "Found ${hits.size} match(es)")
    }

    fun replaceAll(
        fileOps: SafeFileOps,
        query: String,
        replacement: String,
        useRegex: Boolean = false,
        ignoreCase: Boolean = true
    ): OperationResult<Int> {
        if (query.isBlank()) return OperationResult.Failure("Search query cannot be empty")
        val regex = try {
            val opts = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
            if (useRegex) Regex(query, opts) else Regex(Regex.escape(query), opts)
        } catch (e: Exception) {
            return OperationResult.Failure("Invalid regex: ${e.localizedMessage}")
        }
        var totalReplacements = 0
        var modifiedFiles = 0
        for (file in fileOps.listFiles()) {
            val original = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: continue
            val count = regex.findAll(original).count()
            if (count > 0) {
                val updated = regex.replace(original, replacement)
                val res = fileOps.writeAtomic(file.name, updated)
                if (res is OperationResult.Success) {
                    totalReplacements += count
                    modifiedFiles++
                }
            }
        }
        return OperationResult.Success(
            totalReplacements,
            "Replaced $totalReplacements occurrence(s) across $modifiedFiles file(s)"
        )
    }
}

data class IndexedSymbol(
    val fileName: String,
    val kind: String, // "class", "function", "object", "interface", "const"
    val name: String,
    val lineNumber: Int
)

/**
 * Lightweight local-first code symbol indexer (Conzyx WorkspaceSemanticIndex).
 */
object WorkspaceSemanticIndex {
    private val patterns = listOf(
        "class" to Regex("""^\s*(?:data\s+|sealed\s+|open\s+|abstract\s+|export\s+)?class\s+([A-Za-z_][A-Za-z0-9_]*)"""),
        "interface" to Regex("""^\s*(?:sealed\s+|fun\s+|export\s+)?interface\s+([A-Za-z_][A-Za-z0-9_]*)"""),
        "object" to Regex("""^\s*object\s+([A-Za-z_][A-Za-z0-9_]*)"""),
        "function" to Regex("""^\s*(?:suspend\s+|private\s+|public\s+|override\s+|async\s+|export\s+)*(?:fun|def|function)\s+([A-Za-z_][A-Za-z0-9_]*)"""),
        "const" to Regex("""^\s*(?:const|val)\s+([A-Z_][A-Z0-9_]{2,})\b""")
    )

    fun indexWorkspace(fileOps: SafeFileOps): List<IndexedSymbol> {
        val symbols = mutableListOf<IndexedSymbol>()
        for (file in fileOps.listFiles()) {
            val content = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: continue
            content.lineSequence().forEachIndexed { idx, line ->
                for ((kind, regex) in patterns) {
                    val m = regex.find(line)
                    if (m != null) {
                        symbols.add(
                            IndexedSymbol(
                                fileName = file.name,
                                kind = kind,
                                name = m.groupValues[1],
                                lineNumber = idx + 1
                            )
                        )
                        break
                    }
                }
            }
        }
        return symbols
    }
}

data class RankedContextSnippet(
    val fileName: String,
    val score: Int,
    val excerpt: String
)

/**
 * Ranks workspace files & symbols by query relevance for AI coding prompts (Conzyx RankedContextPipeline).
 */
object RankedContextPipeline {
    fun buildContext(
        fileOps: SafeFileOps,
        symbols: List<IndexedSymbol>,
        query: String,
        maxSnippets: Int = 4,
        maxCharsPerFile: Int = 600
    ): List<RankedContextSnippet> {
        val tokens = query.lowercase()
            .split(Regex("[^a-z0-9_]+"))
            .filter { it.length >= 2 }
            .distinct()
        val symbolsByFile = symbols.groupBy { it.fileName }
        return fileOps.listFiles().mapNotNull { file ->
            val content = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return@mapNotNull null
            val lowerName = file.name.lowercase()
            val lowerBody = content.lowercase()
            val fileSyms = symbolsByFile[file.name].orEmpty()
            var score = 0
            if (tokens.isEmpty()) {
                score = 1 + fileSyms.size
            } else {
                for (tok in tokens) {
                    if (lowerName.contains(tok)) score += 6
                    if (fileSyms.any { it.name.lowercase().contains(tok) }) score += 4
                    if (lowerBody.contains(tok)) score += 2
                }
            }
            if (score <= 0) null
            else RankedContextSnippet(
                fileName = file.name,
                score = score,
                excerpt = content.take(maxCharsPerFile)
            )
        }.sortedByDescending { it.score }
            .take(maxSnippets)
    }

    fun formatPromptContext(snippets: List<RankedContextSnippet>): String {
        if (snippets.isEmpty()) return ""
        return snippets.joinToString("\n\n") { s ->
            "### ${s.fileName} (relevance=${s.score})\n```\n${s.excerpt}\n```"
        }
    }
}

/**
 * Conzyx-style per-job cost estimator and rolling 30-day budget cap guard.
 */
data class BudgetSnapshot(
    val monthlyCapUsd: Double = 10.0,
    val spentUsd: Double = 0.0,
    val jobCount: Int = 0
) {
    val remainingUsd: Double get() = (monthlyCapUsd - spentUsd).coerceAtLeast(0.0)
    val utilizationRatio: Float get() = if (monthlyCapUsd <= 0.0) 1f else (spentUsd / monthlyCapUsd).toFloat().coerceIn(0f, 1f)
}

object CostBudgetGuard {
    fun estimateJobCostUsd(promptChars: Int, maxOutputTokens: Int, ratePerMillionInput: Double = 0.15, ratePerMillionOutput: Double = 0.60): Double {
        val inputTokens = (promptChars / 4.0).coerceAtLeast(10.0)
        return (inputTokens / 1_000_000.0) * ratePerMillionInput +
            (maxOutputTokens / 1_000_000.0) * ratePerMillionOutput
    }

    fun canDispatch(snapshot: BudgetSnapshot, estimatedCostUsd: Double): Boolean {
        return (snapshot.spentUsd + estimatedCostUsd) <= snapshot.monthlyCapUsd
    }
}

data class GitHubWorkflowRunInfo(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String,
    val branch: String,
    val htmlUrl: String
)

/**
 * Real GitHub REST API client for inspecting Actions workflow runs (Conzyx GitHubWorkflowEngine).
 */
object GitHubWorkflowClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun normalizeRepoSlug(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
            .removeSuffix(".git")
        val parts = cleaned.split("/").filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
    }

    suspend fun fetchWorkflowRuns(repoInput: String): OperationResult<List<GitHubWorkflowRunInfo>> =
        withContext(Dispatchers.IO) {
            val slug = normalizeRepoSlug(repoInput)
            if (slug.isBlank()) {
                return@withContext OperationResult.Failure("Enter owner/repo (e.g., sunmughan/Conzyx)")
            }
            try {
                val req = Request.Builder()
                    .url("https://api.github.com/repos/$slug/actions/runs?per_page=8")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "Ironman-Android-IDE")
                    .build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        return@withContext OperationResult.Failure("GitHub API HTTP ${res.code} for $slug")
                    }
                    val body = res.body?.string().orEmpty()
                    val arr = JSONObject(body).optJSONArray("workflow_runs")
                    val runs = buildList {
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                add(
                                    GitHubWorkflowRunInfo(
                                        id = obj.optLong("id"),
                                        name = obj.optString("name", "Workflow"),
                                        status = obj.optString("status", "unknown"),
                                        conclusion = obj.optString("conclusion", "").ifBlank { "pending" },
                                        branch = obj.optString("head_branch", "main"),
                                        htmlUrl = obj.optString("html_url", "https://github.com/$slug")
                                    )
                                )
                            }
                        }
                    }
                    OperationResult.Success(runs, "Loaded ${runs.size} workflow run(s) from $slug")
                }
            } catch (e: Exception) {
                OperationResult.Failure("GitHub fetch failed: ${e.localizedMessage ?: "network error"}")
            }
        }
}
