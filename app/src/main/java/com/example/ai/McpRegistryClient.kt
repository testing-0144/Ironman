package com.example.ai

import android.content.Context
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

data class McpServerConfig(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val endpointUrl: String,
    val description: String = "",
    val secretAlias: String = "",
    val enabled: Boolean = true,
    val lastStatus: String = "Not checked",
    val lastCheckedMs: Long = 0L
)

data class McpToolDescriptor(
    val serverId: String,
    val serverName: String,
    val name: String,
    val description: String,
    val inputSchemaJson: String = "{}"
)

data class McpCallResult(
    val ok: Boolean,
    val serverName: String,
    val method: String,
    val statusCode: Int,
    val latencyMs: Long,
    val body: String
)

/**
 * Local-only persistence for user-configured HTTP MCP servers.
 * API tokens are stored exclusively in Android Keystore via SecureKeyVault (referenced by secretAlias).
 */
class McpServerStore(context: Context) {
    private val prefs = context.getSharedPreferences("ironman_mcp_registry", Context.MODE_PRIVATE)
    private val key = "servers_json"

    fun loadAll(): List<McpServerConfig> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("endpointUrl").trim()
                    if (url.isBlank()) continue
                    add(
                        McpServerConfig(
                            id = o.optString("id", UUID.randomUUID().toString().take(8)),
                            name = o.optString("name", "MCP Server"),
                            endpointUrl = url,
                            description = o.optString("description", ""),
                            secretAlias = o.optString("secretAlias", ""),
                            enabled = o.optBoolean("enabled", true),
                            lastStatus = o.optString("lastStatus", "Not checked"),
                            lastCheckedMs = o.optLong("lastCheckedMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAll(servers: List<McpServerConfig>) {
        val arr = JSONArray()
        servers.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("endpointUrl", s.endpointUrl)
                    .put("description", s.description)
                    .put("secretAlias", s.secretAlias)
                    .put("enabled", s.enabled)
                    .put("lastStatus", s.lastStatus)
                    .put("lastCheckedMs", s.lastCheckedMs)
            )
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }
}

/**
 * Real Model Context Protocol (MCP) JSON-RPC 2.0 over HTTP client.
 * Never fabricates mock tools or fake responses.
 */
object McpRegistryClient {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun normalizeEndpoint(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            else -> "https://$trimmed"
        }
        return withScheme.takeIf {
            val host = it.substringAfter("://").substringBefore('/').substringBefore(':')
            host.isNotBlank() && !host.contains(' ')
        }
    }

    fun buildListToolsPayload(id: Int = 1): String =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", "tools/list")
            .put("params", JSONObject())
            .toString()

    fun buildCallToolPayload(toolName: String, argumentsJson: String, id: Int = 2): String {
        val argsObj = runCatching {
            if (argumentsJson.isBlank()) JSONObject() else JSONObject(argumentsJson.trim())
        }.getOrElse { JSONObject() }
        return JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", "tools/call")
            .put(
                "params",
                JSONObject()
                    .put("name", toolName.trim())
                    .put("arguments", argsObj)
            )
            .toString()
    }

    fun parseToolsListResponse(server: McpServerConfig, rawBody: String): List<McpToolDescriptor> {
        val root = runCatching { JSONObject(rawBody) }.getOrNull() ?: return emptyList()
        val resultObj = root.optJSONObject("result")
        val toolsArray = resultObj?.optJSONArray("tools") ?: root.optJSONArray("tools") ?: return emptyList()
        return buildList {
            for (i in 0 until toolsArray.length()) {
                val obj = toolsArray.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isBlank()) continue
                add(
                    McpToolDescriptor(
                        serverId = server.id,
                        serverName = server.name,
                        name = name,
                        description = obj.optString("description", "MCP tool"),
                        inputSchemaJson = obj.optJSONObject("inputSchema")?.toString() ?: "{}"
                    )
                )
            }
        }
    }

    suspend fun listTools(
        server: McpServerConfig,
        bearerToken: String? = null
    ): Pair<McpCallResult, List<McpToolDescriptor>> = withContext(Dispatchers.IO) {
        val res = postJsonRpc(
            server = server,
            method = "tools/list",
            payload = buildListToolsPayload(),
            bearerToken = bearerToken
        )
        val tools = if (res.ok) parseToolsListResponse(server, res.body) else emptyList()
        res to tools
    }

    suspend fun callTool(
        server: McpServerConfig,
        toolName: String,
        argumentsJson: String,
        bearerToken: String? = null
    ): McpCallResult = withContext(Dispatchers.IO) {
        postJsonRpc(
            server = server,
            method = "tools/call($toolName)",
            payload = buildCallToolPayload(toolName, argumentsJson),
            bearerToken = bearerToken
        )
    }

    private fun postJsonRpc(
        server: McpServerConfig,
        method: String,
        payload: String,
        bearerToken: String?
    ): McpCallResult {
        val url = normalizeEndpoint(server.endpointUrl)
            ?: return McpCallResult(false, server.name, method, 0, 0, "Invalid MCP endpoint URL")
        val start = System.currentTimeMillis()
        return runCatching {
            val builder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("User-Agent", "Ironman-Android-MCP")
                .post(payload.toRequestBody(jsonType))
            if (!bearerToken.isNullOrBlank()) {
                builder.header("Authorization", "Bearer ${bearerToken.trim()}")
            }
            http.newCall(builder.build()).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
                val body = resp.body?.string().orEmpty().take(4000)
                McpCallResult(
                    ok = resp.isSuccessful,
                    serverName = server.name,
                    method = method,
                    statusCode = resp.code,
                    latencyMs = elapsed,
                    body = body.ifBlank { if (resp.isSuccessful) "OK (empty body)" else "HTTP ${resp.code}" }
                )
            }
        }.getOrElse { err ->
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
            McpCallResult(
                ok = false,
                serverName = server.name,
                method = method,
                statusCode = 0,
                latencyMs = elapsed,
                body = err.localizedMessage ?: "Connection failed"
            )
        }
    }
}
