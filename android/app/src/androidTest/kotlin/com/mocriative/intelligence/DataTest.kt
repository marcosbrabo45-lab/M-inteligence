package com.mocriative.intelligence

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mocriative.intelligence.core.Author
import com.mocriative.intelligence.core.Memory
import com.mocriative.intelligence.core.MemoryKind
import com.mocriative.intelligence.core.Record
import com.mocriative.intelligence.core.RecordType
import com.mocriative.intelligence.core.Repeat
import com.mocriative.intelligence.core.Scope
import com.mocriative.intelligence.data.Backup
import com.mocriative.intelligence.data.ChatGptImport
import com.mocriative.intelligence.data.Database
import com.mocriative.intelligence.data.Vault
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DataTest {
    private val app: MoApp = ApplicationProvider.getApplicationContext()
    private val database = Database(app, null)

    @After
    fun close() = database.close()

    private val sample = Record(
        type = RecordType.TRANSACTION, title = "Gráfica São José", body = "Banner 100%", status = RecordType.EXPENSE,
        amountCents = 12_345, group = "Produção", scope = Scope.BUSINESS, whenAt = 1_000L,
    )

    @Test
    fun gravaBuscaEExcluiRegistros() {
        val id = database.save(sample)
        assertEquals(sample.copy(id = id), database.record(id)!!.copy(updatedAt = 0))
        assertEquals(1, database.searchRecords("grafica 100%").size)
        assertEquals(0, database.searchRecords("%").size - 1)
        assertEquals(0, database.searchRecords("' OR 1=1 --").size)
        database.deleteRecord(id)
        assertNull(database.record(id))
    }

    @Test
    fun atualizaIndiceDaMemoria() {
        val id = database.save(Memory(kind = MemoryKind.FACT, text = "Prefere reuniões à tarde"))
        assertEquals(1, database.searchMemories(listOf("reunioes")).size)
        database.save(Memory(id, MemoryKind.FACT, "Prefere manhãs"))
        assertEquals(0, database.searchMemories(listOf("reunioes")).size)
        assertEquals(1, database.searchMemories(listOf("manhas")).size)
        database.deleteMemory(id)
        assertEquals(0, database.searchMemories(listOf("manhas")).size)
    }

    @Test
    fun backupRestauraTudoSemDuplicar() {
        database.save(sample)
        database.save(Record(type = RecordType.ROUTINE, title = "Água", repeat = Repeat.DAILY, whenAt = 5L))
        database.save(Memory(kind = MemoryKind.DIRECTIVE, text = "Responda curto"))
        val file = ByteArrayOutputStream().also { Backup(database).write(it) }.toByteArray()
        assertEquals(Backup.Counts(0, 0), Backup(database).read(file.inputStream()))
        Database(app, null).use { other ->
            assertEquals(Backup.Counts(2, 1), Backup(other).read(file.inputStream()))
            fun plain(source: Database) = source.records().map { it.copy(id = 0, updatedAt = 0) }.toSet()
            assertEquals(plain(database), plain(other))
        }
    }

    @Test
    fun backupInvalidoNaoAlteraDados() {
        listOf("", "{}", "[]", "{\"records\":[{\"type\":\"TASK\",\"title\":\"x\"}]}", "{\"format\":\"mo-intelligence-backup\",\"records\":[").forEach {
            assertThrows(it, IOException::class.java) { Backup(database).read(it.byteInputStream()) }
        }
        assertEquals(0, database.records().size)
    }

    private val export = """[{"title":"Logo","current_node":"c","extra":{"a":[1]},"mapping":{
        "r":{"parent":null,"message":null},
        "a":{"parent":"r","message":{"author":{"role":"user"},"content":{"content_type":"text","parts":["Quero uma logo dourada"]}}},
        "b":{"parent":"a","message":{"author":{"role":"assistant"},"content":{"parts":["Versão descartada"]}}},
        "c":{"parent":"a","message":{"author":{"role":"assistant"},"content":{"parts":[{"image":1},"Versão final"]}}}}}]"""

    @Test
    fun importaExportacaoDoChatGptEmZipEJson() {
        val zip = ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes).use {
                it.putNextEntry(ZipEntry("user.json"))
                it.write("{}".toByteArray())
                it.putNextEntry(ZipEntry("conversations-000.json"))
                it.write(export.toByteArray())
                it.putNextEntry(ZipEntry("conversations-001.json"))
                it.write(export.replace("dourada", "prateada").toByteArray())
            }
        }.toByteArray()
        val result = ChatGptImport(database) {}.read(zip.inputStream())
        assertEquals(2, result.conversations)
        val text = database.searchMemories(listOf("dourada")).single().text
        assertTrue(text, text.contains("[Logo]") && text.contains("Versão final"))
        assertFalse(text, text.contains("descartada"))
        // Repetir a importação não duplica.
        assertEquals(0, ChatGptImport(database) {}.read(export.byteInputStream()).added)
        assertThrows(IOException::class.java) { ChatGptImport(database) {}.read("[{\"title\":".byteInputStream()) }
    }

    @Test
    fun conversaSobreviveNoBanco() {
        repeat(3) { database.addMessage(Author.USER, "m$it") }
        assertEquals(listOf("m1", "m2"), database.messages(2).map { it.text })
        database.clearMessages()
        assertEquals(0, database.messages(10).size)
    }

    @Test
    fun codigoDoServidorFicaCifrado() {
        val vault = Vault(app)
        vault.put("codigo-secreto")
        assertEquals("codigo-secreto", vault.get())
        val stored = app.getSharedPreferences("mo_vault", 0).all.values.joinToString()
        assertFalse(stored.contains("codigo-secreto"))
        vault.put("")
        assertEquals("", vault.get())
    }

    @Test
    fun rotinaVencidaAvancaETarefaNotificaUmaVez() {
        val now = System.currentTimeMillis()
        val routine = app.database.save(Record(type = RecordType.ROUTINE, title = "R", repeat = Repeat.DAILY, whenAt = now - 1_000))
        val task = app.database.save(Record(type = RecordType.TASK, title = "T", whenAt = now - 1_000))
        try {
            app.reminders.runDue(now)
            assertTrue(app.database.record(routine)!!.whenAt!! > now)
            assertEquals(now, app.database.record(task)!!.notifiedAt)
            app.reminders.runDue(now + 10)
            assertEquals(now, app.database.record(task)!!.notifiedAt)
            app.reminders.snooze(task)
            assertTrue(app.database.record(task)!!.whenAt!! > now)
            app.reminders.complete(task)
            assertFalse(app.database.record(task)!!.isOpen)
        } finally {
            app.database.deleteRecord(routine)
            app.database.deleteRecord(task)
            app.reminders.schedule()
        }
    }
}
