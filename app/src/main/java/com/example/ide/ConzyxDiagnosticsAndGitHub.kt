package com.example.ide

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class DiagnosticSeverity(val label: String) {
    ERROR("ERROR"),
    WARNING("WARN"),
    INFO("INFO")
}

data class CodeDiagnostic(
    val line: Int,
    val severity: DiagnosticSeverity,
    val message: String
)

/**
 * Local LSP-inspired static code diagnostics scanner for Conzyx AI IDE.
 * Checks delimiter balancing, TODO/FIXME/HACK markers, line lengths, and basic Kotlin issues.
 */
object ConzyxDiagnosticsEngine {
    private val markerRegex = Regex("""\b(TODO|FIXME|HACK|BUG)\b[:\s-]*(.*)""", RegexOption.IGNORE_CASE)

    fun analyze(fileName: String, content: String): List<CodeDiagnostic> {
        val diagnostics = mutableListOf<CodeDiagnostic>()
        val isCode = listOf(".kt", ".java", ".js", ".ts", ".json", ".py", ".c", ".cpp", ".gradle", ".kts")
            .any { fileName.endsWith(it, ignoreCase = true) }

        val lines = content.lines()
        val stack = ArrayDeque<Pair<Char, Int>>() // opening bracket to 1-based line

        lines.forEachIndexed { idx, line ->
            val lineNum = idx + 1

            markerRegex.find(line)?.let { m ->
                val tag = m.groupValues[1].uppercase()
                val note = m.groupValues[2].trim().ifBlank { "Action marker found" }.take(60)
                diagnostics.add(
                    CodeDiagnostic(
                        line = lineNum,
                        severity = if (tag == "FIXME" || tag == "BUG") DiagnosticSeverity.WARNING else DiagnosticSeverity.INFO,
                        message = "$tag: $note"
                    )
                )
            }

            if (line.length > 140) {
                diagnostics.add(
                    CodeDiagnostic(
                        line = lineNum,
                        severity = DiagnosticSeverity.INFO,
                        message = "Long line (${line.length} chars > 140)"
                    )
                )
            }

            if (isCode) {
                var inDouble = false
                var inSingle = false
                var escaped = false
                var i = 0
                while (i < line.length) {
                    val c = line[i]
                    val next = line.getOrNull(i + 1)
                    if (!inDouble && !inSingle && c == '/' && next == '/') break // line comment
                    if (escaped) {
                        escaped = false
                        i++
                        continue
                    }
                    if (c == '\\' && (inDouble || inSingle)) {
                        escaped = true
                        i++
                        continue
                    }
                    if (c == '"' && !inSingle) {
                        inDouble = !inDouble
                    } else if (c == '\'' && !inDouble && !fileName.endsWith(".md")) {
                        inSingle = !inSingle
                    } else if (!inDouble && !inSingle) {
                        when (c) {
                            '{', '(', '[' -> stack.addLast(c to lineNum)
                            '}', ')', ']' -> {
                                val expected = when (c) {
                                    '}' -> '{'
                                    ')' -> '('
                                    else -> '['
                                }
                                if (stack.isEmpty() || stack.last().first != expected) {
                                    diagnostics.add(
                                        CodeDiagnostic(
                                            line = lineNum,
                                            severity = DiagnosticSeverity.ERROR,
                                            message = "Unexpected closing '$c'"
                                        )
                                    )
                                } else {
                                    stack.removeLast()
                                }
                            }
                        }
                    }
                    i++
                }
            }
        }

        while (stack.isNotEmpty()) {
            val (open, lineNum) = stack.removeLast()
            diagnostics.add(
                CodeDiagnostic(
                    line = lineNum,
                    severity = DiagnosticSeverity.ERROR,
                    message = "Unclosed '$open' delimiter"
                )
            )
        }

        if (fileName.endsWith(".json", ignoreCase = true) && content.isNotBlank()) {
            runCatching {
                val trimmed = content.trim()
                if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
            }.onFailure { err ->
                diagnostics.add(
                    CodeDiagnostic(
                        line = 1,
                        severity = DiagnosticSeverity.ERROR,
                        message = "Invalid JSON: ${err.localizedMessage?.take(70) ?: "parse error"}"
                    )
                )
            }
        }

        return diagnostics.sortedWith(compareBy({ it.severity.ordinal }, { it.line }))
    }
}

enum class DiffLineType { SAME, ADDED, REMOVED }

data class DiffLine(
    val type: DiffLineType,
    val lineNumber: Int,
    val text: String
)

/**
 * Clean line-by-line diff preview + AI fenced code block extractor for atomic patch review.
 */
object ConzyxDiffEngine {
    private val codeFenceRegex = Regex("""```[a-zA-Z0-9_+-]*\n([\s\S]*?)```""")

