package com.mocriative.intelligence.core

import java.text.Normalizer
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class ScreenId(val title: String) {
    HOME("Central"),
    CHAT("Conversa"),
    MODULES("Módulos"),
    SYSTEM("Sistema"),
}

/** Efeito que a interface deve aplicar depois de mostrar a resposta. */
sealed interface Action {
    data object Activate : Action
    data object ClearChat : Action
    data class OpenScreen(val screen: ScreenId) : Action
    data class OpenModule(val module: Module) : Action
    data class SetProfile(val mode: ProfileMode) : Action
    data class Save(val record: Record) : Action
    data class Remember(val memory: Memory) : Action
    data class Search(val query: String) : Action

    /** Um lembrete foi criado: vale pedir a permissão de notificações. */
    data object NeedsNotifications : Action

    /** A resposta depende dos registros e é calculada pelo aplicativo. */
    data class Summarize(val kind: RoutineAction) : Action
}

/** [recognized] falso indica que a frase pode seguir para a IA, se ela estiver configurada. */
data class Reply(val text: String, val action: Action? = null, val recognized: Boolean = true)

data class CommandContext(
    val version: String,
    val profile: Profile,
    val mode: ProfileMode,
    val now: LocalDateTime,
    val aiReady: Boolean = false,
)

/** Interpretador local de comandos. Não usa IA nem rede. */
object CommandEngine {
    const val MAX_INPUT = 500

    const val HELP = "Exemplos do que faço sem internet:\n" +
        "• lembrar de ligar para o cliente amanhã às 9h\n" +
        "• rotina tomar água todo dia às 10h\n" +
        "• gastei 50 reais no mercado\n" +
        "• recebi 300 do cliente João da empresa\n" +
        "• anote ideia para o banner\n" +
        "• lembre que prefiro reuniões à tarde\n" +
        "• nova proposta logo da padaria 450 reais\n" +
        "• nova peça banner de Natal\n" +
        "• resumo do dia, resumo financeiro ou resumo empresarial\n" +
        "• buscar padaria\n" +
        "• abrir (tela ou módulo)\n" +
        "• perfil automático, lite ou performance\n" +
        "• que horas são, que dia é hoje, relatório de situação, limpar conversa"

    private const val UNKNOWN = "Comando não reconhecido, Senhor. Digite \"ajuda\" para ver exemplos ou configure a IA em Sistema."

    private val brazil: Locale = Locale.forLanguageTag("pt-BR")
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", brazil)
    private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", brazil)
    private val marks = Regex("\\p{Mn}+")
    private val spaces = Regex("\\s+")
    private val openPrefix = Regex("^(abrir|abra|abre|ir para|mostrar) ((o|a|os|as) )?((modulo|tela) )?((de|da|do) )?")

    private val searchPrefix = Regex("^(?:buscar?|busque|procurar?|procure|encontrar?|encontre)(?: por)? ")

    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(marks, "")
            .replace(spaces, " ")
            .trim()
            .trimEnd('.', '!', '?', ' ')

    fun interpret(input: String, context: CommandContext): Reply {
        val command = normalize(input)
        return fixed(command, context) ?: open(command) ?: search(input) ?: draft(input, context.now)
            ?: Reply(UNKNOWN, recognized = false)
    }

    private fun search(input: String): Reply? {
        val match = searchPrefix.find(Portuguese.fold(input.trim())) ?: return null
        val query = Portuguese.tidy(input.trim().substring(match.range.last + 1).trimEnd('?', '!'))
        return if (query.isEmpty()) null else Reply("Buscando \"$query\" nos seus registros.", Action.Search(query))
    }

    private fun draft(input: String, now: LocalDateTime): Reply? {
        val text = input.take(MAX_INPUT)
        Drafts.memory(text)?.let {
            if (MemoryText.looksSecret(it.text)) return Reply("Isso parece uma senha ou chave. Por segurança, não vou guardar.")
            return Reply("${it.kind.label} registrada: ${it.text}", Action.Remember(it))
        }
        return Drafts.record(text, now)?.sanitized()?.let { Reply(confirmation(it), Action.Save(it)) }
    }

