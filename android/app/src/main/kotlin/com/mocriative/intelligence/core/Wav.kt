package com.mocriative.intelligence.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Cabeçalho WAV para áudio PCM mono de 16 bits. */
object Wav {
    const val SAMPLE_RATE = 16_000

    fun wrap(pcm: ByteArray): ByteArray = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray())
        putInt(16).putShort(1).putShort(1).putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2).putShort(2).putShort(16)
        put("data".toByteArray()).putInt(pcm.size).put(pcm)
    }.array()
}