    fun extractFirstCodeBlock(aiResponse: String): String? {
        val m = codeFenceRegex.find(aiResponse) ?: return null
        return m.groupValues[1].trimEnd('\r', '\n').takeIf { it.isNotBlank() }
    }

    fun computeDiff(before: String, after: String, maxLines: Int = 120): List<DiffLine> {
        val a = if (before.isEmpty()) emptyList() else before.lines()
        val b = if (after.isEmpty()) emptyList() else after.lines()
        val out = mutableListOf<DiffLine>()
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            if (out.size >= maxLines) break
            val oldLine = a.getOrNull(i)
            val newLine = b.getOrNull(i)
            when {
                oldLine == newLine && oldLine != null -> out.add(DiffLine(DiffLineType.SAME, i + 1, oldLine))
                oldLine != null && newLine == null -> out.add(DiffLine(DiffLineType.REMOVED, i + 1, oldLine))
                oldLine == null && newLine != null -> out.add(DiffLine(DiffLineType.ADDED, i + 1, newLine))
                oldLine != null && newLine != null -> {
                    out.add(DiffLine(DiffLineType.REMOVED, i + 1, oldLine))
                    if (out.size < maxLines) {
                        out.add(DiffLine(DiffLineType.ADDED, i + 1, newLine))
                    }
                }
            }
        }
        return out
    }
}

/**
 * Persistent 30-day rolling AI budget tracker (survives app restarts).
 */
class ConzyxBudgetStore(context: Context) {
    private val prefs = context.getSharedPreferences("conzyx_budget_prefs", Context.MODE_PRIVATE)
    private val windowMs = 30L * 24L * 60L * 60L * 1000L

    fun load(): BudgetSnapshot {
        val now = System.currentTimeMillis()
        val windowStart = prefs.getLong("window_start_ms", now)
        if (now - windowStart > windowMs) {
            prefs.edit()
                .putLong("window_start_ms", now)
                .putString("spent_usd", "0.0")
                .putInt("job_count", 0)
                .apply()
        } else if (!prefs.contains("window_start_ms")) {
            prefs.edit().putLong("window_start_ms", now).apply()
        }
        val cap = prefs.getString("cap_usd", "10.0")?.toDoubleOrNull() ?: 10.0
        val spent = prefs.getString("spent_usd", "0.0")?.toDoubleOrNull() ?: 0.0
        val jobs = prefs.getInt("job_count", 0)
        return BudgetSnapshot(monthlyCapUsd = cap, spentUsd = spent, jobCount = jobs)
    }

    fun setCap(capUsd: Double): BudgetSnapshot {
        val clamped = capUsd.coerceIn(0.5, 500.0)
        prefs.edit().putString("cap_usd", clamped.toString()).apply()
        return load()
    }

    fun recordJob(costUsd: Double): BudgetSnapshot {
        val current = load()
        val nextSpent = current.spentUsd + costUsd.coerceAtLeast(0.0)
        val nextJobs = current.jobCount + 1
        prefs.edit()
            .putString("spent_usd", nextSpent.toString())
            .putInt("job_count", nextJobs)
            .apply()
        return load()
    }

    fun resetCycle(): BudgetSnapshot {
        prefs.edit()
            .putLong("window_start_ms", System.currentTimeMillis())
            .putString("spent_usd", "0.0")
            .putInt("job_count", 0)
            .apply()
        return load()
    }
}

data class GitHubRepoOverview(
    val fullName: String,
    val description: String,
    val stars: Int,
    val forks: Int,
    val openIssues: Int,
    val defaultBranch: String,
    val htmlUrl: String
)

data class GitHubBranchInfo(
    val name: String,
    val shaShort: String,
    val protected: Boolean
)

data class GitHubIssueInfo(
    val number: Int,
    val title: String,
    val state: String,
    val author: String,
    val isPullRequest: Boolean,
    val htmlUrl: String
)

/**
 * Extended live GitHub REST API client supporting public inspection + authenticated workflow dispatch
 * using an encrypted user-supplied PAT from SecureKeyVault.
 */
object GitHubExtendedClient {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun buildRequest(url: String, token: String?): Request.Builder {
        val b = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Ironman-Conzyx-Android")
        if (!token.isNullOrBlank()) {
            b.header("Authorization", "Bearer ${token.trim()}")
        }
        return b
    }