    fun confirmation(record: Record, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append(if (record.type == RecordType.TRANSACTION) record.status else record.type.label).append(": ").append(record.title)
        if (record.amountCents > 0) append(" • ").append(Summaries.money(record.amountCents))
        if (record.type == RecordType.TRANSACTION) append(" • ").append(record.group).append(" • ").append(record.scope.label)
        val at = record.whenAt
        if (at != null) {
            append(" • ").append(if (record.type.reminds) Summaries.moment(at, zone) else Summaries.date(at, zone))
        }
        if (record.repeat != Repeat.NONE) append(" • ").append(record.repeat.label)
    }

    private fun fixed(command: String, context: CommandContext): Reply? = when (command) {
        "iniciar sistema", "ativar sistema" ->
            Reply("Sistema ativado. M.O. Intelligence à disposição, Senhor.", Action.Activate)
        "relatorio", "relatorio de situacao", "status" -> Reply(report(context))
        "modo empresarial" -> Reply(
            "MO CRIATIVE • @mocriative047. Transformamos ideias em realidade. " +
                "Priorizar o contratante e aplicar três avaliações de qualidade.",
        )
        "analise a situacao", "analisar a situacao" ->
            Reply("Descreva a situação, Senhor. A análise usa a IA e precisa da conexão configurada em Sistema.")
        "protocolo financeiro" -> Reply(
            "Nenhuma compra ou investimento sem sua autorização. O módulo Finanças registra e resume " +
                "lançamentos, mas não movimenta dinheiro.",
        )
        "modo investigacao" -> Reply(
            "O módulo Pesquisa busca nos seus registros e abre a busca do navegador. Não afirmarei fatos não verificados.",
            Action.OpenModule(Module.RESEARCH),
        )
        "resumo do dia", "minhas tarefas", "agenda", "o que tenho hoje", "o que tenho para hoje", "bom dia" ->
            Reply("Consultando a agenda.", Action.Summarize(RoutineAction.DAY))
        "resumo financeiro", "saldo", "quanto gastei", "quanto gastei este mes", "minhas financas" ->
            Reply("Consultando as finanças.", Action.Summarize(RoutineAction.FINANCE))
        "resumo empresarial", "resumo da empresa" ->
            Reply("Consultando a empresa.", Action.Summarize(RoutineAction.BUSINESS))
        "memoria" -> Reply(Module.MEMORY.description)
        "seguranca" -> Reply(Module.SECURITY.description)
        "que horas sao", "hora", "horas" -> Reply("São ${timeFormat.format(context.now)}, Senhor.")
        "que dia e hoje", "data", "data de hoje" -> Reply("Hoje é ${dateFormat.format(context.now)}.")
        "perfil automatico", "modo automatico" -> profile(ProfileMode.AUTO)
        "perfil lite", "modo lite" -> profile(ProfileMode.LITE)
        "perfil performance", "modo performance" -> profile(ProfileMode.PERFORMANCE)
        "limpar", "limpar conversa" -> Reply("Conversa limpa.", Action.ClearChat)
        "ajuda", "comandos", "ver comandos" -> Reply(HELP)
        else -> null
    }

    private fun profile(mode: ProfileMode) =
        Reply("Perfil ${mode.label} selecionado.", Action.SetProfile(mode))

    private fun open(command: String): Reply? {
        val target = openPrefix.replaceFirst(command, "")
        if (target.isEmpty()) return null
        if (target != command) {
            ScreenId.entries.firstOrNull { normalize(it.title) == target }?.let {
                return Reply("Abrindo ${it.title}.", Action.OpenScreen(it))
            }
        }
        return Module.entries.firstOrNull { normalize(it.title) == target }?.let {
            Reply("Abrindo o módulo ${it.title}.", Action.OpenModule(it))
        }
    }

    private fun report(context: CommandContext): String =
        "Versão ${context.version}. Perfil ${context.profile.label} (seleção: ${context.mode.label}). " +
            "${Module.entries.size} módulos ativos. " +
            if (context.aiReady) "IA online configurada." else "IA online não configurada: respondo com comandos locais."
}
