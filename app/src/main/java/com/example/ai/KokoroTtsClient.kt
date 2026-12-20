package com.example.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class KokoroPlaybackState(val label: String) {
    IDLE("IDLE"),
    CONNECTING("CONNECTING"),
    STREAMING("STREAMING"),
    PLAYING("PLAYING"),
    FALLBACK("FALLBACK"),
    ERROR("ERROR")
}

data class KokoroVoice(
    val id: String,
    val label: String,
    val region: String, // "US", "UK", "Hindi", "Other"
    val gender: String  // "Female", "Male", "Neutral"
)

data class KokoroTelemetry(
    val state: KokoroPlaybackState = KokoroPlaybackState.IDLE,
    val ttfbMs: Long = 0L,
    val bytesReceived: Long = 0L,
    val cacheCount: Int = 0,
    val cacheSizeKb: Long = 0L,
    val activeVoice: String = "af_bella",
    val lastMessage: String = "Ready"
)

data class KokoroResult(
    val success: Boolean,
    val message: String,
    val cachedFile: File? = null
)

/**
 * Pure helper utilities for Kokoro Open TTS voice discovery, cache keying, and PCM frame alignment.
 * Separated so they can be unit-tested cleanly on the JVM.
 */
object KokoroProtocol {
    const val STREAM_SAMPLE_RATE_HZ = 24000

    val curatedVoices = listOf(
        KokoroVoice("af_bella", "Bella", "US", "Female"),
        KokoroVoice("af_sarah", "Sarah", "US", "Female"),
        KokoroVoice("af_nicole", "Nicole", "US", "Female"),
        KokoroVoice("am_adam", "Adam", "US", "Male"),
        KokoroVoice("am_michael", "Michael", "US", "Male"),
        KokoroVoice("bf_emma", "Emma (Jarvis)", "UK", "Female"),
        KokoroVoice("bm_george", "George (Classic)", "UK", "Male"),
        KokoroVoice("hf_alpha", "Alpha", "Hindi", "Female"),
        KokoroVoice("hm_omega", "Omega", "Hindi", "Male")
    )

    fun cacheKey(text: String, voice: String, speed: Float, format: String): String {
        val normalizedSpeed = "%.2f".format(java.util.Locale.US, speed.coerceIn(0.5f, 2.0f))
        return MessageDigest.getInstance("SHA-256")
            .digest("$voice|$normalizedSpeed|$format|$text".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
    }

    /**
     * Parses OpenAI/Kokoro-FastAPI `/v1/audio/voices` responses in either:
     * - `{"voices": ["af_bella", ...]}`
     * - `{"voices": [{"id":"af_bella","name":"Bella"}]}`
     * - `["af_bella", ...]`
     */
    fun parseVoicesJson(raw: String): List<KokoroVoice> {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return emptyList()
        val items = runCatching {
            if (trimmed.startsWith("[")) JSONArray(trimmed)
            else JSONObject(trimmed).optJSONArray("voices") ?: JSONObject(trimmed).optJSONArray("data")
        }.getOrNull() ?: return emptyList()

        return buildList {
            for (i in 0 until items.length()) {
                val elem = items.opt(i)
                val id = when (elem) {
                    is String -> elem.trim()
                    is JSONObject -> elem.optString("id").ifBlank { elem.optString("name") }.trim()
                    else -> ""
                }
                if (id.isBlank()) continue
                val displayName = when {
                    elem is JSONObject && elem.optString("name").isNotBlank() -> elem.optString("name")
                    id.contains("_") -> id.substringAfter("_").replaceFirstChar { it.uppercase() }
                    else -> id
                }
                val region = when {
                    id.startsWith("af_") || id.startsWith("am_") -> "US"
                    id.startsWith("bf_") || id.startsWith("bm_") -> "UK"
                    id.startsWith("hf_") || id.startsWith("hm_") -> "Hindi"
                    else -> "Other"
                }
                val gender = when {
                    id.length >= 2 && id[1] == 'f' -> "Female"
                    id.length >= 2 && id[1] == 'm' -> "Male"
                    else -> "Neutral"
                }
                add(KokoroVoice(id, displayName, region, gender))
            }
        }
    }

    /**
     * Ensures 16-bit PCM frames stay even-byte aligned across arbitrary HTTP stream chunk sizes.
     */
    fun evenByteCount(availableBytes: Int): Int = availableBytes and 1.inv()
}

/**
 * Production Kokoro Open TTS client supporting:
 * - True real-time HTTP PCM streaming playback via Android AudioTrack (24kHz mono 16-bit)
 * - SHA-256 disk-cached playback via MediaPlayer for MP3 / WAV / OPUS
 * - Live voice discovery via GET /v1/audio/voices
 * - Clean interruption and live telemetry updates
 */
class KokoroTtsClient(private val context: Context) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val cacheDir = File(context.cacheDir, "kokoro_tts").apply { mkdirs() }
    private var mediaPlayer: MediaPlayer? = null
    private var audioTrack: AudioTrack? = null
    private var activeCall: Call? = null
    private val cancelledFlag = AtomicBoolean(false)

