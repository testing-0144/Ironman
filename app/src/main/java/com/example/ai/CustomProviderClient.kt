package com.example.ai

import android.content.Context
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
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class ProviderTestResult(
    val success: Boolean,
    val message: String,
    val latencyMs: Long
)

/**
 * Supports OpenAI, Anthropic, Gemini API (OpenAI-compat), OpenRouter, Ollama, and custom
 * OpenAI-compatible endpoints. Secrets are decrypted in-memory only and never logged.
 */
class CustomProviderClient(private val context: Context) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildClient(timeoutSeconds: Int): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(timeoutSeconds.coerceIn(5, 120).toLong(), TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds.coerceIn(10, 180).toLong(), TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds.coerceIn(5, 60).toLong(), TimeUnit.SECONDS)
            .build()

    private fun resolveUrl(provider: AiProviderEntity): String {
        val base = provider.baseUrl.trim().trimEnd('/')
        val path = provider.endpointPath.trim().let {
            if (it.isBlank()) {
                if (provider.providerType == ProviderType.ANTHROPIC.name) "/messages" else "/chat/completions"
            } else if (it.startsWith("/")) it else "/$it"
        }
        return "$base$path"
    }

    private fun applyAuthAndHeaders(builder: Request.Builder, provider: AiProviderEntity) {
        val secret = if (provider.secretAlias.isNotBlank()) {
            SecureKeyVault.getSecret(context, provider.secretAlias)
        } else ""

        when (provider.authType) {
            AuthType.BEARER.name -> {
                if (secret.isNotBlank()) builder.addHeader("Authorization", "Bearer $secret")
            }
            AuthType.X_API_KEY.name -> {
                if (secret.isNotBlank()) builder.addHeader("x-api-key", secret)
            }
            AuthType.CUSTOM_HEADER.name -> {
                if (secret.isNotBlank() && secret.contains(":")) {
                    val idx = secret.indexOf(':')
                    builder.addHeader(secret.substring(0, idx).trim(), secret.substring(idx + 1).trim())
                }
            }
            else -> Unit
        }

        if (provider.providerType == ProviderType.ANTHROPIC.name) {
            if (secret.isNotBlank()) builder.addHeader("x-api-key", secret)
            builder.addHeader("anthropic-version", "2023-06-01")
        }

        if (provider.customHeadersJson.isNotBlank()) {
            runCatching {
                val obj = JSONObject(provider.customHeadersJson)
                obj.keys().forEach { key ->
                    val value = obj.optString(key)
                    if (key.isNotBlank() && value.isNotBlank()) {
                        builder.addHeader(key, value)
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
        val url = resolveUrl(provider)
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
            .addHeader("Content-Type", "application/json")
        applyAuthAndHeaders(requestBuilder, provider)

        val client = buildClient(provider.timeoutSeconds)
        client.newCall(requestBuilder.build()).execute().use { response ->
            val code = response.code
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(240)
                throw IllegalStateException("${provider.name} HTTP $code: $errBody")
            }

            if (useStream) {
                val body = response.body ?: throw IllegalStateException("Empty streaming response body")
                val accumulated = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line.orEmpty().trim()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data == "[DONE]" || data.isBlank()) break
                        runCatching {
                            val obj = JSONObject(data)
                            val delta = obj.optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("delta")
                                ?.optString("content", "")
                                .orEmpty()
                            if (delta.isNotEmpty()) {
                                accumulated.append(delta)
                                onChunk(accumulated.toString())
                            }
                        }
                    }
                }
                if (accumulated.isBlank()) {
                    throw IllegalStateException("${provider.name} returned an empty stream.")
                }
                accumulated.toString()
            } else {
                val raw = response.body?.string().orEmpty()
                val obj = JSONObject(raw)
                val text = if (isAnthropic) {
                    obj.optJSONArray("content")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        .orEmpty()
                } else {
                    obj.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content", "")
                        .orEmpty()
                }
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
}
