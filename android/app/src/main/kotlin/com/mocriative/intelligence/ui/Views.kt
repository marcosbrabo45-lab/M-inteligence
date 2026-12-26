package com.mocriative.intelligence.ui

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.mocriative.intelligence.R

/** Peças simples montadas em código, com os mesmos estilos dos layouts XML. */
class Form(val context: Context) {
    val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    fun dp(value: Int): Int = Math.round(value * context.resources.displayMetrics.density)

    fun <T : View> add(view: T, top: Int = 8): T {
        root.addView(view, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) })
        return view
    }

    fun text(value: CharSequence, style: Int = R.style.MO_Body): TextView =
        add(TextView(context, null, 0, style).apply { text = value })

    fun button(label: String, primary: Boolean = false, onClick: () -> Unit): Button = add(makeButton(label, primary, onClick))

    /** Botões lado a lado, com larguras iguais. */
    fun buttons(vararg items: Pair<String, () -> Unit>): List<Button> {
        val row = LinearLayout(context).apply { clipToPadding = false }
        val buttons = items.mapIndexed { index, (label, onClick) ->
            makeButton(label, false, onClick).also {
                // Reduz a letra em vez de partir palavras longas nas telas estreitas.
                it.maxLines = 1
                it.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, TypedValue.COMPLEX_UNIT_SP)
                row.addView(it, LinearLayout.LayoutParams(0, MATCH, 1f).apply { marginStart = if (index == 0) 0 else dp(8) })
            }
        }
        add(row)
        return buttons
    }

    private fun makeButton(label: String, primary: Boolean, onClick: () -> Unit): Button =
        Button(context, null, 0, if (primary) R.style.MO_Button_Primary else R.style.MO_Button).apply {
            text = label
            minHeight = dp(48)
            setOnClickListener { onClick() }
        }

    fun input(label: String, value: String = "", type: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES): EditText {
        val field = EditText(context).apply {
            inputType = type
            setText(value)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        return field(label, field)
    }

    fun <T : View> field(label: String, view: T): T {
        view.id = View.generateViewId()
        add(TextView(context).apply {
            labelFor = view.id // Leitores de tela anunciam o rótulo junto com o campo.
            text = label
            textSize = 12f
            setTextColor(context.getColor(R.color.mo_gold))
        }, top = 12)
        return add(view, top = 0)
    }

    fun choice(label: String, options: List<String>, selected: Int): Spinner = field(label, Spinner(context).apply {
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, options)
        setSelection(maxOf(selected, 0))
        minimumHeight = dp(48)
    })

    fun check(label: String, value: Boolean, onChange: (Boolean) -> Unit): CheckBox = add(CheckBox(context).apply {
        text = label
        isChecked = value
        minHeight = dp(48)
        setOnCheckedChangeListener { _, checked -> onChange(checked) }
    })

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}

fun confirm(context: Context, title: String, text: String, action: String, onConfirm: () -> Unit) {
    AlertDialog.Builder(context).setTitle(title).setMessage(text)
        .setNegativeButton(R.string.cancel, null)
        .setPositiveButton(action) { _, _ -> onConfirm() }
        .show()
}
