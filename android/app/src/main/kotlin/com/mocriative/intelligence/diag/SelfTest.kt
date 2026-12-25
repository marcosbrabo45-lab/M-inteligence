package com.mocriative.intelligence.diag

import android.os.Handler
import android.os.Looper
import com.mocriative.intelligence.MoApp
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.CommandContext
import com.mocriative.intelligence.core.CommandEngine
import com.mocriative.intelligence.core.Format
import com.mocriative.intelligence.core.Memory
import com.mocriative.intelligence.core.MemoryKind
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.ProfileResolver
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import com.mocriative.intelligence.core.ScreenId
import com.mocriative.intelligence.data.Database
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Autoteste executado no próprio celular, sem computador: comandos, módulos, gravação, perfil e
 * 50 voltas por todas as telas, comparando a RAM antes e depois.
 */
class SelfTest(
    private val app: MoApp,
    private val version: String,
    private val showScreen: (ScreenId) -> Unit,
    private val onProgress: (Int) -> Unit,
    private val onFinish: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val lines = ArrayList<String>()
    private var failures = 0
    private var step = 0
    private var pssBefore = 0

    fun start() {
        check("Comandos locais", commandsWork())
        check("12 módulos acessíveis", modulesWork())
        check("Gravação de preferências", app.settings.selfCheck())
        check("Banco de dados e busca", databaseWorks())
        check("Perfil coerente com o aparelho", profileIsCoherent())
        // Uma volta de aquecimento antes da primeira leitura evita contar o carregamento inicial como vazamento.
        handler.post(::next)
    }

    fun cancel() {
        handler.removeCallbacksAndMessages(null)
        app.lastSelfTest = "Autoteste interrompido antes do fim."
    }

    private fun next() {
        if (step == WARM_UP) pssBefore = measure()
        if (step == TOTAL) {
            finish()
            return
        }
        showScreen(ScreenId.entries[step % ScreenId.entries.size])
        step++
        onProgress(step * 100 / TOTAL)
        handler.postDelayed(::next, STEP_MILLIS)
    }

    private fun finish() {
        val after = measure()
        val growth = (after - pssBefore) * 1024L
        check(
            "$LAPS voltas pelas telas: RAM de ${Format.size(pssBefore * 1024L)} para ${Format.size(after * 1024L)}",
            growth < MAX_GROWTH_BYTES,
        )
        val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
        val summary = if (failures == 0) "APROVADO" else "$failures FALHA(S)"
        app.lastSelfTest = "$summary • $time • perfil ${app.decision.profile.label}\n" + lines.joinToString("\n")
        onFinish()
    }

    private fun measure(): Int {
        Runtime.getRuntime().gc()
        return app.diagnostics.pssKb()
    }

    private fun check(name: String, passed: Boolean) {
        if (!passed) failures++
        lines += (if (passed) "✓ " else "✗ ") + name
    }

    private fun interpret(text: String) = CommandEngine.interpret(
        text,
        CommandContext(version, app.decision.profile, app.settings.mode, LocalDateTime.now()),
    )

    private fun commandsWork() = interpret("Iniciar sistema!").action == Action.Activate &&
        interpret("RELATORIO DE SITUACAO").text.contains(version)

    private fun modulesWork() = Module.entries.size == 12 &&
        Module.entries.all { interpret("abrir ${it.title}").action == Action.OpenModule(it) }

    /** Usa um banco temporário na RAM; os dados do usuário não são tocados. */
    private fun databaseWorks(): Boolean = Database(app, null).use { database ->
        val id = database.save(Record(type = RecordType.TASK, title = "Verificação"))
        database.save(Memory(kind = MemoryKind.FACT, text = "Reunião às terças"))
        database.record(id)?.title == "Verificação" && database.searchRecords("verificacao").size == 1 &&
            database.searchMemories(listOf("reuniao")).size == 1
    }

    private fun profileIsCoherent() = app.decision == ProfileResolver.resolve(
        app.settings.mode, app.diagnostics.capability(), app.settings.crashes.safeMode,
    )

    private companion object {
        const val LAPS = 50
        const val STEP_MILLIS = 60L
        const val MAX_GROWTH_BYTES = 15L * 1024 * 1024
        val WARM_UP = ScreenId.entries.size
        val TOTAL = WARM_UP + LAPS * ScreenId.entries.size
    }
}
