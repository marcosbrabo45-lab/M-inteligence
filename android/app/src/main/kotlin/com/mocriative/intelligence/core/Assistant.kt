package com.mocriative.intelligence.core

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class AiReply(val text: String, val proposals: List<Proposal>, val model: String)

/** Ação sugerida pela IA. Só é executada depois do toque de confirmação do usuário. */
sealed interface Proposal {
    data class Save(val record: Record) : Proposal
    data class Remember(val memory: Memory) : Proposal
}

/** Seleciona o que acompanha cada pergunta e valida o que a IA devolve. */
object Assistant {
    const val MAX_CONTEXT = 6_000
    const val MAX_HISTORY = 6_000
    const val MAX_PROPOSALS = 5
    private val stopWords = setOf(
        "para", "como", "qual", "quais", "quando", "onde", "porque", "sobre", "isso", "esse", "essa", "este", "esta",
        "voce", "meu", "minha", "meus", "minhas", "com", "que", "uma", "uns", "umas", "dos", "das", "nos", "nas",
        "por", "mais", "tem", "ser", "foi", "sao", "ele", "ela", "seu", "sua", "senhor", "quero", "pode", "fazer",
    )

    fun terms(text: String): List<String> = Portuguese.fold(text).split(Regex("[^a-z0-9]+"))
        .filter { it.length > 2 && it !in stopWords }.distinct().take(12)

    /** Mais termos distintos primeiro; em empate, a memória mais recente. */
    fun rank(memories: List<Memory>, terms: List<String>, limit: Int): List<Memory> = memories
        .map { memory -> memory to terms.count(Portuguese.fold(memory.text)::contains) }
        .filter { it.second > 0 }
        .sortedWith(compareByDescending<Pair<Memory, Int>> { it.second }.thenByDescending { it.first.updatedAt })
        .take(limit).map { it.first }

    fun context(directives: List<Memory>, relevant: List<Memory>, summaries: List<String>): String = buildString {
        fun section(title: String, lines: List<String>) {
            if (lines.isEmpty()) return
            val start = length
            append(title).append('\n')
            var added = false
            for (line in lines) {
                val item = "- ${line.take(1_200)}\n"
                if (length + item.length > MAX_CONTEXT) break
                append(item)
                added = true
            }
            if (!added) setLength(start)
        }
        section("DIRETRIZES DO USUÁRIO", directives.map { it.text })
        section("RESUMOS DO APARELHO", summaries)
        section("MEMÓRIAS RELACIONADAS", relevant.map { it.text })
    }.trim()

    fun request(history: List<Message>, context: String, now: LocalDateTime): String {
        val messages = ArrayList<JSONObject>()
        var size = 0
        for (message in history.asReversed()) {
            val text = message.text.take(4_000)
            size += text.length
            if (messages.isNotEmpty() && size > MAX_HISTORY) break
            messages += JSONObject()
                .put("role", if (message.author == Author.USER) "user" else "assistant").put("content", text)
        }
        // A conversa enviada sempre começa por uma fala do usuário.
        while (messages.size > 1 && messages.last().getString("role") == "assistant") messages.removeAt(messages.size - 1)
        return JSONObject()
            .put("messages", JSONArray(messages.asReversed()))
            .put("context", context)
            .put("now", now.withNano(0).toString())
            .toString()
    }

    @Throws(JSONException::class)
    fun parse(body: String, now: LocalDateTime, zone: ZoneId): AiReply {
        val json = JSONObject(body)
        val actions = json.optJSONArray("actions") ?: JSONArray()
        val proposals = (0 until minOf(actions.length(), MAX_PROPOSALS))
            .mapNotNull { actions.optJSONObject(it)?.let { item -> proposal(item, now, zone) } }
        return AiReply(json.getString("text").trim().take(12_000), proposals, json.optString("model"))
    }

    private fun proposal(json: JSONObject, now: LocalDateTime, zone: ZoneId): Proposal? {
        val title = json.optString("titulo").trim()
        if (title.isEmpty()) return null
        val detail = json.optString("detalhe")
        val kind = json.optString("tipo")
        if (kind == "memoria" || kind == "diretriz") {
            val text = if (detail.isBlank()) title else "$title: $detail"
            if (MemoryText.looksSecret(text)) return null
            return Proposal.Remember(
                Memory(kind = if (kind == "memoria") MemoryKind.FACT else MemoryKind.DIRECTIVE, text = text.take(2_000), source = "ia"),
            )
        }
        val type = when (kind) {
            "tarefa" -> RecordType.TASK
            "rotina" -> RecordType.ROUTINE
            "nota" -> RecordType.NOTE
            "projeto" -> RecordType.PROJECT
            "despesa", "receita" -> RecordType.TRANSACTION
            "cliente" -> RecordType.CLIENT
            "proposta" -> RecordType.PROPOSAL
            "peca" -> RecordType.PIECE
            else -> return null
        }
        val cents = Math.round(json.optDouble("valor", 0.0).takeIf { it.isFinite() }?.times(100) ?: 0.0)
        if (type == RecordType.TRANSACTION && cents <= 0) return null
        val at = try {
            json.optString("quando").takeIf { it.isNotBlank() }?.let { LocalDateTime.parse(it.take(19)) }
        } catch (_: DateTimeParseException) {
            null
        }
        val repeat = when (json.optString("repetir")) {
            "diario" -> Repeat.DAILY
            "dias_uteis" -> Repeat.WEEKDAYS
            "semanal" -> Repeat.WEEKLY
            "mensal" -> Repeat.MONTHLY
            else -> if (type == RecordType.ROUTINE) Repeat.DAILY else Repeat.NONE
        }
        val chosen = when (type) {
            RecordType.TRANSACTION -> at ?: now
            RecordType.ROUTINE -> Schedule.firstFrom(at ?: now.toLocalDate().atTime(9, 0), repeat, now)
            else -> at
        }
        val group = json.optString("grupo").trim()
        return Proposal.Save(
            Record(
                type = type,
                title = title,
                body = detail,
                status = when (kind) {
                    "despesa" -> RecordType.EXPENSE
                    "receita" -> RecordType.INCOME
                    else -> type.statuses.first()
                },
                amountCents = cents,
                group = when (type) {
                    RecordType.ROUTINE -> RoutineAction.of(group).label
                    RecordType.TRANSACTION -> group.ifEmpty { Drafts.category(title) }
                    else -> group
                },
                scope = if (json.optString("escopo") == "empresa") Scope.BUSINESS else Scope.PERSONAL,
                whenAt = chosen?.atZone(zone)?.toInstant()?.toEpochMilli(),
                repeat = if (type == RecordType.ROUTINE) repeat else Repeat.NONE,
            ).sanitized(),
        )
    }
}
