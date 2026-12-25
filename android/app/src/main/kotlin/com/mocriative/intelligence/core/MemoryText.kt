package com.mocriative.intelligence.core

/** Importação de memórias em texto, inclusive o que o ChatGPT responder ao pedido abaixo. */
object MemoryText {
    const val REQUEST =
        "Preciso transferir para outro aplicativo tudo o que você sabe sobre mim e sobre o M.O. INTELLIGENCE. " +
            "Liste todas as memórias salvas, instruções personalizadas, diretrizes de comportamento, projetos, " +
            "dados da MO CRIATIVE e conhecimentos relevantes das nossas conversas. Escreva um item por linha, sem " +
            "resumir nem inventar, começando cada linha com um destes marcadores: [DIRETRIZ] para regras de como você " +
            "deve agir, [MEMORIA] para fatos sobre mim, meus projetos e preferências, [CONHECIMENTO] para informações " +
            "de referência. Não inclua senhas, chaves ou dados bancários. Se não couber em uma resposta, pare e aguarde " +
            "eu dizer \"continue\"."

    private val tag = Regex("^\\[([^\\]]{3,20})]\\s*[:\\-]?\\s*")
    private val bullet = Regex("^(?:[-*•–]|\\d{1,3}[.)])\\s+")
    private val secret = Regex(
        "\\b(?:senha|password|token|api[ _-]?key|chave (?:de api|secreta|privada)|cvv)\\b\\s*(?:e|é|:|=)|\\bsk-[\\w-]{12,}|\\bghp_\\w{12,}",
        RegexOption.IGNORE_CASE,
    )

    data class Result(val items: List<Memory>, val blocked: Int)

    /** Linhas sem marcador pertencem à categoria da última linha marcada; no início, são memórias. */
    fun parse(text: String, source: String): Result {
        var kind = MemoryKind.FACT
        var blocked = 0
        val seen = HashSet<String>()
        val items = ArrayList<Memory>()
        for (raw in text.lineSequence()) {
            var line = raw.trim().replace(bullet, "").replace("**", "")
            val match = tag.find(line)
            if (match != null) {
                val name = Portuguese.fold(match.groupValues[1])
                val found = MemoryKind.entries.firstOrNull { Portuguese.fold(it.tag) == name }
                if (found != null) {
                    kind = found
                    line = line.substring(match.range.last + 1)
                }
            }
            line = line.trim().take(MAX_ITEM)
            when {
                line.length < 4 || line.startsWith("#") || line.startsWith("```") -> Unit
                secret.containsMatchIn(line) -> blocked++
                seen.add(Portuguese.fold(line)) -> items += Memory(kind = kind, text = line, source = source)
            }
        }
        return Result(items, blocked)
    }

    fun looksSecret(text: String) = secret.containsMatchIn(text)

    private const val MAX_ITEM = 2_000
}
