package com.mocriative.intelligence.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Spinner
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Creative
import com.mocriative.intelligence.core.CreativeReview
import com.mocriative.intelligence.core.CreativeRole
import com.mocriative.intelligence.core.Field
import com.mocriative.intelligence.core.Portuguese
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import com.mocriative.intelligence.core.Repeat
import com.mocriative.intelligence.core.RoutineAction
import com.mocriative.intelligence.core.Schedule
import com.mocriative.intelligence.core.Scope
import com.mocriative.intelligence.core.ScreenId
import com.mocriative.intelligence.core.Summaries
import com.mocriative.intelligence.core.Action
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Formulário único para todos os tipos de registro; mostra só os campos do tipo. */
class RecordEditor(private val host: Host, private val original: Record, private val onChange: () -> Unit) {
    private val app = host.app
    private val type = original.type
    private val zone = ZoneId.systemDefault()
    private val form = Form(host.activity)
    private var whenAt = original.whenAt
    private var reviews = original.reviews

    private lateinit var title: EditText
    private lateinit var body: EditText
    private lateinit var status: Spinner
    private var amount: EditText? = null
    private var group: AutoCompleteTextView? = null
    private var routine: Spinner? = null
    private var scope: Spinner? = null
    private var repeat: Spinner? = null
    private var whenButton: Button? = null
    private lateinit var dialog: AlertDialog

