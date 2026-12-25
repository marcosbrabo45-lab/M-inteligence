package com.mocriative.intelligence

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import com.mocriative.intelligence.core.ChatLog
import com.mocriative.intelligence.core.CrashState
import com.mocriative.intelligence.core.DeviceCapability
import com.mocriative.intelligence.core.Profile
import com.mocriative.intelligence.core.ProfileDecision
import com.mocriative.intelligence.core.ProfileMode
import com.mocriative.intelligence.core.ProfileResolver
import com.mocriative.intelligence.automation.Reminders
import com.mocriative.intelligence.cloud.CloudClient
import com.mocriative.intelligence.data.Database
import com.mocriative.intelligence.data.Settings
import com.mocriative.intelligence.data.Vault
import com.mocriative.intelligence.diag.CrashLog
import com.mocriative.intelligence.diag.Diagnostics
import com.mocriative.intelligence.voice.VoiceOutput
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Estado do processo e dependências, criadas só quando usadas para manter a abertura rápida. */
class MoApp : Application() {
    lateinit var settings: Settings
        private set
    lateinit var diagnostics: Diagnostics
        private set
    lateinit var crashLog: CrashLog
        private set
    lateinit var decision: ProfileDecision
        private set

    val chat = ChatLog(Profile.LITE.chatLimit)
    val database by lazy { Database(this) }
    val vault by lazy { Vault(this) }
    val cloud by lazy { CloudClient(settings, vault) }
    val reminders by lazy { Reminders(this) }
    val voice by lazy { VoiceOutput(this) }
    val conversation by lazy { Conversation(this) }

    /** Fila única: garante que gravações e leituras do banco aconteçam na ordem pedida. */
    val background: ExecutorService by lazy { Executors.newSingleThreadExecutor() }
    val network: ExecutorService by lazy { Executors.newSingleThreadExecutor() }
    private val main = Handler(Looper.getMainLooper())

    var systemActive = false

    /** Bloqueio do aplicativo. Fica no processo porque a tela pode ser destruída e recriada. */
    var unlocked = false
    var hiddenAt = 0L

    var lastSelfTest: String? = null
    var safeModeNoticePending = false

    private lateinit var capability: DeviceCapability
    private var createdAt = 0L
    private var coldStartPending = true

    override fun onCreate() {
        super.onCreate()
        createdAt = SystemClock.uptimeMillis()
        settings = Settings(this)
        diagnostics = Diagnostics(this)
        crashLog = CrashLog(this)
        capability = diagnostics.capability()
        resolveProfile()
        safeModeNoticePending = settings.crashes.safeMode && settings.mode != ProfileMode.LITE
        installCrashHandler()
    }

    /** Executa [work] fora da thread principal e entrega o resultado a [done] na principal. */
    fun <T> io(work: () -> T, done: (T) -> Unit = {}) {
        background.execute {
            val result = work()
            main.post { done(result) }
        }
    }

    fun ui(action: () -> Unit) {
        main.post(action)
    }

    /** Uma escolha manual também encerra a proteção contra falhas. */
    fun selectMode(mode: ProfileMode) {
        settings.mode = mode
        settings.crashes = CrashState()
        safeModeNoticePending = false
        resolveProfile()
    }

    private fun resolveProfile() {
        decision = ProfileResolver.resolve(settings.mode, capability, settings.crashes.safeMode)
        chat.limit = decision.profile.chatLimit
    }

    /** Evita registrar como partida a frio um processo que já estava vivo antes da tela. */
    fun onActivityCreated() {
        if (SystemClock.uptimeMillis() - createdAt > MAX_GAP_MILLIS) coldStartPending = false
    }

    fun onFirstFrame() {
        if (!coldStartPending) return
        coldStartPending = false
        val elapsed = SystemClock.uptimeMillis() - Process.getStartUptimeMillis()
        settings.starts = settings.starts.plus(elapsed)
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                crashLog.write(error)
                settings.crashes = settings.crashes.afterCrash(decision.profile, System.currentTimeMillis())
            } catch (_: Exception) {
                // O registro nunca pode impedir o encerramento normal da falha.
            } finally {
                previous?.uncaughtException(thread, error)
            }
        }
    }

    private companion object {
        const val MAX_GAP_MILLIS = 2_000L
    }
}
