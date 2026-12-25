package com.mocriative.intelligence.core

import java.text.Normalizer
import java.time.LocalDateTime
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
}

data class Reply(val text: String, val action: Action? = null)

data class CommandContext(
    val version: String,
    val profile: Profile,
    val mode: ProfileMode,
    val now: LocalDateTime,
)

/** Interpretador local de comandos fixos. Não usa IA nem rede. */
object CommandEngine {
    const val MAX_INPUT = 500

    const val HELP = "Comandos: iniciar sistema • relatório de situação • modo empresarial • " +
        "analise a situação • protocolo financeiro • modo investigação • memória • segurança • " +
        "que horas são • que dia é hoje • abrir (tela ou módulo) • perfil automático, lite ou " +
        "performance • limpar conversa • ajuda."

    private const val UNKNOWN = "Comando ainda não reconhecido, Senhor. Digite \"ajuda\" para ver os comandos."

    private val brazil: Locale = Locale.forLanguageTag("pt-BR")
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", brazil)
    private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", brazil)
    private val marks = Regex("\\p{Mn}+")
    private val spaces = Regex("\\s+")
    private val openPrefix = Regex("^(abrir|abra|abre|ir para|mostrar) ((o|a|os|as) )?((modulo|tela) )?((de|da|do) )?")

    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(marks, "")
            .replace(spaces, " ")
            .trim()
            .trimEnd('.', '!', '?', ' ')

    fun interpret(input: String, context: CommandContext): Reply {
        val command = normalize(input)
        return fixed(command, context) ?: open(command) ?: Reply(UNKNOWN)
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
            Reply("Descreva a situação, Senhor. Análise generativa ainda não disponível.")
        "protocolo financeiro" -> Reply(
            "Nenhuma compra ou investimento sem sua autorização. Módulo financeiro em preparação.",
        )
        "modo investigacao" -> Reply(
            "Pesquisa online ainda não integrada. Não afirmarei fatos não verificados.",
        )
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

    private fun report(context: CommandContext): String {
        val available = Module.entries.count { it.status == ModuleStatus.AVAILABLE }
        val informative = Module.entries.count { it.status == ModuleStatus.INFORMATIVE }
        val planned = Module.entries.count { it.status == ModuleStatus.PLANNED }
        return "Versão ${context.version} em modo local. Perfil ${context.profile.label} " +
            "(seleção: ${context.mode.label}). Módulos: $available disponíveis, $informative informativos " +
            "e $planned planejados. IA online, voz e memória permanente ainda não integradas."
    }
}
