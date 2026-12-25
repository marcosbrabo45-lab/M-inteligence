package com.mocriative.intelligence.ui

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
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import com.mocriative.intelligence.BuildConfig
import com.mocriative.intelligence.R
import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.Author
import com.mocriative.intelligence.core.CommandContext
import com.mocriative.intelligence.core.CommandEngine
import java.time.LocalDateTime

class ChatScreen(host: Host, private val inflater: LayoutInflater, parent: ViewGroup) :
    Screen(host, inflater.inflate(R.layout.screen_chat, parent, false)) {

    private val chat = host.app.chat
    private val input = view.findViewById<EditText>(R.id.chat_input)
    private val list = view.findViewById<ListView>(R.id.chat_list)
    private val adapter = MessageAdapter()

    init {
        list.adapter = adapter
        list.emptyView = view.findViewById(R.id.chat_empty)
        view.findViewById<View>(R.id.chat_send).setOnClickListener { submit() }
        view.findViewById<View>(R.id.chat_help).setOnClickListener { answer("ajuda") }
        view.findViewById<View>(R.id.chat_clear).setOnClickListener {
            host.perform(Action.ClearChat)
        }
        input.setOnEditorActionListener { _, id, event ->
            val send = id == EditorInfo.IME_ACTION_SEND || (event != null && event.action == 0)
            if (send) submit()
            send || event != null
        }
    }

    override fun onShow() = refresh()

    fun refresh() {
        adapter.notifyDataSetChanged()
        if (chat.size > 0) list.setSelection(chat.size - 1)
    }

    private fun submit() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        input.text.clear()
        answer(text)
    }

    private fun answer(text: String) {
        val app = host.app
        val reply = CommandEngine.interpret(
            text,
            CommandContext(BuildConfig.VERSION_NAME, app.decision.profile, app.settings.mode, LocalDateTime.now()),
        )
        chat.add(Author.USER, text)
        chat.add(Author.SYSTEM, reply.text)
        refresh()
        reply.action?.let { if (it != Action.Activate) host.perform(it) else activate() }
    }

    private fun activate() {
        host.app.systemActive = true
        host.showStatus()
    }

    private inner class MessageAdapter : BaseAdapter() {
        private val gold = view.context.getColor(R.color.mo_gold)
        private val silver = view.context.getColor(R.color.mo_silver_light)

        override fun getCount() = chat.size
        override fun getItem(position: Int) = chat[position]
        override fun getItemId(position: Int) = chat[position].id
        override fun hasStableIds() = true
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) = false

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
