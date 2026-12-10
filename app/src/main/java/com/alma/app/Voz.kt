package com.alma.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * La voz de Alma, usando el lector de texto del propio teléfono.
 * Cambiando el tono y la velocidad suena chillón (grito), lento (hambre), etc.
 * Si el teléfono está en silencio o vibración, no habla: solo vibra y cambia la notificación.
 */
class Voz(context: Context) : TextToSpeech.OnInitListener {

    private val audio = context.getSystemService(AudioManager::class.java)
    private val tts = TextToSpeech(context, this)
    private var lista = false
    private var pendiente: Triple<String, Float, Float>? = null

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val r = tts.setLanguage(Locale.forLanguageTag("es-MX"))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.forLanguageTag("es"))
        }
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        lista = true
        pendiente?.let { (t, tono, vel) -> decir(t, tono, vel) }
        pendiente = null
    }

    fun decir(texto: String, tono: Float, velocidad: Float) {
        if (!lista) { pendiente = Triple(texto, tono, velocidad); return }
        if (audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        tts.setPitch(tono)
        tts.setSpeechRate(velocidad)
        tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "alma")
    }

    fun cerrar() {
        tts.stop()
        tts.shutdown()
    }
}
