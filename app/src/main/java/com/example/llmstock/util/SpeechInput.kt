package com.example.llmstock.util

import android.content.Context
import android.content.Intent
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.Bundle
import com.example.llmstock.R

/** Android's speech recognizer, wrapped so the screen only deals with text, errors and a stop signal. */
class SpeechInput(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onError: (Int) -> Unit,
    private val onEnd: () -> Unit
) {
    private var recognizer: SpeechRecognizer? = null

    val isAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    /** [language] is the app language ("en" or "pt"); the recognizer picks the matching voice model. */
    fun start(language: String) {
        if (!isAvailable) {
            onError(SpeechRecognizer.ERROR_CLIENT)
            return
        }
        stop()
        val tag = if (language.startsWith("pt")) "pt-PT" else "en-US"
        val created = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = created
        created.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (text.isNullOrBlank()) onError(SpeechRecognizer.ERROR_NO_MATCH) else onResult(text)
                onEnd()
            }

            override fun onError(error: Int) {
                this@SpeechInput.onError(error)
                onEnd()
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Long pauses are expected: people stop to think between items.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        }
        created.startListening(intent)
    }

    /** The user is done talking: stops the microphone but still delivers what was heard. */
    fun finish() {
        recognizer?.stopListening()
    }

    /** Ends the session and discards anything not delivered yet. */
    fun stop() {
        recognizer?.apply {
            cancel()
            destroy()
        }
        recognizer = null
    }

    companion object {
        /** Message for a recognizer error code. */
        fun messageFor(error: Int): Int = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.voice_not_understood
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> R.string.voice_offline
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_permission_needed
            else -> R.string.voice_failed
        }
    }
}
