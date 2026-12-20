package com.example.ai

import android.content.Context
import android.content.Intent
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

/**
 * Coordinates Android SpeechRecognizer (English/Hindi/Hinglish), RMS waveform levels,
 * Kokoro Open TTS remote streaming, and automatic built-in Android TTS fallback.
 */
class VoiceEngine(private val context: Context) : TextToSpeech.OnInitListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var speechRecognizer: SpeechRecognizer? = null
    private var androidTts: TextToSpeech? = null
    private var ttsReady = false
    val kokoroClient = KokoroTtsClient(context)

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
            androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }
            })
        }
    }

    fun startListening(
        language: VoiceLanguage,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Speech recognition service unavailable on this device.")
            return
        }
        try {
            speechRecognizer?.destroy()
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
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — try again"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
                            SpeechRecognizer.ERROR_NETWORK -> "Network error during recognition"
                            else -> "Voice input error ($error)"
                        }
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
                        _partialTranscript.value = partial
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            onError(e.localizedMessage ?: "Failed to start voice recognition")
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
        if (engine == TtsEngine.KOKORO_REMOTE) {
            _isSpeaking.value = true
            val useStream = streamingEnabled || kokoroFormat.equals("pcm", ignoreCase = true)
            _statusMessage.value = if (useStream) "Streaming Kokoro PCM..." else "Synthesizing with Kokoro..."
            scope.launch {
                val res = if (useStream) {
                    kokoroClient.streamPcmAndPlay(
                        baseUrl = kokoroUrl,
                        text = cleanText,
                        voice = kokoroVoice,
                        speed = speed,
                        onComplete = {
                            _isSpeaking.value = false
                            _statusMessage.value = ""
                        },
                        onError = { err ->
                            _statusMessage.value = "Kokoro fallback: $err"
                            speakWithAndroidTts(cleanText, language, speed)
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
                        },
                        onError = { err ->
                            _statusMessage.value = "Kokoro fallback: $err"
                            speakWithAndroidTts(cleanText, language, speed)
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
        if (!ttsReady || androidTts == null) {
            _isSpeaking.value = false
            return
        }
        val locale = Locale.forLanguageTag(language.localeTag)
        androidTts?.language = locale
        androidTts?.setSpeechRate(speed.coerceIn(0.6f, 2.0f))
        _isSpeaking.value = true
        androidTts?.speak(text.take(2000), TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stopSpeaking() {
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
}
