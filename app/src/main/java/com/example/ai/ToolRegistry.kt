package com.example.ai

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class IronmanTool(
    val id: String,
    val name: String,
    val description: String,
    val category: String,
    val isEnabled: Boolean = true
)

data class ToolExecutionResult(
    val toolName: String,
    val success: Boolean,
    val output: String
)

/**
 * Modular tool plugin registry inspired by OpenSky (Saad) and MCP HTTP tool conventions.
 * Executes real local device utilities, safe math evaluation, and user-configured MCP endpoints.
 */
object ToolRegistry {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val builtInTools = listOf(
        IronmanTool(
            id = "tool_time",
            name = "Clock & Timezone",
            description = "Returns exact local date, time, day of week, and device timezone.",
            category = "System"
        ),
        IronmanTool(
            id = "tool_battery",
            name = "Device & Battery",
            description = "Reads real battery percentage, charging state, and Android OS version.",
            category = "System"
        ),
        IronmanTool(
            id = "tool_calc",
            name = "Safe Calculator",
            description = "Evaluates arithmetic expressions (+, -, *, /, parentheses) deterministically.",
            category = "Utility"
        ),
        IronmanTool(
            id = "tool_web_search",
            name = "Web Search URL",
            description = "Builds a safe HTTPS search query URL ready to launch in the browser.",
            category = "Browser"
        ),
        IronmanTool(
            id = "tool_mcp_http",
            name = "MCP HTTP Webhook",
            description = "Sends a JSON-RPC style POST payload to a user-provided MCP/tool server URL.",
            category = "MCP"
        )
    )

    fun getClockSnapshot(): ToolExecutionResult {
        val now = Date()
        val fmt = SimpleDateFormat("EEEE, dd MMM yyyy • HH:mm:ss", Locale.getDefault())
        val tz = TimeZone.getDefault().id
        return ToolExecutionResult(
            toolName = "Clock & Timezone",
            success = true,
            output = "${fmt.format(now)} ($tz)"
        )
    }

    fun getDeviceBatterySnapshot(context: Context): ToolExecutionResult {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val batteryText = if (pct >= 0) "$pct%${if (charging) " (charging)" else ""}" else "Unknown"
        return ToolExecutionResult(
            toolName = "Device & Battery",
            success = true,
            output = "Battery: $batteryText • Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) • ${Build.MODEL}"
        )
    }

    fun evaluateArithmetic(expression: String): ToolExecutionResult {
        val clean = expression.replace(" ", "")
        if (clean.isBlank()) {
            return ToolExecutionResult("Safe Calculator", false, "Expression is empty.")
        }
        return try {
            val value = SafeExpressionParser(clean).parse()
            val formatted = if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e15) {
                value.toLong().toString()
            } else {
                "%.6f".format(Locale.US, value).trimEnd('0').trimEnd('.')
            }
            ToolExecutionResult("Safe Calculator", true, "$expression = $formatted")
        } catch (e: Exception) {
            ToolExecutionResult("Safe Calculator", false, "Invalid expression: ${e.message}")
        }
    }

    fun buildSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return "https://www.google.com/search?q=$encoded"
    }

    suspend fun callMcpHttpTool(endpointUrl: String, jsonPayload: String): ToolExecutionResult =
        withContext(Dispatchers.IO) {
            val url = endpointUrl.trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                return@withContext ToolExecutionResult(
                    "MCP HTTP Webhook",
                    false,
                    "Endpoint must start with http:// or https://"
                )
            }
            try {
                val bodyText = jsonPayload.ifBlank {
                    """{"jsonrpc":"2.0","method":"tools/list","id":1}"""
                }
                val req = Request.Builder()
                    .url(url)
                    .post(bodyText.toRequestBody(jsonType))
                    .addHeader("Content-Type", "application/json")
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty().take(500)
                    ToolExecutionResult(
                        toolName = "MCP HTTP Webhook",
                        success = res.isSuccessful,
                        output = if (res.isSuccessful) {
                            "HTTP ${res.code}: ${raw.ifBlank { "(empty body)" }}"
                        } else {
                            "HTTP ${res.code}: ${raw.ifBlank { "Request failed" }}"
                        }
                    )
                }
            } catch (e: Exception) {
                ToolExecutionResult(
                    toolName = "MCP HTTP Webhook",
                    success = false,
                    output = "Unreachable: ${e.localizedMessage ?: "connection error"}"
                )
            }
        }
}

private class SafeExpressionParser(private val input: String) {
    private var pos = -1
    private var ch = 0

    private fun nextChar() {
        ch = if (++pos < input.length) input[pos].code else -1
    }

    private fun eat(charToEat: Int): Boolean {
        if (ch == charToEat) {
            nextChar()
            return true
        }
        return false
    }

    fun parse(): Double {
        nextChar()
        val x = parseExpression()
        if (pos < input.length) throw IllegalArgumentException("Unexpected '${ch.toChar()}'")
        return x
    }

    private fun parseExpression(): Double {
        var x = parseTerm()
        while (true) {
            x = when {
                eat('+'.code) -> x + parseTerm()
                eat('-'.code) -> x - parseTerm()
                else -> return x
            }
        }
    }

    private fun parseTerm(): Double {
        var x = parseFactor()
        while (true) {
            x = when {
                eat('*'.code) -> x * parseFactor()
                eat('/'.code) -> {
                    val divisor = parseFactor()
                    if (divisor == 0.0) throw ArithmeticException("Division by zero")
                    x / divisor
                }
                else -> return x
            }
        }
    }

    private fun parseFactor(): Double {
        if (eat('+'.code)) return parseFactor()
        if (eat('-'.code)) return -parseFactor()
        val startPos = pos
        val x: Double
        if (eat('('.code)) {
            x = parseExpression()
            if (!eat(')'.code)) throw IllegalArgumentException("Missing ')'")
        } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
            while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
            x = input.substring(startPos, pos).toDouble()
        } else {
            throw IllegalArgumentException("Unexpected token")
        }
        return x
    }
}
