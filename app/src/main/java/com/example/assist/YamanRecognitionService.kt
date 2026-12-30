package com.example.assist

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

private const val REC_TAG = "YamanRecognitionService"

/**
 * Lightweight RecognitionService referenced by res/xml/voice_interaction_service.xml so Android
 * lists Yaman Assist cleanly under Default Digital Assistant settings across all OEMs.
 */
class YamanRecognitionService : RecognitionService() {

    private var delegate: SpeechRecognizer? = null

    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        if (listener == null) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            runCatching { listener.error(SpeechRecognizer.ERROR_CLIENT) }
            return
        }
        try {
            delegate?.destroy()
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    runCatching { listener.readyForSpeech(params ?: Bundle()) }
                }

                override fun onBeginningOfSpeech() {
                    runCatching { listener.beginningOfSpeech() }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    runCatching { listener.rmsChanged(rmsdB) }
                }

                override fun onBufferReceived(buffer: ByteArray?) {
                    if (buffer != null) runCatching { listener.bufferReceived(buffer) }
                }

                override fun onEndOfSpeech() {
                    runCatching { listener.endOfSpeech() }
                }

                override fun onError(error: Int) {
                    runCatching { listener.error(error) }
                }

                override fun onResults(results: Bundle?) {
                    runCatching { listener.results(results ?: Bundle()) }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    runCatching { listener.partialResults(partialResults ?: Bundle()) }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            delegate = sr
            val intent = recognizerIntent ?: Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.w(REC_TAG, "Recognition delegation error: ${e.message}")
            runCatching { listener.error(SpeechRecognizer.ERROR_CLIENT) }
        }
    }

    override fun onCancel(listener: Callback?) {
        runCatching { delegate?.cancel() }
    }

    override fun onStopListening(listener: Callback?) {
        runCatching { delegate?.stopListening() }
    }

    override fun onDestroy() {
        runCatching { delegate?.destroy() }
        delegate = null
        super.onDestroy()
    }
}
