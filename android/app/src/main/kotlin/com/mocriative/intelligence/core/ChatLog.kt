package com.mocriative.intelligence.core

enum class Author(val label: String) { USER("Senhor"), SYSTEM("M.O.") }

/** [notice] marca avisos do aplicativo, como falhas de conexão: não são guardados nem enviados à IA. */
data class Message(val id: Long, val author: Author, val text: String, val notice: Boolean = false)

/** Trecho da conversa exibido na tela, com tamanho limitado pelo perfil. */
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

    fun toList(): List<Message> = items.toList()

    fun add(author: Author, text: String, notice: Boolean = false) {
        items.addLast(Message(nextId++, author, text, notice))
        trim()
    }

    fun clear() = items.clear()

    private fun trim() {
        while (items.size > limit) items.removeFirst()
    }
}
