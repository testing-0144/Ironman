package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.ironmanDataStore by preferencesDataStore(name = "ironman_prefs")

data class IronmanPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: VoiceLanguage = VoiceLanguage.ENGLISH,
    val ttsEngine: TtsEngine = TtsEngine.ANDROID_TTS,
    val kokoroBaseUrl: String = "http://10.0.2.2:8880",
    val kokoroVoice: String = "af_bella",
    val kokoroFormat: String = "pcm",
    val kokoroStreamingEnabled: Boolean = true,
    val speechSpeed: Float = 1.0f,
    val autoSpeakReplies: Boolean = true,
    val continuousMode: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val memoryEnabled: Boolean = true,
    val confirmSensitiveActions: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val antigravityUrl: String = "https://antigravity.google",
    val githubUrl: String = "https://github.com",
    val dynamicColorEnabled: Boolean = false,
    val cloudAutoSyncEnabled: Boolean = false,
    val syncDeviceId: String = "",
    val lastCloudSyncAtMs: Long = 0L
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("voice_language")
        val TTS_ENGINE = stringPreferencesKey("tts_engine")
        val KOKORO_URL = stringPreferencesKey("kokoro_url")
        val KOKORO_VOICE = stringPreferencesKey("kokoro_voice")
        val KOKORO_FORMAT = stringPreferencesKey("kokoro_format")
        val KOKORO_STREAMING = booleanPreferencesKey("kokoro_streaming")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val CONTINUOUS = booleanPreferencesKey("continuous_mode")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val CONFIRM_SENSITIVE = booleanPreferencesKey("confirm_sensitive")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val ANTIGRAVITY_URL = stringPreferencesKey("antigravity_url")
        val GITHUB_URL = stringPreferencesKey("github_url")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val CLOUD_AUTO_SYNC = booleanPreferencesKey("cloud_auto_sync_enabled")
        val SYNC_DEVICE_ID = stringPreferencesKey("sync_device_id")
        val LAST_CLOUD_SYNC_AT = longPreferencesKey("last_cloud_sync_at_ms")
    }

    val preferences: Flow<IronmanPreferences> = context.ironmanDataStore.data.map { p ->
        IronmanPreferences(
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: "") }.getOrDefault(ThemeMode.DARK),
            language = runCatching { VoiceLanguage.valueOf(p[Keys.LANGUAGE] ?: "") }.getOrDefault(VoiceLanguage.ENGLISH),
            ttsEngine = runCatching { TtsEngine.valueOf(p[Keys.TTS_ENGINE] ?: "") }.getOrDefault(TtsEngine.ANDROID_TTS),
            kokoroBaseUrl = p[Keys.KOKORO_URL] ?: "http://10.0.2.2:8880",
            kokoroVoice = p[Keys.KOKORO_VOICE] ?: "af_bella",
            kokoroFormat = p[Keys.KOKORO_FORMAT] ?: "pcm",
            kokoroStreamingEnabled = p[Keys.KOKORO_STREAMING] ?: true,
            speechSpeed = p[Keys.SPEECH_SPEED] ?: 1.0f,
            autoSpeakReplies = p[Keys.AUTO_SPEAK] ?: true,
            continuousMode = p[Keys.CONTINUOUS] ?: false,
            wakeWordEnabled = p[Keys.WAKE_WORD] ?: false,
            memoryEnabled = p[Keys.MEMORY_ENABLED] ?: true,
            confirmSensitiveActions = p[Keys.CONFIRM_SENSITIVE] ?: true,
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            antigravityUrl = p[Keys.ANTIGRAVITY_URL]?.takeIf { it.isNotBlank() } ?: "https://antigravity.google",
            githubUrl = p[Keys.GITHUB_URL]?.takeIf { it.isNotBlank() } ?: "https://github.com",
            dynamicColorEnabled = p[Keys.DYNAMIC_COLOR] ?: false,
            cloudAutoSyncEnabled = p[Keys.CLOUD_AUTO_SYNC] ?: false,
            syncDeviceId = p[Keys.SYNC_DEVICE_ID] ?: "",
            lastCloudSyncAtMs = p[Keys.LAST_CLOUD_SYNC_AT] ?: 0L
        )
    }

    suspend fun updateTheme(mode: ThemeMode) {
        context.ironmanDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateLanguage(language: VoiceLanguage) {
        context.ironmanDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun updateTtsEngine(engine: TtsEngine) {
        context.ironmanDataStore.edit { it[Keys.TTS_ENGINE] = engine.name }
    }

    suspend fun updateKokoroConfig(
        baseUrl: String,
        voice: String,
        format: String,
        speed: Float,
        streamingEnabled: Boolean = true
    ) {
        context.ironmanDataStore.edit {
            it[Keys.KOKORO_URL] = baseUrl.trim().trimEnd('/')
            it[Keys.KOKORO_VOICE] = voice.trim().ifBlank { "af_bella" }
            it[Keys.KOKORO_FORMAT] = format.trim().ifBlank { "pcm" }
            it[Keys.KOKORO_STREAMING] = streamingEnabled
            it[Keys.SPEECH_SPEED] = speed.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.ironmanDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setContinuousMode(enabled: Boolean) {
        context.ironmanDataStore.edit { it[Keys.CONTINUOUS] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.ironmanDataStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setMemoryEnabled(enabled: Boolean) {
        context.ironmanDataStore.edit { it[Keys.MEMORY_ENABLED] = enabled }
    }

    suspend fun setConfirmSensitive(enabled: Boolean) {
        context.ironmanDataStore.edit { it[Keys.CONFIRM_SENSITIVE] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.ironmanDataStore.edit { it[Keys.HAPTICS] = enabled }
    }

    suspend fun updateQuickLinks(antigravityUrl: String, githubUrl: String) {
        context.ironmanDataStore.edit {
            it[Keys.ANTIGRAVITY_URL] = antigravityUrl.trim().ifBlank { "https://antigravity.google" }
            it[Keys.GITHUB_URL] = githubUrl.trim().ifBlank { "https://github.com" }
        }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.ironmanDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setCloudAutoSyncEnabled(enabled: Boolean) {
        context.ironmanDataStore.edit { it[Keys.CLOUD_AUTO_SYNC] = enabled }
    }

    suspend fun recordCloudSyncTimestamp(timestampMs: Long = System.currentTimeMillis()) {
        context.ironmanDataStore.edit { it[Keys.LAST_CLOUD_SYNC_AT] = timestampMs }
    }

    suspend fun getOrCreateSyncDeviceId(): String {
        var resolved = ""
        context.ironmanDataStore.edit { prefs ->
            val existing = prefs[Keys.SYNC_DEVICE_ID].orEmpty()
            if (existing.isNotBlank()) {
                resolved = existing
            } else {
                resolved = "android_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                prefs[Keys.SYNC_DEVICE_ID] = resolved
            }
        }
        return resolved
    }
}
