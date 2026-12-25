package com.mocriative.intelligence

import com.mocriative.intelligence.core.Action
import com.mocriative.intelligence.core.CommandContext
import com.mocriative.intelligence.core.CommandEngine
import com.mocriative.intelligence.core.Module
import com.mocriative.intelligence.core.Profile
import com.mocriative.intelligence.core.ProfileMode
import com.mocriative.intelligence.core.ScreenId
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandEngineTest {
    private val context =
        CommandContext("teste", Profile.LITE, ProfileMode.AUTO, LocalDateTime.of(2026, 12, 25, 9, 5))

    private fun reply(text: String) = CommandEngine.interpret(text, context)

    @Test
    fun `ignora acentos, caixa, espacos e pontuacao`() {
        listOf("relatório de situação", "RELATORIO DE SITUACAO", "  Relatório   de situação!! ").forEach {
            assertTrue(it, reply(it).text.contains("Versão teste"))
        }
    }

    @Test
    fun `preserva todos os comandos das duas versoes web`() {
        val original = listOf(
            "iniciar sistema", "ativar sistema", "relatório", "relatório de situação", "modo empresarial",
            "memória", "segurança", "analise a situação", "protocolo financeiro", "modo investigação",
        )
        original.forEach { assertTrue(it, !reply(it).text.contains("não reconhecido")) }
        assertEquals(Action.Activate, reply("Iniciar sistema").action)
        assertEquals(Action.Activate, reply("ativar sistema").action)
    }

    @Test
    fun `abre os 12 modulos pelo nome, com ou sem verbo`() {
        Module.entries.forEach {
            assertEquals(Action.OpenModule(it), reply("abrir ${it.title}").action)
            assertEquals(Action.OpenModule(it), reply("abra o módulo de ${it.title}").action)
        }
        assertEquals(Action.OpenModule(Module.FINANCE), reply("financas").action)
    }

    @Test
    fun `abre as telas`() {
        ScreenId.entries.forEach {
            assertEquals(Action.OpenScreen(it), reply("abrir ${it.title}").action)
        }
    }

    @Test
    fun `troca o perfil`() {
        assertEquals(Action.SetProfile(ProfileMode.AUTO), reply("perfil automático").action)
        assertEquals(Action.SetProfile(ProfileMode.LITE), reply("modo lite").action)
        assertEquals(Action.SetProfile(ProfileMode.PERFORMANCE), reply("Modo Performance").action)
    }

    @Test
    fun `informa hora e data`() {
        assertEquals("São 09:05, Senhor.", reply("que horas são?").text)
        assertEquals("Hoje é sexta-feira, 25 de dezembro de 2026.", reply("que dia é hoje?").text)
    }

    @Test
    fun `entrada desconhecida nao executa acao`() {
        listOf("oi", "abrir", "comprar tudo", "<img src=x onerror=alert(1)>", "!!!", "a".repeat(500)).forEach {
            assertNull(it, reply(it).action)
            assertTrue(it, reply(it).text.contains("não reconhecido"))
        }
    }
}