    fun show() {
        form.root.setPadding(form.dp(24), 0, form.dp(24), form.dp(8))
        title = form.input(if (type == RecordType.CLIENT) "Nome" else "Título", original.title)
        if (Field.AMOUNT in type.fields) {
            amount = form.input("Valor (R$)", plain(original.amountCents), InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
                .apply { keyListener = DigitsKeyListener.getInstance("0123456789.,") }
        }
        if (type == RecordType.ROUTINE) {
            routine = form.choice(type.groupLabel, RoutineAction.entries.map { it.label }, RoutineAction.of(original.group).ordinal)
        } else if (Field.GROUP in type.fields) {
            group = form.field(type.groupLabel, AutoCompleteTextView(host.activity)).apply {
                setText(original.group)
                contentDescription = type.groupLabel
                threshold = 1
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            suggest()
        }
        if (Field.SCOPE in type.fields) scope = form.choice("Conta", Scope.entries.map { it.label }, original.scope.ordinal)
        status = form.choice(if (type == RecordType.TRANSACTION) "Tipo" else "Situação", type.statuses, type.statuses.indexOf(original.status))
        if (Field.WHEN in type.fields) {
            whenButton = form.field(type.whenLabel, Button(host.activity, null, 0, R.style.MO_Button)).apply {
                minHeight = form.dp(48)
                setOnClickListener { pickDate() }
            }
            showWhen()
        }
        if (Field.REPEAT in type.fields) repeat = form.choice("Repetição", Repeat.entries.map { it.label }, original.repeat.ordinal)
        if (Field.REVIEWS in type.fields) {
            form.text("Avaliações de qualidade")
            CreativeReview.entries.forEach { review ->
                form.check("${review.label}: ${review.question}", reviews and review.bit != 0) { checked ->
                    reviews = if (checked) reviews or review.bit else reviews and review.bit.inv()
                }
            }
            form.button("Acionar equipe criativa") { collect()?.let(::chooseRole) }
        }
        val initial = original.body.ifEmpty { if (type == RecordType.PIECE && original.id == 0L) Creative.BRIEFING else "" }
        body = form.input(
            if (type == RecordType.PIECE) "Briefing" else "Detalhes", initial,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
        ).apply { minLines = 3 }

        val builder = AlertDialog.Builder(host.activity)
            .setTitle(type.label)
            .setView(ScrollView(host.activity).apply { addView(form.root) })
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
        if (original.id != 0L) builder.setNeutralButton("Excluir", null)
        dialog = builder.show()
        dialog.setCanceledOnTouchOutside(false)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            collect()?.let { record ->
                dialog.dismiss()
                app.conversation.save(record) { onChange() }
            }
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
            confirm(host.activity, "Excluir ${type.label.lowercase()}?", original.title, "Excluir") {
                dialog.dismiss()
                app.io({
                    app.database.deleteRecord(original.id)
                    app.database.log("${type.label}: registro excluído")
                    app.reminders.dismiss(original.id)
                    app.reminders.schedule()
                }) { onChange() }
            }
        }
    }

    private fun plain(cents: Long) = if (cents == 0L) "" else "%d,%02d".format(cents / 100, cents % 100)

    private fun suggest() = app.io({
        when (type) {
            RecordType.TASK -> app.database.records(RecordType.PROJECT).map { it.title }
            RecordType.PROPOSAL, RecordType.PIECE -> app.database.records(RecordType.CLIENT).map { it.title }
            RecordType.CLIENT -> emptyList()
            else -> app.database.groups(type)
        }
    }) { names -> group?.setAdapter(ArrayAdapter(host.activity, android.R.layout.simple_dropdown_item_1line, names)) }

    /** Lê o formulário; nulo se houver um campo inválido, já sinalizado. */
    private fun collect(): Record? {
        val name = title.text.toString().trim()
        if (name.isEmpty()) {
            title.error = "Preencha este campo"
            title.requestFocus()
            return null
        }
        val value = amount?.text?.toString().orEmpty().trim()
        val cents = if (value.isEmpty()) 0L else Portuguese.money(value)?.takeIf { it.rest.isEmpty() }?.cents ?: -1L
        if (cents < 0 || (type == RecordType.TRANSACTION && cents == 0L)) {
            amount?.error = "Informe um valor, como 49,90"
            amount?.requestFocus()
            return null
        }
        val chosen = Repeat.entries[repeat?.selectedItemPosition ?: 0]
        val at = when {
            type == RecordType.TRANSACTION -> whenAt ?: System.currentTimeMillis()
            type == RecordType.ROUTINE -> {
                val now = LocalDateTime.now()
                val start = whenAt?.let(::local) ?: now.toLocalDate().atTime(9, 0)
                if (chosen == Repeat.NONE && !start.isAfter(now)) {
                    host.toast("Escolha uma data futura ou uma repetição.")
                    return null
                }
                millis(Schedule.firstFrom(start, chosen, now))
            }
            else -> whenAt
        }
        val record = original.copy(
            title = name,
            body = body.text.toString(),
            status = type.statuses[status.selectedItemPosition],
            amountCents = cents,
            group = routine?.let { RoutineAction.entries[it.selectedItemPosition].label } ?: group?.text?.toString().orEmpty(),
            scope = Scope.entries[scope?.selectedItemPosition ?: 0],
            whenAt = at,
            repeat = chosen,
            reviews = reviews,
        )
        if (!record.canBe(record.status)) {
            host.toast("Conclua as três avaliações antes de aprovar ou entregar.")
            return null
        }
        return record
    }

    private fun local(millis: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
    private fun millis(at: LocalDateTime) = at.atZone(zone).toInstant().toEpochMilli()

    private fun showWhen() {
        whenButton?.text = whenAt?.let { if (type.reminds) Summaries.moment(it, zone) else Summaries.date(it, zone) } ?: "Escolher data"
    }

    private fun pickDate() {
        val start = whenAt?.let(::local) ?: LocalDateTime.now().plusHours(1).withMinute(0)
        val picker = DatePickerDialog(host.activity, { _, year, month, day ->
            val date = LocalDate.of(year, month + 1, day)
            if (type.reminds) pickTime(date, start.toLocalTime()) else choose(date.atTime(12, 0))
        }, start.year, start.monthValue - 1, start.dayOfMonth)
        if (whenAt != null && type != RecordType.TRANSACTION) {
            picker.setButton(AlertDialog.BUTTON_NEUTRAL, "Sem data") { _, _ -> choose(null) }
        }
        picker.show()
    }

    private fun pickTime(date: LocalDate, time: LocalTime) = TimePickerDialog(
        host.activity, { _, hour, minute -> choose(date.atTime(hour, minute)) }, time.hour, time.minute, true,
    ).show()

    private fun choose(at: LocalDateTime?) {
        whenAt = at?.let(::millis)
        showWhen()
    }

    private fun chooseRole(piece: Record) {
        AlertDialog.Builder(host.activity).setTitle("Equipe criativa")
            .setItems(CreativeRole.entries.map { it.label }.toTypedArray()) { _, index ->
                val prompt = Creative.prompt(piece, CreativeRole.entries[index])
                dialog.dismiss()
                app.conversation.save(piece) { onChange() }
                if (app.cloud.isReady) {
                    host.perform(Action.OpenScreen(ScreenId.CHAT))
                    app.conversation.send(prompt, direct = true)
                } else {
                    val clipboard = host.activity.getSystemService(ClipboardManager::class.java)
                    clipboard.setPrimaryClip(ClipData.newPlainText("Pedido criativo", prompt))
                    host.toast("IA não configurada. O pedido foi copiado: cole no ChatGPT, se quiser.")
                }
            }
            .setNegativeButton(R.string.cancel, null).show()
    }
}
