package com.mocriative.intelligence.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Fala em português com o sintetizador do Android, iniciado só no primeiro uso. */
class VoiceOutput(private val context: Context) {
    private var engine: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    fun speak(text: String) {
        val clean = text.replace(Regex("[*#_`•]"), " ").take(TextToSpeech.getMaxSpeechInputLength() - 1)
        val current = engine
        if (current != null && ready) {
            current.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "resposta")
            return
        }
        pending = clean
        if (current == null) engine = TextToSpeech(context, ::onReady)
    }

    private fun onReady(status: Int) {
        val current = engine
        if (status != TextToSpeech.SUCCESS || current == null) {
            // Sem sintetizador no aparelho: a resposta continua disponível em texto.
            current?.shutdown()
            engine = null
            pending = null
            return
        }
        current.language = Locale.forLanguageTag("pt-BR")
        ready = true
        pending?.let(::speak)
        pending = null
    }

    fun stop() {
        pending = null
        engine?.stop()
    }

    /** Libera a memória do sintetizador quando o aplicativo sai da tela. */
    fun release() {
        stop()
        engine?.shutdown()
        engine = null
        ready = false
    }
}
