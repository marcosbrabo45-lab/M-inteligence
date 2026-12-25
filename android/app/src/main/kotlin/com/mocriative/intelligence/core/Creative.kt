package com.mocriative.intelligence.core

/** Funções do Departamento Criativo Integrado. Cada uma orienta a IA; nenhuma executa ações externas. */
enum class CreativeRole(val label: String, val task: String) {
    STRATEGY("Atendimento e estratégia", "Organize o briefing, aponte o que falta perguntar ao contratante e defina objetivo, público e mensagem principal."),
    DIRECTION("Direção de criação", "Proponha três conceitos criativos distintos, com título, ideia central e justificativa."),
    COPY("Redação", "Escreva três opções de título, um texto curto e uma chamada para ação."),
    DESIGN("Direção de arte", "Descreva composição, paleta, tipografia, hierarquia e formatos da peça, com instruções prontas para execução."),
    SOCIAL("Redes sociais", "Monte a publicação para Instagram: legenda, chamada para ação, hashtags e ideia para stories."),
    REVIEW("Controle de qualidade", "Avalie a proposta nos três critérios da MO CRIATIVE, com nota de 0 a 10, problemas e correções."),
}

object Creative {
    const val BRIEFING =
        "Objetivo:\nPúblico:\nMensagem principal:\nFormato e tamanho:\nReferências:\nObrigatório incluir:\nEvitar:\nVerba:"

    fun prompt(piece: Record, role: CreativeRole): String = buildString {
        appendLine("Departamento Criativo Integrado MO CRIATIVE. Função: ${role.label}.")
        appendLine(role.task)
        appendLine("Critérios: " + CreativeReview.entries.joinToString("; ") { "${it.label} (${it.question})" })
        appendLine("Peça: ${piece.title}")
        if (piece.group.isNotEmpty()) appendLine("Contratante: ${piece.group}")
        append("Briefing:\n${piece.body.ifEmpty { "não informado" }.take(3_000)}")
    }

    /** Uma peça só pode ser aprovada depois das três avaliações. */
    fun canApprove(reviews: Int): Boolean = reviews and CreativeReview.ALL == CreativeReview.ALL
}
