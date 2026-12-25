package com.mocriative.intelligence.ui

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.Author
import com.mocriative.intelligence.core.CommandEngine
import com.mocriative.intelligence.core.Memory
import com.mocriative.intelligence.core.MemoryKind
import com.mocriative.intelligence.core.Proposal
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import com.mocriative.intelligence.voice.VoiceInput

class ChatScreen(host: Host, private val inflater: LayoutInflater, parent: ViewGroup) :
    Screen(host, inflater.inflate(R.layout.screen_chat, parent, false)), VoiceInput.Listener {

    private val app = host.app
    private val chat = app.chat
    private val conversation = app.conversation
    private val note = view.findViewById<TextView>(R.id.chat_note)
    private val input = view.findViewById<EditText>(R.id.chat_input)
    private val send = view.findViewById<Button>(R.id.chat_send)
    private val mic = view.findViewById<Button>(R.id.chat_mic)
    private val proposals = view.findViewById<LinearLayout>(R.id.chat_proposals)
    private val list = view.findViewById<ListView>(R.id.chat_list)
    private val adapter = MessageAdapter()
    private val voice = VoiceInput(host.activity, app, this)
    private var listening = false

    init {
        list.adapter = adapter
        list.emptyView = view.findViewById(R.id.chat_empty)
        list.setOnItemLongClickListener { _, _, position, _ ->
            chat.toList().getOrNull(position)?.let { options(it.text) }
            true
        }
        send.setOnClickListener { if (conversation.busy) conversation.cancel() else submit() }
        mic.setOnClickListener { if (voice.active) voice.finish() else host.withMicrophone { if (view.isAttachedToWindow) voice.start() } }
        view.findViewById<View>(R.id.chat_help).setOnClickListener { conversation.send("ajuda") }
        view.findViewById<View>(R.id.chat_clear).setOnClickListener {
            confirm(host.activity, "Limpar conversa?", "As mensagens serão apagadas. Registros e memórias continuam guardados.", "Limpar") {
                conversation.clear()
            }
        }
        input.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_SEND) submit()
            id == EditorInfo.IME_ACTION_SEND
        }
    }

    override fun onShow() {
        conversation.load()
        refresh()
    }

    override fun onHide() {
        if (voice.active) voice.cancel()
    }

    fun refresh() {
        adapter.notifyDataSetChanged()
        if (chat.size > 0) list.setSelection(chat.size - 1)
        note.setText(
            when {
                listening -> R.string.chat_listening
                conversation.busy -> R.string.chat_thinking
                app.cloud.isReady -> R.string.chat_note_ai
                else -> R.string.chat_note
            },
        )
        send.setText(if (conversation.busy) R.string.chat_stop else R.string.chat_send)
        mic.setText(if (listening) R.string.chat_stop else R.string.chat_mic)
        mic.isEnabled = !conversation.busy
        showProposals()
    }

    private fun submit() {
        val text = input.text.toString().trim()
        if (text.isEmpty() || conversation.busy) return
        input.text.clear()
        conversation.send(text)
    }

    private fun showProposals() {
        proposals.removeAllViews()
        // Uma por vez: não cobre a conversa na tela pequena do J2.
        val proposal = conversation.proposals.firstOrNull() ?: return
        val form = Form(host.activity)
        val count = conversation.proposals.size
        val text = when (proposal) {
            is Proposal.Save -> CommandEngine.confirmation(proposal.record)
            is Proposal.Remember -> "${proposal.memory.kind.label}: ${proposal.memory.text.take(200)}"
        }
        form.text((if (count > 1) "Sugestão (mais ${count - 1} depois): " else "Sugestão: ") + text).maxLines = 4
        form.buttons(
            host.activity.getString(R.string.save) to { conversation.accept(proposal) },
            host.activity.getString(R.string.ignore) to { conversation.reject(proposal) },
        )
        proposals.addView(form.root)
    }

    private fun options(text: String) {
        val actions = listOf<Pair<String, () -> Unit>>(
            "Copiar" to {
                host.activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Mensagem", text))
            },
            "Salvar como nota" to {
                RecordEditor(host, Record(type = RecordType.NOTE, title = text.lineSequence().first().take(60), body = text)) {}.show()
            },
            "Guardar na memória" to { MemoryEditor(host, Memory(kind = MemoryKind.FACT, text = text)) {}.show() },
            "Ouvir" to { app.voice.speak(text) },
            "Compartilhar" to { host.share(text) },
        )
        AlertDialog.Builder(host.activity)
            .setItems(actions.map { it.first }.toTypedArray()) { _, index -> actions[index].second() }.show()
    }

    // Voz

    override fun onListening(active: Boolean) {
        listening = active
        refresh()
    }

    override fun onPartial(text: String) {
        note.text = text
    }

    override fun onSpeech(text: String) = conversation.send(text, spoken = true)

    override fun onVoiceError(message: String) = host.toast(message)

    private inner class MessageAdapter : BaseAdapter() {
        private val gold = view.context.getColor(R.color.mo_gold)
        private val silver = view.context.getColor(R.color.mo_silver_light)

        override fun getCount() = chat.size
        override fun getItem(position: Int) = chat[position]
        override fun getItemId(position: Int) = chat[position].id
        override fun hasStableIds() = true

        override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
            val row = recycled ?: inflater.inflate(R.layout.item_message, parent, false)
            val message = chat[position]
            val name = "${message.author.label}: "
            val color = if (message.author == Author.SYSTEM) gold else silver
            row.findViewById<TextView>(R.id.message_text).text = SpannableString(name + message.text).apply {
                setSpan(StyleSpan(Typeface.BOLD), 0, name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(color), 0, name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            return row
        }
    }
}
