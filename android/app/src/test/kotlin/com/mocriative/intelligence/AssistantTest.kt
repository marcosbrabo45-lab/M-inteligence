package com.mocriative.intelligence

import com.mocriative.intelligence.cloud.CloudClient
import com.mocriative.intelligence.core.*
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AssistantTest {
    private val now = LocalDateTime.of(2026, 12, 25, 10, 0) // Sexta-feira.
    private val zone = ZoneId.of("America/Sao_Paulo")
    private fun at(text: String) = LocalDateTime.parse(text)
    private fun millis(text: String) = at(text).atZone(zone).toInstant().toEpochMilli()
    private fun record(text: String) = Drafts.record(text, now, zone)

    @Test
    fun entendeDatasEHorarios() {
        val cases = mapOf(
            "ligar para o João amanhã às 9h" to ("2026-12-26T09:00" to "ligar para o João"),
            "reunião hoje às 3 da tarde" to ("2026-12-25T15:00" to "reunião"),
            "reunião às 15:30" to ("2026-12-25T15:30" to "reunião"),
            "tomar remédio às 8h" to ("2026-12-26T08:00" to "tomar remédio"),
            "pagar a luz dia 10" to ("2027-01-10T09:00" to "pagar a luz"),
            "entrega em 05/01 às 14h30" to ("2027-01-05T14:30" to "entrega"),
            "visita na segunda ao meio-dia" to ("2026-12-28T12:00" to "visita"),
            "desligar o forno em 20 minutos" to ("2026-12-25T10:20" to "desligar o forno"),
            "enviar arte depois de amanhã" to ("2026-12-27T09:00" to "enviar arte"),
            "revisar proposta sexta" to ("2027-01-01T09:00" to "revisar proposta"),
        )
        cases.forEach { (input, expected) ->
            val moment = Portuguese.moment(input, now)
            assertEquals(input, at(expected.first), moment.at)
            assertEquals(input, expected.second, moment.rest)
        }
    }

    @Test
    fun naoConfundeQuantidadesComHorarios() {
        val moment = Portuguese.moment("separar as 3 peças de banner", now)
        assertNull(moment.at)
        assertEquals("separar as 3 peças de banner", moment.rest)
    }

    @Test
    fun entendeRepeticoes() {
        assertEquals(Repeat.DAILY to at("2026-12-26T08:00"), Portuguese.moment("água todo dia às 8h", now).let { it.repeat to it.at })
        assertEquals(Repeat.WEEKLY to at("2026-12-28T09:00"), Portuguese.moment("backup toda segunda", now).let { it.repeat to it.at })
        assertEquals(Repeat.WEEKDAYS to at("2026-12-28T07:00"), Portuguese.moment("treino de segunda a sexta às 7h", now).let { it.repeat to it.at })
        assertEquals(Repeat.MONTHLY to at("2027-01-05T09:00"), Portuguese.moment("aluguel todo mês dia 5", now).let { it.repeat to it.at })
    }

    @Test
    fun calculaProximaExecucaoSemRepetirAtrasos() {
        assertEquals(at("2026-12-26T08:00"), Schedule.next(at("2020-01-01T08:00"), Repeat.DAILY, now))
        assertEquals(at("2027-01-31T08:00"), Schedule.next(at("2026-10-31T08:00"), Repeat.MONTHLY, at("2026-12-31T09:00")))
        assertEquals(at("2026-12-28T08:00"), Schedule.next(at("2026-12-25T08:00"), Repeat.WEEKDAYS, now))
    }

    @Test
    fun leValoresEmReais() {
        val cases = mapOf(
            "50" to 5_000L, "R$ 49,90" to 4_990L, "49.90" to 4_990L, "1.500 reais" to 150_000L, "1.234,56" to 123_456L,
            "2 mil" to 200_000L, "2 pizzas 50 reais" to 5_000L,
        )
        cases.forEach { (text, cents) -> assertEquals(text, cents, Portuguese.money(text)?.cents) }
        assertNull(Portuguese.money("nada"))
        assertEquals("R$ 1.234,56", Summaries.money(123_456))
        assertEquals("-R$ 0,05", Summaries.money(-5))
    }

    @Test
    fun transformaFrasesEmRegistros() {
        val expense = record("Gastei 50 reais no mercado ontem")!!
        assertEquals(listOf("Mercado", RecordType.EXPENSE, 5_000L, "Alimentação", Scope.PERSONAL, millis("2026-12-24T10:00")),
            listOf(expense.title, expense.status, expense.amountCents, expense.group, expense.scope, expense.whenAt))
        val income = record("recebi R$ 300 do cliente João da empresa")!!
        assertEquals(listOf("Cliente João", RecordType.INCOME, 30_000L, Scope.BUSINESS), listOf(income.title, income.status, income.amountCents, income.scope))
        val task = record("me lembra de ligar para a gráfica amanhã às 9h")!!
        assertEquals(listOf(RecordType.TASK, "Ligar para a gráfica", millis("2026-12-26T09:00")), listOf(task.type, task.title, task.whenAt))
        val routine = record("lembrar de tomar água todo dia às 10h")!!
        assertEquals(listOf(RecordType.ROUTINE, "Tomar água", Repeat.DAILY), listOf(routine.type, routine.title, routine.repeat))
        assertEquals(RecordType.NOTE, record("anote ideia para o banner")!!.type)
        val proposal = record("nova proposta logo da padaria 450 reais")!!
        assertEquals("Logo da padaria" to 45_000L, proposal.title to proposal.amountCents)
        listOf("como foi seu dia", "paguei caro nisso", "qual o melhor banner?", "gastei").forEach { assertNull(it, record(it)) }
    }

    @Test
    fun separaMemoriaDeLembrete() {
        assertEquals("Prefiro reuniões à tarde", Drafts.memory("lembre que prefiro reuniões à tarde")?.text)
        assertEquals(MemoryKind.DIRECTIVE, Drafts.memory("nova diretriz: responda curto")?.kind)
        assertNull(Drafts.memory("lembre de comprar pão"))
        val context = CommandContext("x", Profile.LITE, ProfileMode.AUTO, now)
        assertNull(CommandEngine.interpret("lembre que minha senha é 1234", context).action)
        assertEquals(Action.Search("padaria"), CommandEngine.interpret("buscar padaria", context).action)
        assertFalse(CommandEngine.interpret("me dê uma ideia de campanha", context).recognized)
    }

    @Test
    fun calculaBalancoDoMesPorConta() {
        fun entry(status: String, cents: Long, scope: Scope, date: String) =
            Record(type = RecordType.TRANSACTION, title = "x", status = status, amountCents = cents, group = "G", scope = scope, whenAt = millis(date))
        val records = listOf(
            entry(RecordType.INCOME, 100_000, Scope.BUSINESS, "2026-12-01T00:00"),
            entry(RecordType.EXPENSE, 30_000, Scope.BUSINESS, "2026-12-31T23:59"),
            entry(RecordType.EXPENSE, 5_000, Scope.PERSONAL, "2026-12-10T10:00"),
            entry(RecordType.EXPENSE, 99_000, Scope.PERSONAL, "2027-01-01T00:00"),
        )
        assertEquals(65_000L, Summaries.balance(records, YearMonth.of(2026, 12), null, zone).balanceCents)
        assertEquals(70_000L, Summaries.balance(records, YearMonth.of(2026, 12), Scope.BUSINESS, zone).balanceCents)
        assertTrue(Summaries.finance(emptyList(), YearMonth.of(2026, 12), zone).contains("nenhum lançamento"))
    }

    @Test
    fun resumeODia() {
        fun task(title: String, date: String?) = Record(type = RecordType.TASK, title = title, whenAt = date?.let(::millis))
        val text = Summaries.today(listOf(task("Velha", "2026-12-20T10:00"), task("Atual", "2026-12-25T18:00"), task("Solta", null)), now, zone)
        assertEquals("Atrasadas: Velha. Hoje: 18:00 Atual. Sem data: 1 tarefa(s).", text)
        assertEquals("Nada pendente para hoje, Senhor.", Summaries.today(emptyList(), now, zone))
    }

    @Test
    fun importaMemoriasMarcadasEBloqueiaSegredos() {
        val result = MemoryText.parse("[DIRETRIZ] Responda curto\n- **[MEMÓRIA]** Mora em Santa Catarina\nTem uma empresa\nsenha: abc123\n1. [CONHECIMENTO] A MO CRIATIVE faz artes\nTem uma empresa", "t")
        assertEquals(listOf(MemoryKind.DIRECTIVE, MemoryKind.FACT, MemoryKind.FACT, MemoryKind.KNOWLEDGE), result.items.map { it.kind })
        assertEquals("Mora em Santa Catarina", result.items[1].text)
        assertEquals(1, result.blocked)
    }

    @Test
    fun montaPedidoLimitadoParaAIa() {
        val history = listOf(Message(0, Author.SYSTEM, "antiga")) +
            (1..30L).map { Message(it, if (it % 2 == 1L) Author.USER else Author.SYSTEM, "m$it ".repeat(200)) } + Message(31, Author.USER, "pergunta")
        val json = JSONObject(Assistant.request(history, "ctx", now))
        val messages = json.getJSONArray("messages")
        assertEquals("user", messages.getJSONObject(0).getString("role"))
        assertEquals("pergunta", messages.getJSONObject(messages.length() - 1).getString("content"))
        assertTrue(json.toString().length < Assistant.MAX_HISTORY + 1_000)
        val context = Assistant.context(List(100) { Memory(kind = MemoryKind.DIRECTIVE, text = "x".repeat(500)) }, emptyList(), emptyList())
        assertTrue(context.length <= Assistant.MAX_CONTEXT)
    }

    @Test
    fun validaAcoesSugeridasPelaIa() {
        val body = """{"text":"Certo","model":"m","actions":[
            {"tipo":"despesa","titulo":"Uber","valor":23.5},
            {"tipo":"despesa","titulo":"Sem valor"},
            {"tipo":"tarefa","titulo":"Ligar","quando":"2026-12-26T09:00"},
            {"tipo":"tarefa","titulo":"Data ruim","quando":"amanhã"},
            {"tipo":"comprar","titulo":"Carro"},
            {"tipo":"rotina","titulo":"Fora do limite"}]}"""
        val saved = Assistant.parse(body, now, zone).proposals.map { (it as Proposal.Save).record }
        assertEquals(listOf("Uber", "Ligar", "Data ruim"), saved.map { it.title })
        assertEquals(2_350L to "Transporte", saved[0].amountCents to saved[0].group)
        assertEquals(millis("2026-12-26T09:00"), saved[1].whenAt)
        assertNull(saved[2].whenAt)
    }

    @Test
    fun exigeAsTresAvaliacoesParaAprovar() {
        val piece = Record(type = RecordType.PIECE, title = "Banner")
        assertFalse(piece.canBe("Aprovada"))
        assertTrue(piece.canBe("Revisão"))
        assertTrue(piece.copy(reviews = CreativeReview.ALL).canBe("Entregue"))
    }

    @Test
    fun aceitaSoEnderecoSeguro() {
        assertEquals("https://mo.exemplo.workers.dev", CloudClient.cleanUrl(" mo.exemplo.workers.dev/ "))
        listOf("http://a.com", "https://u:s@a.com", "https://a.com/x", "https://a.com?x=1", "ftp://a.com", "https://localhost").forEach {
            assertNull(it, CloudClient.cleanUrl(it))
        }
    }

    @Test
    fun gravaCabecalhoWav() {
        val wav = Wav.wrap(ByteArray(10))
        assertEquals(54, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals(10, wav[40].toInt())
    }
}
