package com.mocriative.intelligence.data

import android.util.JsonReader
import android.util.JsonToken
import com.mocriative.intelligence.core.Memory
import com.mocriative.intelligence.core.MemoryKind
import com.mocriative.intelligence.core.MemoryText
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Lê a exportação oficial do ChatGPT (.zip ou conversations*.json) em fluxo, uma conversa por vez.
 * Cada conversa vira trechos pesquisáveis do tipo Conhecimento. O formato não é documentado pela OpenAI,
 * por isso campos desconhecidos são ignorados.
 */
class ChatGptImport(private val database: Database, private val onProgress: (Int) -> Unit) {
    data class Result(val conversations: Int, val added: Int, val blocked: Int, val limited: Boolean)

    private class Node(val parent: String?, val role: String?, val text: String)

    private var conversations = 0
    private var added = 0
    private var blocked = 0
    private var limited = false

    @Throws(IOException::class)
    fun read(input: InputStream): Result {
        val stream = BufferedInputStream(input)
        stream.mark(4)
        val isZip = stream.read() == 'P'.code && stream.read() == 'K'.code
        stream.reset()
        try {
            if (isZip) zip(stream) else conversations(stream)
        } catch (error: IllegalStateException) {
            throw IOException("O arquivo não tem o formato esperado", error)
        }
        if (conversations == 0) throw IOException("Nenhuma conversa encontrada no arquivo")
        return Result(conversations, added, blocked, limited)
    }

    private fun zip(input: InputStream) {
        val zip = ZipInputStream(input)
        while (!limited) {
            val entry = zip.nextEntry ?: break
            val name = entry.name.substringAfterLast('/')
            if (name.startsWith("conversations") && name.endsWith(".json")) {
                // O leitor de JSON fecha o fluxo ao terminar; o .zip precisa continuar aberto.
                conversations(object : FilterInputStream(zip) {
                    override fun close() = Unit
                })
            }
        }
    }

    private fun conversations(input: InputStream) {
        val json = JsonReader(input.bufferedReader())
        json.beginArray()
        while (json.hasNext() && !limited) conversation(json)
    }

    private fun conversation(json: JsonReader) {
        var title = "Conversa"
        var current: String? = null
        val nodes = LinkedHashMap<String, Node>()
        json.beginObject()
        while (json.hasNext()) {
            when (json.nextName()) {
                "title" -> title = json.text() ?: title
                "current_node" -> current = json.text()
                "mapping" -> json.objectOrSkip { nodes[it] = node(json) }
                else -> json.skipValue()
            }
        }
        json.endObject()
        conversations++
        save(title, path(nodes, current))
        onProgress(conversations)
    }

    /** Segue só o ramo final da conversa, sem versões editadas ou regeneradas. */
    private fun path(nodes: Map<String, Node>, current: String?): List<Node> {
        if (current == null || current !in nodes) return nodes.values.toList()
        val items = ArrayList<Node>()
        val visited = HashSet<String>()
        var id: String? = current
        while (id != null && visited.add(id)) {
            val node = nodes[id] ?: break
            items += node
            id = node.parent
        }
        return items.asReversed()
    }

    private fun node(json: JsonReader): Node {
        var parent: String? = null
        var role: String? = null
        var text = ""
        json.objectOrSkip { name ->
            when (name) {
                "parent" -> parent = json.text()
                "message" -> json.objectOrSkip { field ->
                    when (field) {
                        "author" -> json.objectOrSkip { if (it == "role") role = json.text() else json.skipValue() }
                        "content" -> text = content(json)
                        else -> json.skipValue()
                    }
                }
                else -> json.skipValue()
            }
        }
        return Node(parent, role, text)
    }

    private fun content(json: JsonReader): String {
        val parts = StringBuilder()
        json.objectOrSkip { name ->
            if (name == "parts" && json.peek() == JsonToken.BEGIN_ARRAY) {
                json.beginArray()
                while (json.hasNext()) {
                    // Imagens e arquivos aparecem como objetos e não têm texto para importar.
                    if (json.peek() == JsonToken.STRING) parts.append(json.nextString()).append('\n') else json.skipValue()
                }
                json.endArray()
            } else {
                json.skipValue()
            }
        }
        return parts.toString().trim()
    }

    private fun save(title: String, nodes: List<Node>) {
        val items = ArrayList<Memory>()
        val chunk = StringBuilder()
        fun flush() {
            if (chunk.isNotBlank()) {
                items += Memory(kind = MemoryKind.KNOWLEDGE, text = "[$title]\n${chunk.trim()}", source = SOURCE)
            }
            chunk.setLength(0)
        }
        for (node in nodes) {
            val label = when (node.role) {
                "user" -> "Senhor"
                "assistant" -> "ChatGPT"
                else -> continue
            }
            if (node.text.isEmpty()) continue
            if (MemoryText.looksSecret(node.text)) {
                blocked++
                continue
            }
            for (part in "$label: ${node.text}\n".chunked(CHUNK)) {
                if (chunk.length + part.length > CHUNK) flush()
                chunk.append(part)
            }
        }
        flush()
        val room = MAX_ITEMS - database.countMemories(MemoryKind.KNOWLEDGE)
        if (items.size > room) limited = true
        added += database.importMemories(items.take(maxOf(room, 0)))
    }

    private fun JsonReader.text(): String? = if (peek() == JsonToken.STRING) {
        nextString()
    } else {
        skipValue()
        null
    }

    private inline fun JsonReader.objectOrSkip(field: (String) -> Unit) {
        if (peek() != JsonToken.BEGIN_OBJECT) {
            skipValue()
            return
        }
        beginObject()
        while (hasNext()) field(nextName())
        endObject()
    }

    companion object {
        const val SOURCE = "chatgpt"
        const val MAX_ITEMS = 10_000
        private const val CHUNK = 1_500
    }
}
