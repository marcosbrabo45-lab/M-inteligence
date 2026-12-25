package com.mocriative.intelligence.diag

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.mocriative.intelligence.core.BatterySample
import com.mocriative.intelligence.core.DeviceCapability
import com.mocriative.intelligence.core.Format
import com.mocriative.intelligence.core.ProfileDecision
import com.mocriative.intelligence.core.ProfileMode
import com.mocriative.intelligence.core.StartHistory
import com.mocriative.intelligence.core.Targets
import java.io.IOException

/** Leituras feitas no próprio aparelho com APIs oficiais. O que não puder ser lido aparece como indisponível. */
class Diagnostics(private val context: Context) {
    private val activityManager = context.getSystemService(ActivityManager::class.java)

    fun capability() = DeviceCapability(activityManager.isLowRamDevice, memoryInfo().totalMem)

    private fun memoryInfo() = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)

    /** PSS total do processo em KB, incluindo páginas em swap, como em `dumpsys meminfo`. */
    fun pssKb(): Int {
        val info = Debug.MemoryInfo().also(Debug::getMemoryInfo)
        return info.getMemoryStat("summary.total-pss")?.toIntOrNull() ?: info.totalPss
    }

    /** Aplicativo instalado, sem dados do usuário. */
    fun appBytes(): Long? = try {
        context.getSystemService(StorageStatsManager::class.java)
            .queryStatsForUid(StorageManager.UUID_DEFAULT, Process.myUid())
            .appBytes
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    fun battery(): BatterySample? {
        val intent = batteryIntent() ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        return BatterySample(level * 100 / scale, System.currentTimeMillis())
    }

    fun isCharging(): Boolean = (batteryIntent()?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0

    private fun batteryIntent(): Intent? =
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    fun isPowerSave(): Boolean = context.getSystemService(PowerManager::class.java).isPowerSaveMode

    private fun hasSpeechOutput(): Boolean =
        context.packageManager.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0).isNotEmpty()

    /** Texto das medições. Deve ser chamado fora da thread principal. */
    fun report(
        version: String,
        mode: ProfileMode,
        decision: ProfileDecision,
        starts: StartHistory,
        refreshRate: Float,
    ): String = buildString {
        val memory = memoryInfo()
        val metrics = context.resources.displayMetrics

        appendLine("APLICATIVO")
        appendLine("Versão: $version")
        appendLine("Perfil: ${decision.profile.label} (seleção: ${mode.label})")
        appendLine("Motivo: ${decision.reason}")
        val pss = pssKb()
        appendLine("RAM usada: ${Format.size(pss * 1024L)} • ${Format.verdict(pss < Targets.MAX_PSS_KB)}")
        val size = appBytes()
        appendLine(
            "Tamanho instalado: " +
                (size?.let { "${Format.size(it)} • ${Format.verdict(it < Targets.MAX_APP_BYTES)}" } ?: "indisponível"),
        )
        appendLine(startLine(starts))
        appendLine()

        appendLine("APARELHO")
        appendLine("Modelo: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("RAM total: ${Format.size(memory.totalMem)} • livre: ${Format.size(memory.availMem)}")
        appendLine("Pouca RAM segundo o Android: ${yesNo(activityManager.isLowRamDevice)}")
        appendLine("Limite de memória por app: ${activityManager.memoryClass} MB")
        appendLine("Processador: ${Runtime.getRuntime().availableProcessors()} núcleos • ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("Tela: ${metrics.widthPixels}×${metrics.heightPixels} • ${refreshRate.toInt()} Hz")
        appendLine("Armazenamento livre: ${Format.size(StatFs(context.filesDir.path).availableBytes)}")
        appendLine("Bateria: ${battery()?.let { "${it.percent}%" } ?: "indisponível"} • economia: ${yesNo(isPowerSave())}")
        appendLine()

        appendLine("VOZ (para a próxima etapa)")
        appendLine("Serviço de reconhecimento: ${yesNo(SpeechRecognizer.isRecognitionAvailable(context))}")
        if (Build.VERSION.SDK_INT >= 31) {
            appendLine("Reconhecimento no aparelho: ${yesNo(SpeechRecognizer.isOnDeviceRecognitionAvailable(context))}")
        }
        append("Serviço de fala: ${yesNo(hasSpeechOutput())}")
        exits()?.let { append("\n\nENCERRAMENTOS RECENTES\n$it") }
    }

    private fun startLine(starts: StartHistory): String {
        val last = starts.last ?: return "Abertura a frio: ainda sem medição"
        val worst = starts.worst ?: last
        val average = starts.average ?: last
        return "Abertura a frio: ${Format.seconds(last)} • média ${Format.seconds(average)} • " +
            "pior ${Format.seconds(worst)} em ${starts.samples.size} • " +
            Format.verdict(worst < Targets.MAX_COLD_START_MILLIS)
    }

    /** Falhas, travamentos e falta de memória registrados pelo sistema (Android 11 ou superior). */
    private fun exits(): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        val reasons = activityManager.getHistoricalProcessExitReasons(null, 0, 16).map { it.reason }
        val crashes = reasons.count {
            it == ApplicationExitInfo.REASON_CRASH || it == ApplicationExitInfo.REASON_CRASH_NATIVE
        }
        val frozen = reasons.count { it == ApplicationExitInfo.REASON_ANR }
        val lowMemory = reasons.count { it == ApplicationExitInfo.REASON_LOW_MEMORY }
        return "Falhas: $crashes • travamentos: $frozen • falta de memória: $lowMemory (últimos ${reasons.size})"
    }

    private fun yesNo(value: Boolean) = if (value) "sim" else "não"
}
