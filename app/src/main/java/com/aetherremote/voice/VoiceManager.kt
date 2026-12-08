package com.aetherremote.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * Phone-side speech recognition.
 *
 * This is a *microphone* feature, not a cloud feature of this app: AETHER REMOTE
 * requests no INTERNET permission. Whether the sentence is recognised on-device
 * or by a network-backed system speech provider is decided by Android and shown
 * truthfully in the UI ([providerNote]) instead of being claimed either way.
 */
class VoiceManager(private val context: Context) {

    sealed interface State {
        data object Idle : State
        data object Listening : State
        data object Processing : State
        data class Result(val text: String, val partial: Boolean) : State
        data class Error(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private var recognizer: SpeechRecognizer? = null

    val isAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    /** Honest description of who will do the recognition. */
    fun providerNote(): String {
        if (!isAvailable) return "No speech recognition service is installed on this phone."
        val onDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        } else {
            false
        }
        return if (onDevice) {
            "On-device speech recognition is available and will be requested first."
        } else {
            "Speech is handled by the system speech service. That service may use the " +
                "internet; AETHER REMOTE itself has no internet permission."
        }
    }

    fun start(preferOffline: Boolean, locale: Locale = Locale.getDefault()) {
        if (!isAvailable) {
            _state.value = State.Error("Speech recognition is not available on this phone")
            return
        }
        stop()
        val instance = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = instance
        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = State.Listening
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                _state.value = State.Processing
            }

            override fun onError(error: Int) {
                _state.value = State.Error(errorMessage(error))
            }

            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                _state.value = if (text.isEmpty()) {
                    State.Error("Nothing was recognised")
                } else {
                    State.Result(text, partial = false)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (text.isNotEmpty()) _state.value = State.Result(text, partial = true)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (preferOffline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        runCatching { instance.startListening(intent) }.onFailure {
            _state.value = State.Error("Could not start the microphone: ${it.message}")
        }
    }

    fun stop() {
        recognizer?.let {
            runCatching { it.stopListening() }
            runCatching { it.cancel() }
            runCatching { it.destroy() }
        }
        recognizer = null
    }

    fun reset() {
        _state.value = State.Idle
    }

    private fun errorMessage(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone error"
        SpeechRecognizer.ERROR_CLIENT -> "Recogniser was cancelled"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission denied"
        SpeechRecognizer.ERROR_NETWORK -> "Speech provider has no network"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech provider timed out"
        SpeechRecognizer.ERROR_NO_MATCH -> "That did not sound like a command"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The recogniser is busy - try again"
        SpeechRecognizer.ERROR_SERVER -> "Speech provider error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
        else -> "Speech recognition failed ($code)"
    }
}
