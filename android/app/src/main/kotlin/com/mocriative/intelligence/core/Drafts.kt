package com.mocriative.intelligence.core

import java.time.LocalDateTime
import java.time.ZoneId

/** Transforma frases em registros, sem internet. Devolve nulo quando a frase não é um pedido de cadastro. */
object Drafts {
    private val expense = Regex("^(?:gastei|paguei|despesa(?: de)?|nova despesa(?: de)?)[: ]+")
    private val income = Regex("^(?:recebi|ganhei|receita(?: de)?|nova receita(?: de)?)[: ]+")
    private val note = Regex("^(?:anote|anota|anotar|nota|nova nota|crie uma nota|criar nota)(?: que)?[: ]+")
    private val reminder = Regex("^(?:me )?(?:lembre|lembra|lembrar)(?:-me| me)? (?:de |para |do |da )")
    private val task = Regex("^(?:criar|crie|nova|adicionar|adicione)(?: uma)?(?: nova)? tarefa(?: de| para)?[: ]+")
    private val routine = Regex("^(?:criar|crie|nova|adicionar|adicione)(?: uma)?(?: nova)? rotina(?: de| para)?[: ]+")
    private val memory = Regex("^(?:(?:lembre|lembra|lembrar)(?:-se| se)? (?:de )?que|memorize(?: que)?|guarde na memoria(?: que)?|grave na memoria(?: que)?)[: ]+")
    private val directive = Regex("^(?:nova diretriz|diretriz|regra)[: ]+")
    private val business = Regex("\\b(?:da|na|pela|para a|pra) empresa\\b")
    private val opening = Regex("^(?:de|do|da|no|na|nos|nas|em|com|para|pelo|pela|o|a) ", RegexOption.IGNORE_CASE)

    private val named = listOf(
        RecordType.PROJECT to Regex("^(?:criar|crie|novo)(?: um)?(?: novo)? projeto[: ]+"),
        RecordType.CLIENT to Regex("^(?:criar|crie|novo|cadastrar|cadastre)(?: um)?(?: novo)? cliente[: ]+"),
        RecordType.PROPOSAL to Regex("^(?:criar|crie|nova)(?: uma)?(?: nova)? (?:proposta|orcamento)(?: para| de)?[: ]+"),
        RecordType.PIECE to Regex("^(?:criar|crie|nova|novo)(?: uma| um)?(?: nova| novo)? (?:peca|briefing)(?: para| de)?[: ]+"),
    )

    private val categories = listOf(
        "Alimentação" to listOf("mercado", "supermercado", "restaurante", "lanche", "almoco", "jantar", "padaria", "ifood", "comida"),
        "Transporte" to listOf("uber", "gasolina", "combustivel", "onibus", "taxi", "99", "estacionamento", "pedagio"),
        "Moradia" to listOf("aluguel", "luz", "agua", "energia", "internet", "condominio", "gas"),
        "Saúde" to listOf("farmacia", "remedio", "medico", "consulta", "dentista"),
        "Produção" to listOf("grafica", "impressao", "material", "tecido", "tinta", "banner", "adesivo"),
        "Marketing" to listOf("anuncio", "trafego", "instagram", "divulgacao"),
        "Vendas" to listOf("cliente", "venda", "servico", "arte", "logo"),
    )

    fun memory(input: String): Memory? {
        val folded = Portuguese.fold(input.trim())
        val text = input.trim()
        directive.find(folded)?.let { return memory(MemoryKind.DIRECTIVE, text.substring(it.range.last + 1)) }
        memory.find(folded)?.let { return memory(MemoryKind.FACT, text.substring(it.range.last + 1)) }
        return null
    }

    private fun memory(kind: MemoryKind, text: String) =
        text.trim().takeIf { it.length > 2 }?.let { Memory(kind = kind, text = it.replaceFirstChar(Char::uppercase)) }

    fun record(input: String, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Record? {
        val text = input.trim()
        val folded = Portuguese.fold(text)
        fun after(regex: Regex) = regex.find(folded)?.let { text.substring(it.range.last + 1) }

        after(expense)?.let { return transaction(it, RecordType.EXPENSE, now, zone) }
        after(income)?.let { return transaction(it, RecordType.INCOME, now, zone) }
        after(note)?.let { return titled(RecordType.NOTE, it) }
        after(routine)?.let { return timed(it, now, zone, forceRoutine = true) }
        after(reminder)?.let { return timed(it, now, zone) }
        after(task)?.let { return timed(it, now, zone) }
        for ((type, regex) in named) {
            val rest = after(regex) ?: continue
            if (Field.AMOUNT !in type.fields) return titled(type, rest)
            val money = Portuguese.money(rest)
            return titled(type, money?.rest ?: rest)?.copy(amountCents = money?.cents ?: 0)
        }
        return null
    }

    private fun titled(type: RecordType, text: String): Record? {
        val clean = Portuguese.tidy(text)
        if (clean.isEmpty()) return null
        val capital = clean.replaceFirstChar(Char::uppercase)
        return if (capital.length <= 80) {
            Record(type = type, title = capital)
        } else {
            Record(type = type, title = capital.take(77) + "…", body = capital)
        }
    }

    private fun timed(text: String, now: LocalDateTime, zone: ZoneId, forceRoutine: Boolean = false): Record? {
        val moment = Portuguese.moment(text, now)
        val isRoutine = forceRoutine || moment.repeat != Repeat.NONE
        val base = titled(if (isRoutine) RecordType.ROUTINE else RecordType.TASK, moment.rest) ?: return null
        val at = moment.at ?: if (isRoutine) Schedule.firstFrom(now.toLocalDate().atTime(9, 0), Repeat.DAILY, now) else null
        return base.copy(
            whenAt = at?.atZone(zone)?.toInstant()?.toEpochMilli(),
            repeat = if (isRoutine && moment.repeat == Repeat.NONE) Repeat.DAILY else moment.repeat,
            group = if (isRoutine) RoutineAction.REMINDER.label else "",
        )
    }

    private fun transaction(text: String, status: String, now: LocalDateTime, zone: ZoneId): Record? {
        // O valor vem antes da data para que "50 no dia 10" não confunda os números.
        val money = Portuguese.money(text) ?: return null
        val folded = Portuguese.fold(money.rest)
        val company = business.find(folded)
        val rest = if (company == null) money.rest else money.rest.removeRange(company.range)
        val past = Regex("\\b(anteontem|ontem|hoje)\\b").find(Portuguese.fold(rest))
        val day = when (past?.value) {
            "ontem" -> now.minusDays(1)
            "anteontem" -> now.minusDays(2)
            else -> now
        }
        val title = Portuguese.tidy(if (past == null) rest else rest.removeRange(past.range)).replaceFirst(opening, "")
        return Record(
            type = RecordType.TRANSACTION,
            title = title.ifEmpty { status }.replaceFirstChar(Char::uppercase),
            status = status,
            amountCents = money.cents,
            group = category(title),
            scope = if (company == null) Scope.PERSONAL else Scope.BUSINESS,
            whenAt = day.atZone(zone).toInstant().toEpochMilli(),
        )
    }

    fun category(title: String): String {
        val words = Portuguese.fold(title).split(Regex("\\W+")).toSet()
        return categories.firstOrNull { (_, keys) -> keys.any(words::contains) }?.first ?: "Geral"
    }
}
