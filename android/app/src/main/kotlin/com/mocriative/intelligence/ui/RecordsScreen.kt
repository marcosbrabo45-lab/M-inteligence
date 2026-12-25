package com.mocriative.intelligence.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Button
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import com.mocriative.intelligence.core.Repeat
import com.mocriative.intelligence.core.RoutineAction
import com.mocriative.intelligence.core.Scope
import com.mocriative.intelligence.core.Summaries
import java.time.Instant
import java.time.YearMonth

/** Planejamento, Empresarial, Finanças, Rotinas, Criatividade, Projetos e Notas. */
class RecordsScreen(host: Host, module: Module, inflater: LayoutInflater, parent: ViewGroup) :
    ModuleScreen(host, module, inflater, parent) {

    private var type = module.types.first()
    private var openOnly = true
    private var month = YearMonth.now()
    private var scope: Scope? = null
    private val summary = header.text("")
    private val filters = ArrayList<Button>()
    private val add: Button

    init {
        if (module.types.size > 1) {
            header.buttons(*module.types.map { item -> item.plural to { type = item; reload() } }.toTypedArray())
        }
        if (module == Module.FINANCE) {
            header.buttons(
                "‹ Mês anterior" to { month = month.minusMonths(1); reload() },
                "Próximo mês ›" to { month = month.plusMonths(1); reload() },
            )
            filters += header.buttons("Conta: todas" to { scope = nextScope(); reload() })
        } else {
            filters += header.buttons("" to { openOnly = !openOnly; reload() })
        }
        add = header.button("", primary = true) { edit(Record(type = type, title = "", repeat = defaultRepeat())) }
    }

    private fun defaultRepeat() = if (type == RecordType.ROUTINE) Repeat.DAILY else Repeat.NONE

    private fun nextScope(): Scope? = when (scope) {
        null -> Scope.PERSONAL
        Scope.PERSONAL -> Scope.BUSINESS
        Scope.BUSINESS -> null
    }

    private class Data(val summary: String, val rows: List<Pair<Record, String>>)

    override fun reload() {
        add.text = "Adicionar ${type.label.lowercase()}"
        filters.first().text = when {
            module == Module.FINANCE -> "Conta: ${scope?.label?.lowercase() ?: "todas"}"
            openOnly -> "Mostrando em aberto • ver tudo"
            else -> "Mostrando tudo • ver em aberto"
        }
        val type = type
        val month = month
        val scope = scope
        val openOnly = openOnly || module == Module.FINANCE
        load({ query(type, month, scope, openOnly) }) { data ->
            summary.text = data.summary
            show(data.rows.map { (record, detail) -> row(record, detail) })
        }
    }

    private fun query(type: RecordType, month: YearMonth, scope: Scope?, openOnly: Boolean): Data {
        val all = app.database.records(type)
        val shown = when (module) {
            Module.FINANCE -> all.filter {
                (scope == null || it.scope == scope) && it.whenAt != null &&
                    YearMonth.from(Instant.ofEpochMilli(it.whenAt).atZone(zone)) == month
            }.sortedByDescending { it.whenAt }
            else -> if (openOnly) all.filter { it.isOpen } else all
        }
        val tasks = if (type == RecordType.PROJECT) app.database.records(RecordType.TASK) else emptyList()
        val summary = when (module) {
            Module.FINANCE -> Summaries.finance(all, month, zone, scope)
            Module.PLANNING -> app.conversation.summary(RoutineAction.DAY)
            Module.BUSINESS -> app.conversation.summary(RoutineAction.BUSINESS)
            Module.ROUTINES -> when {
                !app.reminders.canNotify -> "As notificações estão desativadas. Libere em Segurança."
                !app.reminders.isExact -> "Lembretes podem atrasar alguns minutos. Libere alarmes exatos em Segurança."
                else -> "Lembretes liberados neste aparelho."
            }
            else -> "${shown.size} registro(s)."
        }
        return Data(summary, shown.map { it to detail(it, tasks) })
    }

    private fun detail(record: Record, tasks: List<Record>): String = buildList {
        if (record.type == RecordType.TRANSACTION) {
            add((if (record.status == RecordType.EXPENSE) "− " else "+ ") + Summaries.money(record.amountCents))
        } else if (record.amountCents > 0) {
            add(Summaries.money(record.amountCents))
        }
        record.whenAt?.let { add(if (record.type.reminds) Summaries.moment(it, zone) else Summaries.date(it, zone)) }
        if (record.repeat != Repeat.NONE) add(record.repeat.label)
        if (record.group.isNotEmpty()) add(record.group)
        if (record.type == RecordType.TRANSACTION) add(record.scope.label)
        if (record.type == RecordType.PIECE) add("avaliações ${Integer.bitCount(record.reviews)}/3")
        if (record.type == RecordType.PROJECT) {
            val linked = tasks.filter { it.group.equals(record.title, ignoreCase = true) }
            add(if (linked.isEmpty()) "sem tarefas ligadas" else "tarefas ${linked.count { !it.isOpen }}/${linked.size}")
        }
        if (record.type == RecordType.NOTE && record.body.isNotEmpty()) add(record.body.take(80).replace('\n', ' '))
    }.joinToString(" • ")
}