    private val _telemetry = MutableStateFlow(refreshCacheStats(KokoroTelemetry()))
    val telemetry: StateFlow<KokoroTelemetry> = _telemetry.asStateFlow()

    private val _voices = MutableStateFlow(KokoroProtocol.curatedVoices)
    val voices: StateFlow<List<KokoroVoice>> = _voices.asStateFlow()

    private fun refreshCacheStats(base: KokoroTelemetry): KokoroTelemetry {
        val files = cacheDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val kb = files.sumOf { it.length() } / 1024L
        return base.copy(cacheCount = files.size, cacheSizeKb = kb)
    }

    private fun cacheFileFor(text: String, voice: String, speed: Float, format: String): File {
        return File(cacheDir, "${KokoroProtocol.cacheKey(text, voice, speed, format)}.$format")
    }

    /**
     * Streams raw 24kHz 16-bit mono PCM audio chunks directly into an Android AudioTrack
     * as bytes arrive from the Kokoro server for minimal time-to-first-audio.
     */
    suspend fun streamPcmAndPlay(
        baseUrl: String,
        text: String,
        voice: String,
        speed: Float,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ): KokoroResult = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) {
            val msg = "Kokoro server URL is empty"
            _telemetry.update { it.copy(state = KokoroPlaybackState.ERROR, lastMessage = msg) }
            onError(msg)
            return@withContext KokoroResult(false, msg)
        }

        stop()
        cancelledFlag.set(false)
        val startMs = System.currentTimeMillis()
        _telemetry.update {
            refreshCacheStats(
                it.copy(
                    state = KokoroPlaybackState.CONNECTING,
                    ttfbMs = 0L,
                    bytesReceived = 0L,
                    activeVoice = voice,
                    lastMessage = "Connecting to Kokoro stream..."
                )
            )
        }

        try {
            val payload = JSONObject().apply {
                put("model", "kokoro")
                put("input", text.take(1800))
                put("voice", voice)
                put("response_format", "pcm")
                put("speed", speed.coerceIn(0.5f, 2.0f).toDouble())
                put("stream", true)
            }
            val request = Request.Builder()
                .url("$cleanBase/v1/audio/speech")
                .post(payload.toString().toRequestBody(jsonType))
                .build()

            val call = client.newCall(request)
            activeCall = call

            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = "Kokoro stream HTTP ${response.code}"
                    _telemetry.update { it.copy(state = KokoroPlaybackState.FALLBACK, lastMessage = msg) }
                    onError(msg)
                    return@withContext KokoroResult(false, msg)
                }

                val stream = response.body?.byteStream()
                    ?: run {
                        val msg = "Kokoro stream returned empty body"
                        _telemetry.update { it.copy(state = KokoroPlaybackState.FALLBACK, lastMessage = msg) }
                        onError(msg)
                        return@withContext KokoroResult(false, msg)
                    }

                val minBuf = AudioTrack.getMinBufferSize(
                    KokoroProtocol.STREAM_SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(8192)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(KokoroProtocol.STREAM_SAMPLE_RATE_HZ)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack = track
                track.play()

                val buffer = ByteArray(4096)
                var carryByte: Byte? = null
                var totalBytes = 0L
                var ttfb = 0L

                while (!cancelledFlag.get()) {
                    currentCoroutineContext().ensureActive()
                    val read = stream.read(buffer)
                    if (read <= 0) break

                    if (ttfb == 0L) {
                        ttfb = System.currentTimeMillis() - startMs
                        _telemetry.update {
                            it.copy(
                                state = KokoroPlaybackState.STREAMING,
                                ttfbMs = ttfb,
                                lastMessage = "Streaming PCM ($voice, ${speed}x)"
                            )
                        }
                    }

                    // Stitch leftover odd byte from prior read to preserve 16-bit sample alignment
                    val combined = if (carryByte != null) {
                        ByteArray(read + 1).also {
                            it[0] = carryByte!!
                            System.arraycopy(buffer, 0, it, 1, read)
                        }
                    } else {
                        buffer.copyOf(read)
                    }

                    val evenLen = KokoroProtocol.evenByteCount(combined.size)
                    carryByte = if (evenLen < combined.size) combined[evenLen] else null

                    if (evenLen > 0 && !cancelledFlag.get()) {
                        track.write(combined, 0, evenLen)
                        totalBytes += evenLen
                        _telemetry.update { it.copy(bytesReceived = totalBytes) }
                    }
                }

                runCatching {
                    track.stop()
                    track.release()
                }
                audioTrack = null
                activeCall = null

                if (cancelledFlag.get()) {
                    _telemetry.update { it.copy(state = KokoroPlaybackState.IDLE, lastMessage = "Interrupted") }
                    return@withContext KokoroResult(true, "Interrupted")
                }

                _telemetry.update {
                    it.copy(
                        state = KokoroPlaybackState.IDLE,
                        ttfbMs = ttfb,
                        bytesReceived = totalBytes,
                        lastMessage = "Streamed ${totalBytes / 1024} KB (TTFB ${ttfb}ms)"
                    )
                }
                withContext(Dispatchers.Main) { onComplete() }
                KokoroResult(true, "Streamed via Kokoro ($voice, ${ttfb}ms TTFB)")
            }
        } catch (e: CancellationException) {
            stop()
            throw e
        } catch (e: Exception) {
            stop()
            if (cancelledFlag.get()) {
                return@withContext KokoroResult(true, "Stopped")
            }
            Log.e("KokoroTtsClient", "Streaming error", e)
            val msg = e.localizedMessage ?: "Kokoro server unreachable"
            _telemetry.update { it.copy(state = KokoroPlaybackState.FALLBACK, lastMessage = msg) }
            onError(msg)
            KokoroResult(false, msg)
        }
    }

    /**
     * Disk-cached playback for MP3, WAV, or OPUS audio formats via MediaPlayer.
     */
    suspend fun synthesizeAndPlay(
        baseUrl: String,
        text: String,
        voice: String,
        speed: Float,
        format: String,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ): KokoroResult = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) {
            val msg = "Kokoro server URL is empty"
            _telemetry.update { it.copy(state = KokoroPlaybackState.ERROR, lastMessage = msg) }
            onError(msg)
            return@withContext KokoroResult(false, msg)
        }
        stop()
        cancelledFlag.set(false)
        val startMs = System.currentTimeMillis()
        _telemetry.update {
            refreshCacheStats(
                it.copy(
                    state = KokoroPlaybackState.CONNECTING,
                    activeVoice = voice,
                    lastMessage = "Fetching $format audio..."
                )
            )
        }

        try {
            val targetFile = cacheFileFor(text, voice, speed, format)
            val wasCached = targetFile.exists() && targetFile.length() > 0L
            if (!wasCached) {
                val payload = JSONObject().apply {
                    put("model", "kokoro")
                    put("input", text.take(1800))
                    put("voice", voice)
                    put("response_format", format)
                    put("speed", speed.coerceIn(0.5f, 2.0f).toDouble())
                }
                val request = Request.Builder()
                    .url("$cleanBase/v1/audio/speech")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                val call = client.newCall(request)
                activeCall = call
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val err = "Kokoro HTTP ${response.code}"
                        _telemetry.update { it.copy(state = KokoroPlaybackState.FALLBACK, lastMessage = err) }
                        onError(err)
                        return@withContext KokoroResult(false, err)
                    }
                    val bytes = response.body?.bytes()
                    if (bytes == null || bytes.isEmpty()) {
                        val err = "Kokoro returned empty audio"
                        _telemetry.update { it.copy(state = KokoroPlaybackState.FALLBACK, lastMessage = err) }
                        onError(err)
                        return@withContext KokoroResult(false, err)
                    }
                    targetFile.writeBytes(bytes)
                }
                activeCall = null
            }

            val elapsed = System.currentTimeMillis() - startMs
            _telemetry.update {
                refreshCacheStats(
                    it.copy(
                        state = KokoroPlaybackState.PLAYING,
                        ttfbMs = if (wasCached) 0L else elapsed,
                        bytesReceived = targetFile.length(),
                        lastMessage = if (wasCached) "Playing cached ($voice)" else "Playing $format (${targetFile.length() / 1024} KB)"
                    )
                )
            }

            withContext(Dispatchers.Main) {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .build()
                    )
                    setDataSource(targetFile.absolutePath)
                    setOnCompletionListener {
                        it.release()
                        mediaPlayer = null
                        _telemetry.update { t -> t.copy(state = KokoroPlaybackState.IDLE) }
                        onComplete()
                    }
                    setOnErrorListener { mp, _, _ ->
                        mp.release()
                        mediaPlayer = null
                        _telemetry.update { t -> t.copy(state = KokoroPlaybackState.ERROR, lastMessage = "Playback failed") }
                        onError("Playback failed")
                        true
                    }
                    prepare()
                    start()
                }
            }
            KokoroResult(true, "Playing via Kokoro ($voice)", targetFile)
        } catch (e: Exception) {
            stop()
            Log.e("KokoroTtsClient", "Kokoro TTS error", e)
            val msg = e.localizedMessage ?: "Kokoro server unreachable"
            _telemetry.update { it.copy(state = KokoroPlaybackState.FALLBACK, lastMessage = msg) }
            onError(msg)
            KokoroResult(false, msg)
        }
    }

    /**
     * Queries GET /v1/audio/voices to test latency and populate live server voices.
     */
    suspend fun testAndSyncVoices(baseUrl: String): KokoroResult = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("$cleanBase/v1/audio/voices")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val ms = System.currentTimeMillis() - start
                if (res.isSuccessful) {
                    val body = res.body?.string().orEmpty()
                    val parsed = KokoroProtocol.parseVoicesJson(body)
                    if (parsed.isNotEmpty()) {
                        _voices.value = parsed
                    }
                    val summary = "Online (${ms}ms) • ${if (parsed.isNotEmpty()) "${parsed.size} live voices" else "preset voices"}"
                    _telemetry.update { refreshCacheStats(it.copy(state = KokoroPlaybackState.IDLE, ttfbMs = ms, lastMessage = summary)) }
                    KokoroResult(true, summary)
                } else {
                    val msg = "Server responded HTTP ${res.code}"
                    _telemetry.update { it.copy(state = KokoroPlaybackState.ERROR, lastMessage = msg) }
                    KokoroResult(false, msg)
                }
            }
        } catch (e: Exception) {
            val msg = "Unreachable: ${e.message?.take(60) ?: "connection error"}"
            _telemetry.update { it.copy(state = KokoroPlaybackState.ERROR, lastMessage = msg) }
            KokoroResult(false, msg)
        }
    }

    suspend fun testServer(baseUrl: String): KokoroResult = testAndSyncVoices(baseUrl)

    fun clearCache(): Int {
        val files = cacheDir.listFiles() ?: return 0
        var count = 0
        files.forEach { if (it.delete()) count++ }
        _telemetry.update { refreshCacheStats(it.copy(lastMessage = "Cleared $count cached file(s)")) }
        return count
    }

    fun stop() {
        cancelledFlag.set(true)
        runCatching { activeCall?.cancel() }
        activeCall = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _telemetry.update {
            if (it.state == KokoroPlaybackState.STREAMING || it.state == KokoroPlaybackState.PLAYING || it.state == KokoroPlaybackState.CONNECTING) {
                it.copy(state = KokoroPlaybackState.IDLE)
            } else it
        }
    }
}
