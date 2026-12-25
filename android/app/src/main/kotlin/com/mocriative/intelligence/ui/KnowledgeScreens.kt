package com.mocriative.intelligence.ui

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ScrollView
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Assistant
import com.mocriative.intelligence.core.Memory
import com.mocriative.intelligence.core.MemoryKind
import com.mocriative.intelligence.core.MemoryText
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.data.Transfers

private const val MULTILINE =
    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES

class MemoryEditor(private val host: Host, private val original: Memory, private val onChange: () -> Unit) {
    fun show() {
        val form = Form(host.activity)
        form.root.setPadding(form.dp(24), 0, form.dp(24), 0)
        val kind = form.choice("Tipo", MemoryKind.entries.map { it.label }, original.kind.ordinal)
        val text = form.input("Texto", original.text, MULTILINE).apply { minLines = 3 }
        val builder = AlertDialog.Builder(host.activity).setTitle(R.string.home_memory)
            .setView(ScrollView(host.activity).apply { addView(form.root) })
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
        if (original.id != 0L) {
            builder.setNeutralButton("Excluir") { _, _ -> host.app.io({ host.app.database.deleteMemory(original.id) }) { onChange() } }
        }
        val dialog = builder.show()
        dialog.setCanceledOnTouchOutside(false)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val value = text.text.toString().trim()
            when {
                value.isEmpty() -> text.error = "Preencha este campo"
                MemoryText.looksSecret(value) -> text.error = "Não guarde senhas ou chaves aqui"
                else -> {
                    dialog.dismiss()
                    val memory = original.copy(kind = MemoryKind.entries[kind.selectedItemPosition], text = value)
                    host.app.io({ host.app.database.save(memory) }) { onChange() }
                }
            }
        }
    }
}

/** Módulo Memória: três listas, edição e importação. */
class MemoryScreen(host: Host, inflater: LayoutInflater, parent: ViewGroup) :
    ModuleScreen(host, Module.MEMORY, inflater, parent) {

    private var kind = MemoryKind.DIRECTIVE
    private val summary = header.text("")
    private val tabs = header.buttons(*MemoryKind.entries.map { item -> item.label to { kind = item; reload() } }.toTypedArray())

    init {
        header.button("Adicionar", primary = true) { MemoryEditor(host, Memory(kind = kind, text = ""), ::reload).show() }
        header.buttons(
            "Trazer do ChatGPT" to ::importDialog,
            "Importar arquivo" to { host.transfer(Transfers.Kind.IMPORT) },
        )
    }

    override fun reload() {
        val kind = kind
        tabs.forEachIndexed { index, button -> button.isSelected = index == kind.ordinal }
        load({ app.database.memories(kind) to app.database.countMemories(kind) }) { (items, total) ->
            summary.text = when {
                total == 0 -> "${kind.label}: nenhum item."
                total > items.size -> "${kind.label}: $total itens. Mostrando os ${items.size} mais recentes; use Pesquisa para os demais."
                else -> "${kind.label}: $total item(ns)."
            }
            show(items.map { memory ->
                Row(memory.text.take(240), "origem: ${memory.source}", onClick = { MemoryEditor(host, memory, ::reload).show() })
            })
        }
    }

    private fun importDialog() {
        val form = Form(host.activity)
        form.root.setPadding(form.dp(24), 0, form.dp(24), 0)
        form.text("1. Copie o pedido e envie ao ChatGPT.\n2. Copie a resposta dele.\n3. Cole abaixo e importe.")
        form.button("Copiar pedido") {
            host.activity.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Pedido", MemoryText.REQUEST))
            host.toast("Pedido copiado.")
        }
        val text = form.input("Resposta do ChatGPT", "", MULTILINE).apply {
            minLines = 4
            maxLines = 8
        }
        val dialog = AlertDialog.Builder(host.activity).setTitle("Trazer do ChatGPT")
            .setView(ScrollView(host.activity).apply { addView(form.root) })
            .setNegativeButton(R.string.close, null)
            .setPositiveButton("Importar", null).show()
        dialog.setCanceledOnTouchOutside(false)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val result = MemoryText.parse(text.text.toString(), "chatgpt")
            if (result.items.isEmpty()) {
                text.error = "Cole a resposta do ChatGPT"
            } else {
                dialog.dismiss()
                app.io({ app.database.importMemories(result.items) }) { added ->
                    host.toast(Transfers.describe(added, result.items.size - added, result.blocked))
                    reload()
                }
            }
        }
    }
}

/** Módulo Pesquisa: busca local e, se o usuário quiser, abre o navegador. */
class ResearchScreen(host: Host, inflater: LayoutInflater, parent: ViewGroup) :
    ModuleScreen(host, Module.RESEARCH, inflater, parent) {

    private val field = header.input("O que procurar").apply { imeOptions = EditorInfo.IME_ACTION_SEARCH }

    init {
        header.buttons("Buscar aqui" to ::reload, "Buscar na internet" to ::openBrowser)
        field.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) reload()
            action == EditorInfo.IME_ACTION_SEARCH
        }
    }

    fun search(query: String) {
        field.setText(query)
        reload()
    }

    override fun reload() {
        val query = field.text.toString().trim()
        if (query.isEmpty()) {
            show(emptyList())
            return
        }
        load({
            val terms = Assistant.terms(query)
            app.database.searchRecords(query) to Assistant.rank(app.database.searchMemories(terms), terms, 30)
        }) { (records, memories) ->
            show(
                records.map { row(it, it.type.label + if (it.group.isEmpty()) "" else " • ${it.group}") } +
                    memories.map { memory ->
                        Row(memory.text.take(240), memory.kind.label, onClick = { MemoryEditor(host, memory, ::reload).show() })
                    },
            )
        }
    }

    private fun openBrowser() {
        val query = field.text.toString().trim()
        if (query.isEmpty()) return
        val address = Uri.parse("https://www.google.com/search").buildUpon().appendQueryParameter("q", query).build()
        try {
            host.activity.startActivity(Intent(Intent.ACTION_VIEW, address))
        } catch (_: ActivityNotFoundException) {
            host.toast("Nenhum navegador encontrado.")
        }
    }
}
