package com.mocriative.intelligence.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MonthBalance(
    val incomeCents: Long,
    val expenseCents: Long,
    val topCategories: List<Pair<String, Long>>,
) {
    val balanceCents: Long get() = incomeCents - expenseCents
}

/** Resumos calculados com os registros do aparelho; nenhum número é estimado. */
object Summaries {
    private val brazil: Locale = Locale.forLanguageTag("pt-BR")
    private val dayTime = DateTimeFormatter.ofPattern("dd/MM HH:mm", brazil)
    private val day = DateTimeFormatter.ofPattern("dd/MM/yyyy", brazil)
    private val time = DateTimeFormatter.ofPattern("HH:mm", brazil)
    private val month = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", brazil)

    fun money(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val absolute = Math.abs(cents)
        return String.format(brazil, "%sR$ %,d,%02d", sign, absolute / 100, absolute % 100)
    }

    fun moment(millis: Long, zone: ZoneId): String = dayTime.format(local(millis, zone))
    fun date(millis: Long, zone: ZoneId): String = day.format(local(millis, zone))
    fun monthName(value: YearMonth): String = month.format(value)

    private fun local(millis: Long, zone: ZoneId): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)

    fun balance(records: List<Record>, target: YearMonth, scope: Scope?, zone: ZoneId): MonthBalance {
        val chosen = records.filter {
            it.type == RecordType.TRANSACTION && (scope == null || it.scope == scope) &&
                it.whenAt != null && YearMonth.from(local(it.whenAt, zone)) == target
        }
        val (income, expenses) = chosen.partition { it.status == RecordType.INCOME }
        val top = expenses.groupBy { it.group.ifEmpty { "Geral" } }
            .map { (name, items) -> name to items.sumOf { it.amountCents } }
            .sortedByDescending { it.second }.take(3)
        return MonthBalance(income.sumOf { it.amountCents }, expenses.sumOf { it.amountCents }, top)
    }

    fun finance(records: List<Record>, target: YearMonth, zone: ZoneId, scope: Scope? = null): String {
        val result = balance(records, target, scope, zone)
        val head = "Finanças de ${monthName(target)}" + (scope?.let { " (${it.label.lowercase(brazil)})" } ?: "")
        if (result.incomeCents == 0L && result.expenseCents == 0L) return "$head: nenhum lançamento registrado."
        val top = result.topCategories.joinToString("; ") { "${it.first} ${money(it.second)}" }
        return "$head: receitas ${money(result.incomeCents)}, despesas ${money(result.expenseCents)}, " +
            "saldo ${money(result.balanceCents)}." + if (top.isEmpty()) "" else " Maiores despesas: $top."
    }

    fun today(records: List<Record>, now: LocalDateTime, zone: ZoneId): String {
        val today = now.toLocalDate()
        val tasks = records.filter { it.type == RecordType.TASK && it.isOpen }
        val dated = tasks.filter { it.whenAt != null }.sortedBy { it.whenAt }
        fun dayOf(record: Record): LocalDate = local(record.whenAt!!, zone).toLocalDate()
        val late = dated.filter { dayOf(it).isBefore(today) }
        val current = dated.filter { dayOf(it) == today }
        val routines = records
            .filter { it.type == RecordType.ROUTINE && it.isOpen && it.whenAt != null && dayOf(it) == today }
            .sortedBy { it.whenAt }
        val deadlines = records.filter {
            it.type in setOf(RecordType.PROJECT, RecordType.PROPOSAL, RecordType.PIECE) && it.isOpen &&
                it.whenAt != null && !dayOf(it).isAfter(today.plusDays(2))
        }
        val parts = buildList {
            if (late.isNotEmpty()) add("Atrasadas: " + list(late.map { it.title }))
            if (current.isNotEmpty()) add("Hoje: " + list(current.map { "${time.format(local(it.whenAt!!, zone))} ${it.title}" }))
            if (routines.isNotEmpty()) add("Rotinas: " + list(routines.map { "${time.format(local(it.whenAt!!, zone))} ${it.title}" }))
            if (deadlines.isNotEmpty()) add("Prazos próximos: " + list(deadlines.map { "${it.title} (${date(it.whenAt!!, zone)})" }))
            val undated = tasks.size - dated.size
            if (undated > 0) add("Sem data: $undated tarefa(s)")
        }
        return if (parts.isEmpty()) "Nada pendente para hoje, Senhor." else parts.joinToString(". ") + "."
    }

    fun business(records: List<Record>): String {
        val clients = records.count { it.type == RecordType.CLIENT && it.status == "Ativo" }
        val proposals = records.filter { it.type == RecordType.PROPOSAL }
        fun total(status: String) = proposals.filter { it.status == status }.let { "${it.size} (${money(it.sumOf(Record::amountCents))})" }
        val pieces = records.count { it.type == RecordType.PIECE && it.isOpen }
        return "MO CRIATIVE: $clients cliente(s) ativo(s). Propostas enviadas: ${total("Enviada")}; " +
            "aprovadas: ${total("Aprovada")}. Peças em andamento: $pieces."
    }

    private fun list(items: List<String>): String =
        items.take(5).joinToString("; ") + if (items.size > 5) " e mais ${items.size - 5}" else ""
}
