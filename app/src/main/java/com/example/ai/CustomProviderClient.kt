package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.AiProviderEntity
import com.example.data.AuthType
import com.example.data.ProviderType
import com.example.security.SecureKeyVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class ProviderTestResult(
    val success: Boolean,
    val message: String,
    val latencyMs: Long
)

/**
 * Supports OpenAI, Anthropic, NVIDIA NIM, Gemini API (OpenAI-compat), OpenRouter, Groq, DeepSeek,
 * Ollama, and custom OpenAI-compatible endpoints. Secrets are decrypted in-memory only and never logged.
 */
class CustomProviderClient(private val context: Context) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildClient(timeoutSeconds: Int): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(timeoutSeconds.coerceIn(5, 120).toLong(), TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds.coerceIn(10, 180).toLong(), TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds.coerceIn(5, 60).toLong(), TimeUnit.SECONDS)
            .build()

    private fun applyAuthAndHeaders(builder: Request.Builder, provider: AiProviderEntity) {
        val secret = if (provider.secretAlias.isNotBlank()) {
            SecureKeyVault.getSecret(context, provider.secretAlias)
        } else ""

        when (provider.authType) {
            AuthType.BEARER.name -> {
                if (secret.isNotBlank()) builder.header("Authorization", "Bearer $secret")
            }
            AuthType.X_API_KEY.name -> {
                if (secret.isNotBlank()) builder.header("x-api-key", secret)
            }
            AuthType.CUSTOM_HEADER.name -> {
                if (secret.isNotBlank() && secret.contains(":")) {
                    val idx = secret.indexOf(':')
                    val headerName = secret.substring(0, idx).trim()
                    val headerVal = secret.substring(idx + 1).trim()
                    if (headerName.isNotBlank() && headerVal.isNotBlank()) {
                        builder.header(headerName, headerVal)
                    }
                }
            }
            else -> Unit
        }

        if (provider.providerType == ProviderType.ANTHROPIC.name) {
            if (secret.isNotBlank()) builder.header("x-api-key", secret)
            builder.header("anthropic-version", "2023-06-01")
        }

        if (provider.customHeadersJson.isNotBlank()) {
            runCatching {
                val obj = JSONObject(provider.customHeadersJson)
                obj.keys().forEach { key ->
                    val value = obj.optString(key)
                    if (key.isNotBlank() && value.isNotBlank()) {
                        builder.header(key, value)
                    }
                }
            }
        }
    }

    suspend fun chat(
        provider: AiProviderEntity,
        systemPrompt: String,
        historyPairs: List<Pair<String, String>>,
        userMessage: String,
        onChunk: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val url = resolveEndpointUrl(
            rawBaseUrl = provider.baseUrl,
            rawEndpointPath = provider.endpointPath,
            providerType = provider.providerType
        )
        val isAnthropic = provider.providerType == ProviderType.ANTHROPIC.name
        val useStream = provider.streamingEnabled && !isAnthropic

        val payload = if (isAnthropic) {
            JSONObject().apply {
                put("model", provider.modelId)
                put("max_tokens", provider.maxTokens)
                put("temperature", provider.temperature.toDouble())
                put("system", systemPrompt)
                put("messages", JSONArray().apply {
                    historyPairs.forEach { (role, text) ->
                        put(JSONObject().apply {
                            put("role", if (role == "assistant") "assistant" else "user")
                            put("content", text)
                        })
                    }
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", userMessage)
                    })
                })
            }
        } else {
            JSONObject().apply {
                put("model", provider.modelId)
                put("temperature", provider.temperature.toDouble())
                put("max_tokens", provider.maxTokens)
                put("stream", useStream)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    historyPairs.forEach { (role, text) ->
                        put(JSONObject().apply {
                            put("role", if (role == "assistant") "assistant" else "user")
                            put("content", text)
                        })
                    }
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", userMessage)
                    })
                })
            }
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .header("Accept", if (useStream) "text/event-stream, application/json" else "application/json")
            .header("User-Agent", "Ironman-Android/1.0")
        applyAuthAndHeaders(requestBuilder, provider)

        val client = buildClient(provider.timeoutSeconds)
        client.newCall(requestBuilder.build()).execute().use { response ->
            val code = response.code
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(240)
                val hint = if (code == 405) {
                    "Method Not Allowed at $url — verify Base URL (use https://integrate.api.nvidia.com/v1 for NVIDIA NIM) and Endpoint Path (/chat/completions)."
                } else {
                    errBody
                }
                throw IllegalStateException("${provider.name} HTTP $code: $hint")
            }

            val contentType = response.header("Content-Type").orEmpty().lowercase()
            val body = response.body ?: throw IllegalStateException("${provider.name} returned an empty response body.")

            if (useStream && !contentType.contains("application/json")) {
                val accumulated = StringBuilder()
                val rawFallback = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val rawLine = line.orEmpty()
                        if (rawFallback.length < 16_384) rawFallback.append(rawLine).append('\n')
                        val trimmed = rawLine.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data == "[DONE]" || data.isBlank()) break
                        runCatching {
                            val obj = JSONObject(data)
                            val deltaObj = obj.optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("delta")
                            val delta = deltaObj?.optString("content", "").orEmpty()
                            if (delta.isNotEmpty()) {
                                accumulated.append(delta)
                                onChunk(accumulated.toString())
                            }
                        }
                    }
                }
                if (accumulated.isBlank()) {
                    // Graceful fallback when a provider ignores stream=true and returns a single JSON body
                    val jsonReply = parseSingleResponseJson(rawFallback.toString(), isAnthropic)
                    if (jsonReply.isNotBlank()) {
                        onChunk(jsonReply)
                        return@use jsonReply
                    }
                    throw IllegalStateException("${provider.name} returned an empty stream.")
                }
                accumulated.toString()
            } else {
                val raw = body.string()
                val text = parseSingleResponseJson(raw, isAnthropic)
                if (text.isBlank()) throw IllegalStateException("${provider.name} returned an empty response.")
                onChunk(text)
                text
            }
        }
    }

    suspend fun testConnection(provider: AiProviderEntity): ProviderTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val reply = chat(
                provider = provider.copy(streamingEnabled = false, maxTokens = 64),
                systemPrompt = "Reply with only OK.",
                historyPairs = emptyList(),
                userMessage = "ping",
                onChunk = {}
            )
            val latency = System.currentTimeMillis() - start
            ProviderTestResult(
                success = reply.isNotBlank(),
                message = "Connected (${latency}ms)",
                latencyMs = latency
            )
        } catch (e: Exception) {
            Log.e("CustomProviderClient", "Test failed for ${provider.name}: ${e.javaClass.simpleName}")
            ProviderTestResult(
                success = false,
                message = e.message?.take(90) ?: "Connection failed",
                latencyMs = System.currentTimeMillis() - start
            )
        }
    }

    suspend fun analyzeImage(
        provider: AiProviderEntity,
        bitmap: Bitmap,
        instruction: String,
        onChunk: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val url = resolveEndpointUrl(
            rawBaseUrl = provider.baseUrl,
            rawEndpointPath = provider.endpointPath,
            providerType = provider.providerType
        )
        val scaled = scaleBitmapForVision(bitmap, maxDim = 1280)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        if (scaled !== bitmap) scaled.recycle()
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        val isAnthropic = provider.providerType == ProviderType.ANTHROPIC.name
        val payload = if (isAnthropic) {
            JSONObject().apply {
                put("model", provider.modelId)
                put("max_tokens", provider.maxTokens.coerceAtLeast(1024))
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "image")
                                put("source", JSONObject().apply {
                                    put("type", "base64")
                                    put("media_type", "image/jpeg")
                                    put("data", b64)
                                })
                            })
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", instruction)
                            })
                        })
                    })
                })
            }
        } else {
            JSONObject().apply {
                put("model", provider.modelId)
                put("temperature", provider.temperature.toDouble())
                put("max_tokens", provider.maxTokens.coerceAtLeast(1024))
                put("stream", false)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", instruction)
                            })
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$b64")
                                })
                            })
                        })
                    })
                })
            }
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("User-Agent", "Ironman-Android/1.0")
        applyAuthAndHeaders(requestBuilder, provider)

        val client = buildClient(provider.timeoutSeconds.coerceAtLeast(45))
        client.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(240)
                throw IllegalStateException("${provider.name} HTTP ${response.code}: $errBody")
            }
            val raw = response.body?.string().orEmpty()
            val text = parseSingleResponseJson(raw, isAnthropic)
            if (text.isBlank()) throw IllegalStateException("${provider.name} returned an empty vision response.")
            onChunk(text)
            text
        }
    }

    private fun scaleBitmapForVision(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    companion object {
        private val TERMINAL_ENDPOINT_SUFFIXES = listOf(
            "/chat/completions",
            "/completions",
            "/responses",
            "/messages",
            "/api/chat",
            "/generate"
        )

        fun resolveEndpointUrl(
            rawBaseUrl: String,
            rawEndpointPath: String,
            providerType: String
        ): String {
            var base = rawBaseUrl.trim().trimEnd('/')
            if (base.isBlank()) return ""

            if (!base.startsWith("http://", ignoreCase = true) &&
                !base.startsWith("https://", ignoreCase = true)
            ) {
                val isLocal = base.startsWith("localhost", ignoreCase = true) ||
                    base.startsWith("127.0.0.1") ||
                    base.startsWith("10.0.2.2")
                base = if (isLocal) "http://$base" else "https://$base"
            } else if (base.startsWith("http://", ignoreCase = true)) {
                val hostPart = base.removePrefix("http://").substringBefore('/').substringBefore(':')
                val isPrivateHost = hostPart.equals("localhost", ignoreCase = true) ||
                    hostPart == "127.0.0.1" ||
                    hostPart == "10.0.2.2" ||
                    hostPart.startsWith("192.168.") ||
                    hostPart.startsWith("10.") ||
                    hostPart.startsWith("172.")
                if (!isPrivateHost) {
                    base = "https://" + base.removePrefix("http://")
                }
            }

            // Fix bare NVIDIA NIM base domain missing /v1
            if (base.equals("https://integrate.api.nvidia.com", ignoreCase = true)) {
                base = "https://integrate.api.nvidia.com/v1"
            }

            // If user pasted the full endpoint URL in Base URL, don't append /chat/completions twice
            val lowerBase = base.lowercase()
            if (TERMINAL_ENDPOINT_SUFFIXES.any { lowerBase.endsWith(it) }) {
                return base
            }

            val defaultPath = if (providerType == ProviderType.ANTHROPIC.name) "/messages" else "/chat/completions"
            val path = rawEndpointPath.trim().let {
                when {
                    it.isBlank() -> defaultPath
                    it.startsWith("/") -> it
                    else -> "/$it"
                }
            }

            // Avoid duplicating /v1 if both base ends with /v1 and path starts with /v1/
            if (lowerBase.endsWith("/v1") && path.lowercase().startsWith("/v1/")) {
                return base + path.substring(3)
            }
            return "$base$path"
        }

        internal fun parseSingleResponseJson(raw: String, isAnthropic: Boolean): String {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{")) return ""
            return runCatching {
                val obj = JSONObject(trimmed)
                if (isAnthropic) {
                    obj.optJSONArray("content")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        .orEmpty()
                } else {
                    val choice = obj.optJSONArray("choices")?.optJSONObject(0)
                    val msg = choice?.optJSONObject("message")
                    msg?.optString("content", "")?.takeIf { it.isNotBlank() }
                        ?: choice?.optString("text", "").orEmpty()
                }
            }.getOrDefault("")
        }
    }
}
