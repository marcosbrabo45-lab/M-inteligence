package com.mocriative.intelligence.data

import android.content.Intent
import android.net.Uri
import com.mocriative.intelligence.MoApp
import com.mocriative.intelligence.core.MemoryText
import java.io.BufferedInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate

/** Importação e cópia de segurança pelo seletor de arquivos do Android, sem permissão de armazenamento. */
class Transfers(private val app: MoApp) {
    enum class Kind(val mime: String) { IMPORT("*/*"), BACKUP("application/json"), RESTORE("*/*") }

    fun intent(kind: Kind): Intent {
        val action = if (kind == Kind.BACKUP) Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT
        return Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(kind.mime).apply {
            if (kind == Kind.BACKUP) putExtra(Intent.EXTRA_TITLE, "mo-intelligence-${LocalDate.now()}.json")
        }
    }

    /** Usa a fila de rede: uma importação longa não pode segurar a fila dos lembretes. */
    fun run(kind: Kind, uri: Uri, onProgress: (String) -> Unit, onDone: (String) -> Unit) = app.network.execute {
        val message = try {
            when (kind) {
                Kind.BACKUP -> backup(uri)
                Kind.RESTORE -> restore(uri)
                Kind.IMPORT -> open(uri).use { import(it) { text -> app.ui { onProgress(text) } } }
            }
        } catch (error: IOException) {
            "Não foi possível concluir: ${error.message ?: "arquivo ilegível"}."
        } catch (_: SecurityException) {
            "O Android não permitiu abrir este arquivo."
        }
        app.ui { onDone(message) }
    }

    private fun open(uri: Uri): InputStream =
        app.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("arquivo indisponível")

    private fun backup(uri: Uri): String {
        val output = app.contentResolver.openOutputStream(uri, "wt") ?: throw FileNotFoundException("arquivo indisponível")
        val counts = Backup(app.database).write(output)
        app.database.log("Cópia de segurança salva")
        return "Cópia salva: ${counts.records} registro(s) e ${counts.memories} memória(s)."
    }

    private fun restore(uri: Uri): String {
        val counts = open(uri).use { Backup(app.database).read(it) }
        app.database.log("Cópia de segurança restaurada")
        app.background.execute { app.reminders.schedule() }
        return "Restaurado: ${counts.records} registro(s) e ${counts.memories} memória(s) novos."
    }

    private fun import(input: InputStream, progress: (String) -> Unit): String {
        val stream = BufferedInputStream(input)
        if (isExport(stream)) {
            val result = ChatGptImport(app.database) { count -> if (count % 10 == 0) progress("$count conversas lidas…") }.read(stream)
            app.database.log("Conversas do ChatGPT importadas")
            return "${result.conversations} conversa(s) lida(s), ${result.added} trecho(s) guardado(s)" +
                (if (result.blocked > 0) ", ${result.blocked} mensagem(ns) ignorada(s) por parecer conter senha" else "") +
                (if (result.limited) ". O limite de ${ChatGptImport.MAX_ITEMS} trechos foi atingido" else "") + "."
        }
        val text = stream.bufferedReader().use { reader ->
            val buffer = CharArray(MAX_TEXT)
            var size = 0
            while (size < MAX_TEXT) {
                val count = reader.read(buffer, size, MAX_TEXT - size)
                if (count < 0) break
                size += count
            }
            String(buffer, 0, size)
        }
        if (text.trimStart().startsWith("{")) throw IOException("para uma cópia de segurança, use Restaurar em Segurança")
        if ('\u0000' in text) throw IOException("este tipo de arquivo não é aceito; use .zip, .json, .txt ou .md")
        val result = MemoryText.parse(text, "arquivo")
        val added = app.database.importMemories(result.items)
        app.database.log("Memórias importadas de arquivo")
        return describe(added, result.items.size - added, result.blocked)
    }

    /** Um .zip ou uma lista JSON de objetos. Uma linha "[DIRETRIZ] …" também começa com colchete, mas é texto. */
    private fun isExport(stream: BufferedInputStream): Boolean {
        stream.mark(PEEK)
        val bytes = ByteArray(PEEK)
        val size = maxOf(stream.read(bytes), 0)
        stream.reset()
        val start = String(bytes, 0, size, Charsets.ISO_8859_1)
        return start.startsWith("PK") || Regex("^\\s*\\[\\s*\\{").containsMatchIn(start)
    }

    companion object {
        private const val PEEK = 64
        private const val MAX_TEXT = 1_000_000

        fun describe(added: Int, repeated: Int, blocked: Int): String = "$added item(ns) guardado(s)" +
            (if (repeated > 0) ", $repeated já existia(m)" else "") +
            (if (blocked > 0) ", $blocked ignorado(s) por parecer conter senha" else "") + "."
    }
}
