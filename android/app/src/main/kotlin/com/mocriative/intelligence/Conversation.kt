package com.mocriative.intelligence

import com.mocriative.intelligence.cloud.CloudException
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.Assistant
import com.mocriative.intelligence.core.Author
import com.mocriative.intelligence.core.CommandContext
import com.mocriative.intelligence.core.CommandEngine
import com.mocriative.intelligence.core.Memory
import com.mocriative.intelligence.core.MemoryKind
import com.mocriative.intelligence.core.Proposal
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RoutineAction
import com.mocriative.intelligence.core.Summaries
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.json.JSONException

/**
 * Conduz a conversa: primeiro os comandos locais, depois a IA. Vive no processo, então uma resposta
 * em andamento não se perde quando a tela muda. Todos os métodos públicos rodam na thread principal.
 */
class Conversation(private val app: MoApp) {
    interface Listener {
        fun onConversationChanged()
        fun onConversationAction(action: Action)
    }

    var listener: Listener? = null
    var busy = false
        private set
    val proposals = ArrayDeque<Proposal>()

    private var loaded = false
    private var generation = 0

    fun load() {
        if (loaded) return
        loaded = true
        app.io({ app.database.messages(app.chat.limit) }) { saved ->
            // Mensagens digitadas durante a leitura ficam depois das antigas.
            val recent = app.chat.toList()
            app.chat.clear()
            (saved.filter { old -> recent.none { it.text == old.text && it.author == old.author } } + recent)
                .forEach { app.chat.add(it.author, it.text, it.notice) }
            listener?.onConversationChanged()
        }
    }

    fun send(text: String, spoken: Boolean = false, direct: Boolean = false) {
        if (busy) return
        app.voice.stop()
        add(Author.USER, text)
        val reply = if (direct || text.length > CommandEngine.MAX_INPUT) null else interpret(text)
        when {
            reply != null && reply.recognized -> local(reply.text, reply.action, spoken)
            app.cloud.isReady -> ask(text, spoken)
            else -> say(reply?.text ?: NEEDS_AI, spoken)
        }
    }

    private fun interpret(text: String) = CommandEngine.interpret(
        text,
        CommandContext(
            BuildConfig.VERSION_NAME, app.decision.profile, app.settings.mode, LocalDateTime.now(), app.cloud.isReady,
        ),
    )

    private fun local(text: String, action: Action?, spoken: Boolean) {
        when (action) {
            is Action.Save -> save(action.record) { say(text, spoken) }
            is Action.Remember -> remember(action.memory) { say(text, spoken) }
            is Action.Summarize -> app.io({ summary(action.kind) }) { say(it, spoken) }
            Action.ClearChat -> clear()
            Action.Activate -> {
                app.systemActive = true
                say(text, spoken)
                listener?.onConversationAction(action)
            }
            else -> {
                say(text, spoken)
                action?.let { listener?.onConversationAction(it) }
            }
        }
    }

    fun save(record: Record, done: (Long) -> Unit = {}) = app.io({
        app.database.save(record).also { app.reminders.schedule() }
    }) { id ->
        if (record.type.reminds && record.whenAt != null) listener?.onConversationAction(Action.NeedsNotifications)
        done(id)
    }

    private fun remember(memory: Memory, done: () -> Unit) = app.io({ app.database.importMemories(listOf(memory)) }) { done() }

    /** Chamado fora da thread principal. */
    fun summary(kind: RoutineAction): String {
        val records = app.database.records()
        val zone = ZoneId.systemDefault()
        return when (kind) {
            RoutineAction.FINANCE -> Summaries.finance(records, YearMonth.now(), zone)
            RoutineAction.BUSINESS -> Summaries.business(records)
            else -> Summaries.today(records, LocalDateTime.now(), zone)
        }
    }

    private fun ask(text: String, spoken: Boolean) {
        busy = true
        val ticket = ++generation
        listener?.onConversationChanged()
        val history = app.chat.toList().filter { !it.notice }
        app.background.execute {
            val request = Assistant.request(history, context(text), LocalDateTime.now())
            app.network.execute {
                val result = try {
                    Result.success(Assistant.parse(app.cloud.chat(request), LocalDateTime.now(), ZoneId.systemDefault()))
                } catch (error: CloudException) {
                    Result.failure(error)
                } catch (error: JSONException) {
                    Result.failure(CloudException("O servidor devolveu uma resposta inválida.", error))
                }
                app.ui {
                    if (ticket != generation) return@ui
                    busy = false
                    result.onSuccess {
                        proposals.clear()
                        proposals.addAll(it.proposals)
                        say(it.text, spoken)
                    }.onFailure { notice(it.message ?: "Falha de conexão com o servidor.") }
                }
            }
        }
    }

    private fun context(text: String): String {
        val database = app.database
        val terms = Assistant.terms(text)
        val summaries = if (app.settings.shareSummaries) {
            listOf(RoutineAction.DAY, RoutineAction.FINANCE, RoutineAction.BUSINESS).map(::summary)
        } else {
            emptyList()
        }
        return Assistant.context(
            directives = database.memories(MemoryKind.DIRECTIVE, 40),
            relevant = Assistant.rank(database.searchMemories(terms).filter { it.kind != MemoryKind.DIRECTIVE }, terms, 8),
            summaries = summaries,
        )
    }

    fun accept(proposal: Proposal) {
        if (!proposals.remove(proposal)) return
        when (proposal) {
            is Proposal.Save -> save(proposal.record) { say(CommandEngine.confirmation(proposal.record), false) }
            is Proposal.Remember -> remember(proposal.memory) { say("${proposal.memory.kind.label} registrada: ${proposal.memory.text}", false) }
        }
        app.io({ app.database.log("Sugestão da IA confirmada pelo usuário") })
        listener?.onConversationChanged()
    }

    fun reject(proposal: Proposal) {
        proposals.remove(proposal)
        listener?.onConversationChanged()
    }

    fun cancel() {
        if (!busy) return
        generation++
        busy = false
        notice("Pergunta cancelada.")
    }

    fun clear() {
        generation++
        busy = false
        proposals.clear()
        app.chat.clear()
        app.voice.stop()
        app.io({ app.database.clearMessages() })
        listener?.onConversationChanged()
    }

    /** Aviso que não entra no histórico guardado nem é enviado à IA. */
    fun notice(text: String) {
        app.chat.add(Author.SYSTEM, text, notice = true)
        listener?.onConversationChanged()
    }

    fun say(text: String, spoken: Boolean) {
        add(Author.SYSTEM, text)
        if (spoken || app.settings.alwaysSpeak) app.voice.speak(text)
    }

    private fun add(author: Author, text: String) {
        app.chat.add(author, text)
        app.io({ app.database.addMessage(author, text) })
        listener?.onConversationChanged()
    }

    private companion object {
        const val NEEDS_AI = "Este pedido precisa da IA. Configure a conexão em Sistema."
    }
}