    suspend fun fetchRepoOverview(repoInput: String, token: String? = null): OperationResult<GitHubRepoOverview> =
        withContext(Dispatchers.IO) {
            val slug = GitHubWorkflowClient.normalizeRepoSlug(repoInput)
            if (slug.isBlank()) return@withContext OperationResult.Failure("Enter owner/repo")
            runCatching {
                http.newCall(buildRequest("https://api.github.com/repos/$slug", token).build()).execute().use { res ->
                    if (!res.isSuccessful) {
                        return@withContext OperationResult.Failure("Repo HTTP ${res.code} for $slug")
                    }
                    val o = JSONObject(res.body?.string().orEmpty())
                    OperationResult.Success(
                        GitHubRepoOverview(
                            fullName = o.optString("full_name", slug),
                            description = o.optString("description", "").ifBlank { "No description" },
                            stars = o.optInt("stargazers_count"),
                            forks = o.optInt("forks_count"),
                            openIssues = o.optInt("open_issues_count"),
                            defaultBranch = o.optString("default_branch", "main"),
                            htmlUrl = o.optString("html_url", "https://github.com/$slug")
                        ),
                        "Loaded overview for $slug"
                    )
                }
            }.getOrElse { OperationResult.Failure("GitHub overview failed: ${it.localizedMessage}") }
        }

    suspend fun fetchBranches(repoInput: String, token: String? = null): OperationResult<List<GitHubBranchInfo>> =
        withContext(Dispatchers.IO) {
            val slug = GitHubWorkflowClient.normalizeRepoSlug(repoInput)
            if (slug.isBlank()) return@withContext OperationResult.Failure("Enter owner/repo")
            runCatching {
                http.newCall(buildRequest("https://api.github.com/repos/$slug/branches?per_page=10", token).build())
                    .execute().use { res ->
                        if (!res.isSuccessful) {
                            return@withContext OperationResult.Failure("Branches HTTP ${res.code}")
                        }
                        val arr = JSONArray(res.body?.string().orEmpty())
                        val list = buildList {
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                add(
                                    GitHubBranchInfo(
                                        name = obj.optString("name"),
                                        shaShort = obj.optJSONObject("commit")?.optString("sha")?.take(7).orEmpty(),
                                        protected = obj.optBoolean("protected", false)
                                    )
                                )
                            }
                        }
                        OperationResult.Success(list, "Loaded ${list.size} branch(es)")
                    }
            }.getOrElse { OperationResult.Failure("Branches fetch failed: ${it.localizedMessage}") }
        }

    suspend fun fetchIssuesAndPrs(repoInput: String, token: String? = null): OperationResult<List<GitHubIssueInfo>> =
        withContext(Dispatchers.IO) {
            val slug = GitHubWorkflowClient.normalizeRepoSlug(repoInput)
            if (slug.isBlank()) return@withContext OperationResult.Failure("Enter owner/repo")
            runCatching {
                http.newCall(
                    buildRequest("https://api.github.com/repos/$slug/issues?state=open&per_page=12", token).build()
                ).execute().use { res ->
                    if (!res.isSuccessful) {
                        return@withContext OperationResult.Failure("Issues HTTP ${res.code}")
                    }
                    val arr = JSONArray(res.body?.string().orEmpty())
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            add(
                                GitHubIssueInfo(
                                    number = obj.optInt("number"),
                                    title = obj.optString("title", "Untitled"),
                                    state = obj.optString("state", "open"),
                                    author = obj.optJSONObject("user")?.optString("login", "unknown").orEmpty(),
                                    isPullRequest = obj.has("pull_request"),
                                    htmlUrl = obj.optString("html_url", "https://github.com/$slug/issues")
                                )
                            )
                        }
                    }
                    OperationResult.Success(list, "Loaded ${list.size} open issue(s)/PR(s)")
                }
            }.getOrElse { OperationResult.Failure("Issues fetch failed: ${it.localizedMessage}") }
        }

    suspend fun triggerWorkflowDispatch(
        repoInput: String,
        workflowFile: String,
        refBranch: String,
        token: String
    ): OperationResult<String> = withContext(Dispatchers.IO) {
        val slug = GitHubWorkflowClient.normalizeRepoSlug(repoInput)
        if (slug.isBlank()) return@withContext OperationResult.Failure("Enter valid owner/repo")
        if (token.isBlank()) {
            return@withContext OperationResult.Failure("Save a GitHub Personal Access Token (actions:write) in Keystore first")
        }
        val wf = workflowFile.trim().ifBlank { "ci.yml" }
        val branch = refBranch.trim().ifBlank { "main" }
        runCatching {
            val payload = JSONObject().put("ref", branch).toString()
            val req = buildRequest("https://api.github.com/repos/$slug/actions/workflows/$wf/dispatches", token)
                .post(payload.toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { res ->
                if (res.code == 204 || res.isSuccessful) {
                    OperationResult.Success("Dispatched $wf on $branch", "Workflow dispatched ($wf on $branch)")
                } else {
                    val body = res.body?.string().orEmpty().take(120)
                    OperationResult.Failure("Dispatch HTTP ${res.code}: $body")
                }
            }
        }.getOrElse { OperationResult.Failure("Dispatch error: ${it.localizedMessage}") }
    }
}
