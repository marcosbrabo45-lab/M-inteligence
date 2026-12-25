package com.mocriative.intelligence.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.mocriative.intelligence.core.Author
import com.mocriative.intelligence.core.Memory
import com.mocriative.intelligence.core.MemoryKind
import com.mocriative.intelligence.core.Message
import com.mocriative.intelligence.core.Portuguese
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import com.mocriative.intelligence.core.Repeat
import com.mocriative.intelligence.core.Scope

/** Armazenamento privado do aplicativo. Todas as consultas usam parâmetros, nunca texto concatenado. */
// AutoCloseable é declarado aqui porque o SQLiteOpenHelper só o implementa a partir do Android 10.
class Database(context: Context, name: String? = "mo.db") : SQLiteOpenHelper(context, name, null, VERSION), AutoCloseable {

    override fun onConfigure(db: SQLiteDatabase) {
        // Protege contra perda de dados se o processo for encerrado durante uma gravação.
        if (!db.isReadOnly) db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE records(
                id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL,
                status TEXT NOT NULL, amount INTEGER NOT NULL, grp TEXT NOT NULL, scope TEXT NOT NULL,
                when_at INTEGER, repeat TEXT NOT NULL, reviews INTEGER NOT NULL, notified_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL, folded TEXT NOT NULL)""",
        )
        db.execSQL("CREATE INDEX records_type ON records(type, status)")
        db.execSQL("CREATE INDEX records_when ON records(when_at)")
        db.execSQL(
            """CREATE TABLE memories(
                id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, text TEXT NOT NULL,
                source TEXT NOT NULL, updated_at INTEGER NOT NULL)""",
        )
        db.execSQL("CREATE INDEX memories_kind ON memories(kind)")
        db.execSQL("CREATE VIRTUAL TABLE memories_fts USING fts4(folded)")
        db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, author TEXT NOT NULL, text TEXT NOT NULL, at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE log(id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, at INTEGER NOT NULL)")
    }

    // Versões futuras acrescentam migrações aqui; nunca se apagam tabelas em uma atualização.
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    // Registros

    fun save(record: Record, now: Long = System.currentTimeMillis()): Long {
        val clean = record.sanitized()
        require(clean.title.isNotEmpty()) { "Registro sem título" }
        val values = ContentValues().apply {
            put("type", clean.type.name)
            put("title", clean.title)
            put("body", clean.body)
            put("status", clean.status)
            put("amount", clean.amountCents)
            put("grp", clean.group)
            put("scope", clean.scope.name)
            put("when_at", clean.whenAt)
            put("repeat", clean.repeat.name)
            put("reviews", clean.reviews)
            put("notified_at", clean.notifiedAt)
            put("updated_at", now)
            put("folded", Portuguese.fold("${clean.title} ${clean.group} ${clean.body}"))
        }
        if (clean.id == 0L) return writableDatabase.insertOrThrow("records", null, values)
        writableDatabase.update("records", values, "id=?", arrayOf(clean.id.toString()))
        return clean.id
    }

    fun record(id: Long): Record? = records("id=?", arrayOf(id.toString()), "id").firstOrNull()

    fun records(vararg types: RecordType): List<Record> {
        if (types.isEmpty()) return records(null, null, "id")
        val marks = types.joinToString(",") { "?" }
        return records("type IN ($marks)", types.map { it.name }.toTypedArray(), "when_at IS NULL, when_at, id DESC")
    }

    fun openReminders(): List<Record> = records(RecordType.TASK, RecordType.ROUTINE).filter { it.isOpen && it.whenAt != null }

    fun deleteRecord(id: Long) {
        writableDatabase.delete("records", "id=?", arrayOf(id.toString()))
    }

    fun searchRecords(query: String): List<Record> {
        val words = Portuguese.fold(query).split(' ').filter { it.isNotBlank() }.take(6)
        if (words.isEmpty()) return emptyList()
        // instr evita que % e _ digitados pelo usuário virem curingas.
        val where = words.joinToString(" AND ") { "instr(folded, ?) > 0" }
        return records(where, words.toTypedArray(), "updated_at DESC", "100")
    }

    fun groups(type: RecordType): List<String> = readableDatabase.rawQuery(
        "SELECT grp, COUNT(*) c FROM records WHERE type=? AND grp<>'' GROUP BY grp ORDER BY c DESC LIMIT 30", arrayOf(type.name),
    ).use { cursor -> cursor.map { getString(0) } }

    private fun records(where: String?, args: Array<String>?, order: String, limit: String? = null): List<Record> =
        readableDatabase.query("records", null, where, args, null, null, order, limit).use { cursor ->
            cursor.map {
                val type = enumOr(string("type"), RecordType.NOTE)
                Record(
                    id = long("id"),
                    type = type,
                    title = string("title"),
                    body = string("body"),
                    status = string("status"),
                    amountCents = long("amount"),
                    group = string("grp"),
                    scope = enumOr(string("scope"), Scope.PERSONAL),
                    whenAt = getColumnIndexOrThrow("when_at").let { if (isNull(it)) null else getLong(it) },
                    repeat = enumOr(string("repeat"), Repeat.NONE),
                    reviews = long("reviews").toInt(),
                    notifiedAt = long("notified_at"),
                    updatedAt = long("updated_at"),
                )
            }
        }

    // Memória

    fun save(memory: Memory, now: Long = System.currentTimeMillis()): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("kind", memory.kind.name)
            put("text", memory.text.trim())
            put("source", memory.source)
            put("updated_at", now)
        }
        db.beginTransaction()
        try {
            val id = if (memory.id == 0L) {
                db.insertOrThrow("memories", null, values)
            } else {
                db.update("memories", values, "id=?", arrayOf(memory.id.toString()))
                db.delete("memories_fts", "docid=?", arrayOf(memory.id.toString()))
                memory.id
            }
            db.insertOrThrow("memories_fts", null, ContentValues().apply {
                put("docid", id)
                put("folded", Portuguese.fold(memory.text))
            })
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    /** Importa em lotes e ignora textos idênticos já guardados. Devolve quantos entraram. */
    fun importMemories(items: List<Memory>): Int {
        val db = writableDatabase
        var added = 0
        db.beginTransaction()
        try {
            for (item in items) {
                val exists = db.rawQuery("SELECT 1 FROM memories WHERE text=? LIMIT 1", arrayOf(item.text.trim())).use { it.moveToFirst() }
                if (!exists) {
                    save(item.copy(id = 0))
                    added++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return added
    }

    fun memories(kind: MemoryKind, limit: Int = 200): List<Memory> = readableDatabase.query(
        "memories", null, "kind=?", arrayOf(kind.name), null, null, "updated_at DESC, id DESC", limit.toString(),
    ).use { it.memories() }

    fun countMemories(kind: MemoryKind): Int = count("memories", "kind=?", kind.name)

    /** Candidatas pelo índice de texto; a ordem final é dada por `Assistant.rank`. */
    fun searchMemories(terms: List<String>, limit: Int = 200): List<Memory> {
        val query = terms.filter { it.all(Char::isLetterOrDigit) }.joinToString(" OR ") { "$it*" }
        if (query.isEmpty()) return emptyList()
        return readableDatabase.rawQuery(
            """SELECT m.* FROM memories_fts f JOIN memories m ON m.id=f.docid
                WHERE memories_fts MATCH ? ORDER BY m.updated_at DESC LIMIT $limit""",
            arrayOf(query),
        ).use { it.memories() }
    }

    fun deleteMemory(id: Long) {
        writableDatabase.delete("memories", "id=?", arrayOf(id.toString()))
        writableDatabase.delete("memories_fts", "docid=?", arrayOf(id.toString()))
    }

    fun deleteMemories(kind: MemoryKind) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM memories_fts WHERE docid IN (SELECT id FROM memories WHERE kind=?)", arrayOf(kind.name))
            db.delete("memories", "kind=?", arrayOf(kind.name))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun Cursor.memories(): List<Memory> = map {
        Memory(long("id"), enumOr(string("kind"), MemoryKind.FACT), string("text"), string("source"), long("updated_at"))
    }

    // Conversa e histórico

    fun addMessage(author: Author, text: String) {
        writableDatabase.insertOrThrow("messages", null, ContentValues().apply {
            put("author", author.name)
            put("text", text)
            put("at", System.currentTimeMillis())
        })
        writableDatabase.execSQL("DELETE FROM messages WHERE id <= (SELECT MAX(id) FROM messages) - $MAX_MESSAGES")
    }

    fun messages(limit: Int): List<Message> = readableDatabase.query(
        "messages", null, null, null, null, null, "id DESC", limit.toString(),
    ).use { cursor -> cursor.map { Message(long("id"), enumOr(string("author"), Author.SYSTEM), string("text")) } }.asReversed()

    fun clearMessages() {
        writableDatabase.delete("messages", null, null)
    }

    /** Histórico de ações relevantes, sem o conteúdo dos registros. */
    fun log(text: String) {
        writableDatabase.insertOrThrow("log", null, ContentValues().apply {
            put("text", text)
            put("at", System.currentTimeMillis())
        })
        writableDatabase.execSQL("DELETE FROM log WHERE id <= (SELECT MAX(id) FROM log) - $MAX_LOG")
    }

    fun logs(limit: Int = 30): List<Pair<Long, String>> = readableDatabase.query(
        "log", null, null, null, null, null, "id DESC", limit.toString(),
    ).use { cursor -> cursor.map { long("at") to string("text") } }

    fun wipe() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            listOf("records", "memories", "memories_fts", "messages", "log").forEach { db.delete(it, null, null) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        db.execSQL("VACUUM")
    }

    private fun count(table: String, where: String, arg: String): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $table WHERE $where", arrayOf(arg)).use {
            it.moveToFirst()
            it.getInt(0)
        }

    private inline fun <T> Cursor.map(read: Cursor.() -> T): List<T> {
        val items = ArrayList<T>(count)
        while (moveToNext()) items += read()
        return items
    }

    private fun Cursor.string(name: String): String = getString(getColumnIndexOrThrow(name))
    private fun Cursor.long(name: String): Long = getLong(getColumnIndexOrThrow(name))

    private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        const val VERSION = 1
        const val MAX_MESSAGES = 500
        const val MAX_LOG = 200
    }
}
