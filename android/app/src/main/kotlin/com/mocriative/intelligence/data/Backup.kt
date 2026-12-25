package com.mocriative.intelligence.data

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import com.mocriative.intelligence.core.Memory
import com.mocriative.intelligence.core.MemoryKind
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import com.mocriative.intelligence.core.Repeat
import com.mocriative.intelligence.core.Scope
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Cópia de segurança em JSON, lida e escrita em fluxo para caber na RAM do J2. Não inclui o código do servidor. */
class Backup(private val database: Database) {
    data class Counts(val records: Int, val memories: Int)

    fun write(output: OutputStream): Counts {
        val records = database.records()
        var memories = 0
        JsonWriter(output.bufferedWriter()).use { json ->
            json.beginObject().name("format").value(FORMAT).name("version").value(1)
            json.name("records").beginArray()
            for (record in records) {
                json.beginObject()
                    .name("type").value(record.type.name).name("title").value(record.title).name("body").value(record.body)
                    .name("status").value(record.status).name("amount").value(record.amountCents)
                    .name("group").value(record.group).name("scope").value(record.scope.name)
                    .name("when").value(record.whenAt).name("repeat").value(record.repeat.name)
                    .name("reviews").value(record.reviews).name("notified").value(record.notifiedAt)
                    .endObject()
            }
            json.endArray().name("memories").beginArray()
            for (kind in MemoryKind.entries) {
                for (memory in database.memories(kind, Int.MAX_VALUE)) {
                    json.beginObject().name("kind").value(memory.kind.name).name("text").value(memory.text)
                        .name("source").value(memory.source).endObject()
                    memories++
                }
            }
            json.endArray().endObject()
        }
        return Counts(records.size, memories)
    }

    /** Acrescenta o conteúdo do backup. Registros idênticos aos existentes são ignorados. */
    @Throws(IOException::class)
    fun read(input: InputStream): Counts {
        val records = ArrayList<Record>()
        val memories = ArrayList<Memory>()
        var valid = false
        try {
            JsonReader(input.bufferedReader()).use { json ->
                json.beginObject()
                while (json.hasNext()) {
                    when (json.nextName()) {
                        "format" -> valid = json.nextString() == FORMAT
                        "records" -> json.array { record(json)?.let(records::add) }
                        "memories" -> json.array { memory(json)?.let(memories::add) }
                        else -> json.skipValue()
                    }
                }
                json.endObject()
            }
        } catch (error: IllegalStateException) {
            throw IOException("Arquivo inválido", error)
        } catch (error: NumberFormatException) {
            throw IOException("Arquivo inválido", error)
        }
        if (!valid) throw IOException("O arquivo não é um backup do M.O. Intelligence")

        fun key(record: Record) = record.copy(id = 0, updatedAt = 0, notifiedAt = 0)
        val known = database.records().mapTo(HashSet(), ::key)
        val added = records.map { it.sanitized() }.filter { known.add(key(it)) }
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            added.forEach { database.save(it) }
            val count = Counts(added.size, database.importMemories(memories))
            db.setTransactionSuccessful()
            return count
        } finally {
            db.endTransaction()
        }
    }

    private fun record(json: JsonReader): Record? {
        val text = HashMap<String, String>()
        json.fields { text[it] = json.nextString() }
        val type = RecordType.entries.firstOrNull { it.name == text["type"] } ?: return null
        val title = text["title"].orEmpty()
        if (title.isBlank()) return null
        return Record(
            type = type,
            title = title,
            body = text["body"].orEmpty(),
            status = text["status"].orEmpty(),
            amountCents = text["amount"]?.toLong() ?: 0,
            group = text["group"].orEmpty(),
            scope = Scope.entries.firstOrNull { it.name == text["scope"] } ?: Scope.PERSONAL,
            whenAt = text["when"]?.toLong(),
            repeat = Repeat.entries.firstOrNull { it.name == text["repeat"] } ?: Repeat.NONE,
            reviews = text["reviews"]?.toInt() ?: 0,
            notifiedAt = text["notified"]?.toLong() ?: 0,
        )
    }

    private fun memory(json: JsonReader): Memory? {
        val text = HashMap<String, String>()
        json.fields { text[it] = json.nextString() }
        val kind = MemoryKind.entries.firstOrNull { it.name == text["kind"] } ?: return null
        val content = text["text"].orEmpty()
        return if (content.isBlank()) null else Memory(kind = kind, text = content, source = text["source"] ?: "backup")
    }

    private inline fun JsonReader.array(item: () -> Unit) {
        beginArray()
        while (hasNext()) item()
        endArray()
    }

    private inline fun JsonReader.fields(value: (String) -> Unit) {
        beginObject()
        while (hasNext()) {
            val name = nextName()
            if (peek() == JsonToken.NULL) skipValue() else value(name)
        }
        endObject()
    }

    private companion object {
        const val FORMAT = "mo-intelligence-backup"
    }
}
