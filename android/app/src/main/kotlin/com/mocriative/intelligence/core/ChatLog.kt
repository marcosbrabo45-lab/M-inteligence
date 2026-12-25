package com.mocriative.intelligence.core

enum class Author(val label: String) { USER("Senhor"), SYSTEM("M.O.") }

data class Message(val id: Long, val author: Author, val text: String)

/** Conversa temporária, mantida só na memória do processo e com tamanho limitado. */
class ChatLog(limit: Int) {
    private val items = ArrayDeque<Message>()
    private var nextId = 0L

    var limit: Int = limit
        set(value) {
            field = value
            trim()
        }

    val size: Int get() = items.size

    operator fun get(index: Int): Message = items[index]

    fun add(author: Author, text: String) {
        items.addLast(Message(nextId++, author, text))
        trim()
    }

    fun clear() = items.clear()

    private fun trim() {
        while (items.size > limit) items.removeFirst()
    }
}
