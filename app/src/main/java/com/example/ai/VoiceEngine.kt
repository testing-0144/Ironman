package com.example.ai

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.TtsEngine
import com.example.data.VoiceLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private data class PendingTtsRequest(
    val text: String,
    val language: VoiceLanguage,
    val speed: Float
)

/**
 * Coordinates Android SpeechRecognizer (English/Hindi/Hinglish) with partial-result rescue,
 * Kokoro Open TTS remote streaming, main-thread safe Android Speech Engine fallback,
 * and continuous dialogue playback callbacks.
 */
class VoiceEngine(private val context: Context) : TextToSpeech.OnInitListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var speechRecognizer: SpeechRecognizer? = null
    private var androidTts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingTts: PendingTtsRequest? = null
    private var manualStopRequested = false

    val kokoroClient = KokoroTtsClient(context)

    var onPlaybackCompleted: (() -> Unit)? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    init {
        runCatching {
            androidTts = TextToSpeech(context.applicationContext, this)
        }.onFailure {
            Log.e("VoiceEngine", "Failed to create Android TTS", it)
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            androidTts?.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    scope.launch(Dispatchers.Main.immediate) {
                        _isSpeaking.value = false
                        if (!manualStopRequested) {
                            onPlaybackCompleted?.invoke()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    scope.launch(Dispatchers.Main.immediate) {
                        _isSpeaking.value = false
                    }
                }
            })
            pendingTts?.let { req ->
                pendingTts = null
                speakWithAndroidTts(req.text, req.language, req.speed)
            }
        }
    }

    fun startListening(
        language: VoiceLanguage,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit,
        onNeedsSystemVoiceFallback: (() -> Unit)? = null
    ) {
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            if (onNeedsSystemVoiceFallback != null) {
                onNeedsSystemVoiceFallback()
            } else {
                onError("Speech recognition service unavailable on this device.")
            }
            return
        }
        try {
            speechRecognizer?.destroy()
            _partialTranscript.value = ""
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _partialTranscript.value = ""
                        _statusMessage.value = "Listening (${language.label})..."
                    }

                    override fun onBeginningOfSpeech() = Unit

                    override fun onRmsChanged(rmsdB: Float) {
                        _amplitude.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _amplitude.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _amplitude.value = 0f
                        val rescuedPartial = _partialTranscript.value.trim()
                        if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                            rescuedPartial.isNotBlank()
                        ) {
                            _partialTranscript.value = ""
                            _statusMessage.value = ""
                            onFinalResult(rescuedPartial)
                            return
                        }
                        if ((error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) &&
                            onNeedsSystemVoiceFallback != null
                        ) {
                            _partialTranscript.value = ""
                            onNeedsSystemVoiceFallback()
                            return
                        }
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — try again"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
                            SpeechRecognizer.ERROR_NETWORK -> "Network error during recognition"
                            else -> "Voice input error ($error)"
                        }
                        _partialTranscript.value = ""
                        _statusMessage.value = msg
                        onError(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _amplitude.value = 0f
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                            .trim()
                            .ifBlank { _partialTranscript.value.trim() }
                        _partialTranscript.value = ""
                        if (text.isNotBlank()) {
                            _statusMessage.value = ""
                            onFinalResult(text)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _partialTranscript.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }

            val intent = buildRecognizerIntent(language, context.packageName)
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            if (onNeedsSystemVoiceFallback != null) {
                onNeedsSystemVoiceFallback()
            } else {
                onError(e.localizedMessage ?: "Failed to start voice recognition")
            }
        }
    }

    fun stopListening() {
        runCatching { speechRecognizer?.stopListening() }
        _isListening.value = false
        _amplitude.value = 0f
    }

    val kokoroTelemetry: StateFlow<KokoroTelemetry> = kokoroClient.telemetry
    val kokoroVoices: StateFlow<List<KokoroVoice>> = kokoroClient.voices

    fun speak(
        text: String,
        engine: TtsEngine,
        language: VoiceLanguage,
        speed: Float,
        kokoroUrl: String,
        kokoroVoice: String,
        kokoroFormat: String,
        streamingEnabled: Boolean = true
    ) {
        val cleanText = text
            .replace(Regex("[*#`>]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isBlank()) return

        stopSpeaking()
        manualStopRequested = false

        if (engine == TtsEngine.KOKORO_REMOTE) {
            _isSpeaking.value = true
            val useStream = streamingEnabled || kokoroFormat.equals("pcm", ignoreCase = true)
            _statusMessage.value = if (useStream) "Streaming Kokoro PCM..." else "Synthesizing with Kokoro..."
            scope.launch(Dispatchers.Main.immediate) {
                val res = if (useStream) {
                    kokoroClient.streamPcmAndPlay(
                        baseUrl = kokoroUrl,
                        text = cleanText,
                        voice = kokoroVoice,
                        speed = speed,
                        onComplete = {
                            _isSpeaking.value = false
                            _statusMessage.value = ""
                            if (!manualStopRequested) onPlaybackCompleted?.invoke()
                        },
                        onError = { err ->
                            scope.launch(Dispatchers.Main.immediate) {
                                _statusMessage.value = "Kokoro fallback: $err"
                                speakWithAndroidTts(cleanText, language, speed)
                            }
                        }
                    )
                } else {
                    kokoroClient.synthesizeAndPlay(
                        baseUrl = kokoroUrl,
                        text = cleanText,
                        voice = kokoroVoice,
                        speed = speed,
                        format = kokoroFormat,
                        onComplete = {
                            _isSpeaking.value = false
                            _statusMessage.value = ""
                            if (!manualStopRequested) onPlaybackCompleted?.invoke()
                        },
                        onError = { err ->
                            scope.launch(Dispatchers.Main.immediate) {
                                _statusMessage.value = "Kokoro fallback: $err"
                                speakWithAndroidTts(cleanText, language, speed)
                            }
                        }
                    )
                }
                if (res.success) {
                    _statusMessage.value = ""
                }
            }
        } else {
            speakWithAndroidTts(cleanText, language, speed)
        }
    }

    private fun speakWithAndroidTts(text: String, language: VoiceLanguage, speed: Float) {
        val tts = androidTts
        if (tts == null || !ttsReady) {
            pendingTts = PendingTtsRequest(text, language, speed)
            return
        }
        val candidates = listOf(
            Locale.forLanguageTag(language.localeTag),
            Locale.forLanguageTag("en-IN"),
            Locale.US,
            Locale.getDefault()
        )
        for (candidate in candidates) {
            val res = runCatching { tts.setLanguage(candidate) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                break
            }
        }
        tts.setSpeechRate(speed.coerceIn(0.6f, 2.0f))
        _isSpeaking.value = true
        val spoken = tts.speak(text.take(2000), TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        if (spoken != TextToSpeech.SUCCESS) {
            _isSpeaking.value = false
            _statusMessage.value = "Voice playback unavailable on this device"
        }
    }

    fun stopSpeaking() {
        manualStopRequested = true
        pendingTts = null
        kokoroClient.stop()
        runCatching { androidTts?.stop() }
        _isSpeaking.value = false
    }

    fun release() {
        stopListening()
        stopSpeaking()
        runCatching { speechRecognizer?.destroy() }
        runCatching { androidTts?.shutdown() }
        speechRecognizer = null
        androidTts = null
    }

    companion object {
        fun buildRecognizerIntent(language: VoiceLanguage, callingPackage: String): Intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.localeTag)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, callingPackage)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
            }
    }
}
