package com.mocriative.intelligence.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.mocriative.intelligence.MoApp
import com.mocriative.intelligence.cloud.CloudException
import com.mocriative.intelligence.core.Wav
import java.io.ByteArrayOutputStream
import org.json.JSONException

/**
 * Toque para falar. Usa o reconhecedor do Android; se o aparelho não tiver um, grava até 20 segundos
 * e transcreve no servidor do usuário. O microfone nunca fica aberto sem um toque.
 * A permissão de microfone deve ser verificada antes de [start].
 */
class VoiceInput(private val context: Context, private val app: MoApp, private val listener: Listener) {
    interface Listener {
        fun onListening(active: Boolean)
        fun onPartial(text: String)
        fun onSpeech(text: String)
        fun onVoiceError(message: String)
    }

    private var recognizer: SpeechRecognizer? = null

    @Volatile
    private var recording = false
    private var session = 0

    val active: Boolean get() = recognizer != null || recording

    fun start() {
        if (active) return
        app.voice.stop()
        when {
            SpeechRecognizer.isRecognitionAvailable(context) -> recognize()
            app.cloud.isReady -> record()
            else -> listener.onVoiceError(
                "Este aparelho não tem reconhecimento de voz. Instale o app Google ou configure a IA em Sistema.",
            )
        }
    }

    /** Encerra a fala e processa o que já foi dito. */
    fun finish() {
        recognizer?.stopListening()
        recording = false
    }

    fun cancel() {
        session++
        recording = false
        close()
        listener.onListening(false)
    }

    private fun recognize() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(Recognition())
            startListening(intent)
        }
        listener.onListening(true)
    }

    private fun close() {
        recognizer?.destroy()
        recognizer = null
    }

    private inner class Recognition : RecognitionListener {
        override fun onResults(results: Bundle) = end {
            val text = best(results)
            if (text.isEmpty()) listener.onVoiceError("Não entendi. Tente de novo.") else listener.onSpeech(text)
        }

        override fun onPartialResults(partial: Bundle) {
            best(partial).takeIf { it.isNotEmpty() }?.let(listener::onPartial)
        }

        override fun onError(error: Int) = end { listener.onVoiceError(explain(error)) }

        private fun end(action: () -> Unit) {
            if (recognizer == null) return
            close()
            listener.onListening(false)
            action()
        }

        private fun best(bundle: Bundle) =
            bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun explain(error: Int) = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Não ouvi nada. Tente de novo."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "O reconhecimento de voz precisa de internet."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "O app de voz não tem permissão para usar o microfone."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "O reconhecimento de voz está ocupado. Tente de novo."
        else -> "O reconhecimento de voz falhou (código $error)."
    }

    @SuppressLint("MissingPermission") // Verificada pela atividade antes de start().
    private fun record() {
        val ticket = ++session
        val minimum = AudioRecord.getMinBufferSize(Wav.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, Wav.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(minimum, 8_192),
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            listener.onVoiceError("Não foi possível abrir o microfone.")
            return
        }
        recording = true
        listener.onListening(true)
        app.network.execute {
            val audio = ByteArrayOutputStream()
            try {
                recorder.startRecording()
                val buffer = ByteArray(4_096)
                while (recording && audio.size() < Wav.SAMPLE_RATE * 2 * MAX_SECONDS) {
                    val count = recorder.read(buffer, 0, buffer.size)
                    if (count <= 0) break
                    audio.write(buffer, 0, count)
                }
            } finally {
                recording = false
                recorder.release()
            }
            app.ui { if (ticket == session) listener.onListening(false) }
            if (ticket != session) return@execute
            val result = try {
                Result.success(app.cloud.transcribe(Wav.wrap(audio.toByteArray())))
            } catch (error: CloudException) {
                Result.failure(error)
            } catch (error: JSONException) {
                Result.failure(CloudException("O servidor devolveu uma resposta inválida.", error))
            }
            app.ui {
                if (ticket != session) return@ui
                result.onSuccess { if (it.isEmpty()) listener.onVoiceError("Não entendi. Tente de novo.") else listener.onSpeech(it) }
                    .onFailure { listener.onVoiceError(it.message.orEmpty()) }
            }
        }
    }

    private companion object {
        const val MAX_SECONDS = 20
    }
}
