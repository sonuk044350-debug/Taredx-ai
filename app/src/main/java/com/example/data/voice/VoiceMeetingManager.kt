package com.example.data.voice

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.core.VoiceCommandParser
import com.example.domain.model.AgentProfile
import com.example.domain.model.AgentRegistry
import com.example.domain.model.LanguageMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.sin

private const val TAG = "VoiceMeetingManager"

data class VoiceQueueItem(
    val agentNumber: Int, // 0 for Master AI, 1..9 for Agents
    val text: String,
    val languageHint: LanguageMode
)

class VoiceMeetingManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activeRecordingFile: File? = null
    private var recordingStartMs: Long = 0L

    private val queue = ArrayDeque<VoiceQueueItem>()
    private var lipSyncJob: Job? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speakingAgentNumber = MutableStateFlow<Int?>(null)
    val speakingAgentNumber: StateFlow<Int?> = _speakingAgentNumber.asStateFlow()

    private val _lipSyncAmplitude = MutableStateFlow(0f)
    val lipSyncAmplitude: StateFlow<Float> = _lipSyncAmplitude.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _liveTranscript = MutableStateFlow("")
    val liveTranscript: StateFlow<String> = _liveTranscript.asStateFlow()

    private val _isRecordingAudio = MutableStateFlow(false)
    val isRecordingAudio: StateFlow<Boolean> = _isRecordingAudio.asStateFlow()

    private val _playingRecordingName = MutableStateFlow<String?>(null)
    val playingRecordingName: StateFlow<String?> = _playingRecordingName.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                            startLipSyncAnimation()
                        }

                        override fun onDone(utteranceId: String?) {
                            stopLipSyncAnimation()
                            mainHandler.post { playNextInQueue() }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            stopLipSyncAnimation()
                            mainHandler.post { playNextInQueue() }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            stopLipSyncAnimation()
                            mainHandler.post { playNextInQueue() }
                        }
                    })
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create TextToSpeech", e)
        }
    }

    fun speakQueue(items: List<VoiceQueueItem>) {
        interruptSpeech()
        if (items.isEmpty()) return
        queue.addAll(items)
        playNextInQueue()
    }

    fun speakSingle(agentNumber: Int, text: String, languageMode: LanguageMode) {
        if (text.isBlank()) return
        speakQueue(listOf(VoiceQueueItem(agentNumber, text, languageMode)))
    }

    private fun playNextInQueue() {
        val next = queue.removeFirstOrNull()
        if (next == null) {
            _isSpeaking.value = false
            _speakingAgentNumber.value = null
            stopLipSyncAnimation()
            return
        }
        _speakingAgentNumber.value = next.agentNumber
        val agent: AgentProfile = AgentRegistry.byNumber(next.agentNumber)

        if (!ttsReady || tts == null) {
            // Simulate cadence if TTS engine is unavailable on headless test device
            _isSpeaking.value = true
            startLipSyncAnimation()
            scope.launch {
                delay(2200L)
                stopLipSyncAnimation()
                playNextInQueue()
            }
            return
        }

        val detected = VoiceCommandParser.detectLanguageCode(next.text)
        val locale = when {
            next.languageHint == LanguageMode.HI || detected == "HI" -> Locale("hi", "IN")
            next.languageHint == LanguageMode.HINGLISH || detected == "HINGLISH" -> Locale("en", "IN")
            else -> Locale.US
        }

        val langRes = tts?.setLanguage(locale)
        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.US)
        }
        tts?.setPitch(agent.voicePitch)
        tts?.setSpeechRate(agent.voiceRate)

        val utteranceId = "tradex_${next.agentNumber}_${UUID.randomUUID()}"
        tts?.speak(next.text.take(3500), TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun interruptSpeech() {
        queue.clear()
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        stopLipSyncAnimation()
        _isSpeaking.value = false
        _speakingAgentNumber.value = null
    }

    fun skipCurrentSpeaker() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        stopLipSyncAnimation()
        playNextInQueue()
    }

    private fun startLipSyncAnimation() {
        lipSyncJob?.cancel()
        lipSyncJob = scope.launch(Dispatchers.Default) {
            var phase = 0f
            while (true) {
                phase += 0.42f
                val wave = (0.5f + 0.35f * sin(phase) + 0.15f * sin(phase * 2.3f)).coerceIn(0.15f, 1.0f)
                _lipSyncAmplitude.value = wave
                delay(55L)
            }
        }
    }

    private fun stopLipSyncAnimation() {
        lipSyncJob?.cancel()
        lipSyncJob = null
        _lipSyncAmplitude.value = 0f
    }

    fun startVoiceListening(
        languageMode: LanguageMode,
        onFinalCommand: (String) -> Unit
    ) {
        interruptSpeech()
        _voiceError.value = null
        _liveTranscript.value = ""

        mainHandler.post {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                    _voiceError.value = "Speech recognition service unavailable on this device."
                    _isListening.value = false
                    return@post
                }
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _isListening.value = true
                        }

                        override fun onBeginningOfSpeech() {}

                        override fun onRmsChanged(rmsdB: Float) {
                            _micLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                        }

                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            _isListening.value = false
                            _micLevel.value = 0f
                        }

                        override fun onError(error: Int) {
                            _isListening.value = false
                            _micLevel.value = 0f
                            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                                _voiceError.value = "Mic input error ($error). Try speaking clearly."
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            _isListening.value = false
                            _micLevel.value = 0f
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val spoken = matches?.firstOrNull().orEmpty().trim()
                            _liveTranscript.value = spoken
                            if (spoken.isNotEmpty()) {
                                onFinalCommand(spoken)
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            if (!partial.isNullOrBlank()) {
                                _liveTranscript.value = partial
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }

                val localeTag = when (languageMode) {
                    LanguageMode.HI -> "hi-IN"
                    LanguageMode.HINGLISH -> "en-IN"
                    LanguageMode.EN -> "en-US"
                    LanguageMode.AUTO -> "en-IN"
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }
                speechRecognizer?.startListening(intent)
                _isListening.value = true
            } catch (e: Exception) {
                Log.e(TAG, "Failed starting voice listening", e)
                _isListening.value = false
                _voiceError.value = e.localizedMessage ?: "Voice capture failed"
            }
        }
    }

    fun stopVoiceListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _micLevel.value = 0f
        }
    }

    fun startAuthorizedRecording(agentId: String): Result<String> {
        return try {
            stopAuthorizedRecording(discard = true)
            val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
            val fileName = "tradex_${agentId}_${System.currentTimeMillis()}.m4a"
            val outFile = File(dir, fileName)

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(96000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = recorder
            activeRecordingFile = outFile
            recordingStartMs = System.currentTimeMillis()
            _isRecordingAudio.value = true
            Result.success(fileName)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start authorized audio recording", e)
            _isRecordingAudio.value = false
            Result.failure(e)
        }
    }

    fun stopAuthorizedRecording(discard: Boolean = false): Pair<String, Long>? {
        val file = activeRecordingFile
        val durationSec = ((System.currentTimeMillis() - recordingStartMs) / 1000L).coerceAtLeast(1L)
        try {
            mediaRecorder?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null
        activeRecordingFile = null
        _isRecordingAudio.value = false

        if (file == null) return null
        if (discard || !file.exists()) {
            file.delete()
            return null
        }
        return file.name to durationSec
    }

    fun togglePlaybackRecording(fileName: String) {
        if (_playingRecordingName.value == fileName) {
            stopPlayback()
            return
        }
        stopPlayback()
        val file = File(File(appContext.filesDir, "recordings"), fileName)
        if (!file.exists()) {
            _voiceError.value = "Recording audio file not found on this device."
            return
        }
        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    _playingRecordingName.value = null
                    stopPlayback()
                }
                start()
            }
            _playingRecordingName.value = fileName
        } catch (e: Exception) {
            Log.e(TAG, "Playback error", e)
            _voiceError.value = "Unable to play audio recording."
            _playingRecordingName.value = null
        }
    }

    fun stopPlayback() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _playingRecordingName.value = null
    }

    fun release() {
        interruptSpeech()
        stopVoiceListening()
        stopAuthorizedRecording(discard = true)
        stopPlayback()
        mainHandler.post {
            speechRecognizer?.destroy()
            speechRecognizer = null
        }
        tts?.shutdown()
        tts = null
    }
}
