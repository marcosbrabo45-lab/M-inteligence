package com.mocriative.intelligence.core

import java.util.Locale

/** Metas iniciais do projeto; ver docs/COMPATIBILIDADE.md. */
object Targets {
    const val MAX_PSS_KB = 90 * 1024
    const val MAX_APP_BYTES = 30L * 1024 * 1024
    const val MAX_COLD_START_MILLIS = 5_000L
}

/** Últimas partidas a frio, da mais antiga para a mais recente. */
data class StartHistory(val samples: List<Long>) {
    val last: Long? get() = samples.lastOrNull()
    val worst: Long? get() = samples.maxOrNull()
    val average: Long? get() = if (samples.isEmpty()) null else samples.sum() / samples.size

    fun plus(millis: Long) = StartHistory((samples + millis).takeLast(MAX))

    fun encode(): String = samples.joinToString(",")

    companion object {
        const val MAX = 10
        fun decode(text: String): StartHistory =
            StartHistory(text.split(',').mapNotNull { it.toLongOrNull() }.takeLast(MAX))
    }
}

data class BatterySample(val percent: Int, val atMillis: Long)

sealed interface BatteryResult {
    data class Drain(val percent: Int, val minutes: Long, val percentPerHour: Double) : BatteryResult
    data class Invalid(val reason: String) : BatteryResult
}

object BatteryMath {
    private const val MIN_MINUTES = 10L

    fun compare(start: BatterySample, end: BatterySample): BatteryResult {
        val minutes = (end.atMillis - start.atMillis) / 60_000
        return when {
            minutes < 0 -> BatteryResult.Invalid("o relógio do aparelho mudou durante a medição")
            minutes < MIN_MINUTES -> BatteryResult.Invalid("são necessários pelo menos $MIN_MINUTES minutos")
            end.percent > start.percent -> BatteryResult.Invalid("o aparelho foi carregado durante a medição")
            else -> {
                val drain = start.percent - end.percent
                BatteryResult.Drain(drain, minutes, drain * 60.0 / minutes)
            }
        }
    }
}

object Format {
    private val brazil: Locale = Locale.forLanguageTag("pt-BR")

    fun size(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024) String.format(brazil, "%.1f GB", mb / 1024) else String.format(brazil, "%.1f MB", mb)
    }

    fun decimal(value: Double): String = String.format(brazil, "%.1f", value)

    fun seconds(millis: Long): String = String.format(brazil, "%.2f s", millis / 1000.0)

    fun verdict(withinTarget: Boolean): String = if (withinTarget) "dentro da meta" else "ACIMA da meta"
}
