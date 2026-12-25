package com.mocriative.intelligence

import com.mocriative.intelligence.core.Author
import com.mocriative.intelligence.core.BatteryMath
import com.mocriative.intelligence.core.BatteryResult
import com.mocriative.intelligence.core.BatterySample
import com.mocriative.intelligence.core.ChatLog
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.StartHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    @Test
    fun `mantem os 12 modulos na ordem original`() {
        assertEquals(
            listOf(
                "Assistente", "Planejamento", "Empresarial", "Finanças", "Pesquisa", "Memória",
                "Rotinas", "Segurança", "Criatividade", "Projetos", "Notas", "Diagnóstico",
            ),
            Module.entries.map { it.title },
        )
    }

    @Test
    fun `conversa descarta as mensagens mais antigas`() {
        val chat = ChatLog(20)
        repeat(50) { chat.add(Author.USER, "m$it") }
        assertEquals(20, chat.size)
        assertEquals("m30", chat[0].text)
        chat.limit = 5
        assertEquals("m45", chat[0].text)
        chat.clear()
        assertEquals(0, chat.size)
    }

    @Test
    fun `historico de abertura guarda dez medicoes`() {
        val history = (1L..12L).fold(StartHistory(emptyList())) { acc, value -> acc.plus(value * 100) }
        assertEquals(10, history.samples.size)
        assertEquals(1200L, history.last)
        assertEquals(1200L, history.worst)
        assertEquals(750L, history.average)
        assertEquals(history, StartHistory.decode(history.encode()))
        assertNull(StartHistory.decode("").last)
    }

    @Test
    fun `calcula consumo de bateria por hora`() {
        val result = BatteryMath.compare(BatterySample(80, 0), BatterySample(77, 90 * 60_000))
        assertEquals(BatteryResult.Drain(3, 90, 2.0), result)
    }

    @Test
    fun `descarta medicoes de bateria invalidas`() {
        val hour = 60 * 60_000L
        assertTrue(BatteryMath.compare(BatterySample(80, 0), BatterySample(79, 60_000)) is BatteryResult.Invalid)
        assertTrue(BatteryMath.compare(BatterySample(50, 0), BatterySample(60, hour)) is BatteryResult.Invalid)
        assertTrue(BatteryMath.compare(BatterySample(50, hour), BatterySample(40, 0)) is BatteryResult.Invalid)
    }
}
