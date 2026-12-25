package com.mocriative.intelligence.core

enum class Field { AMOUNT, GROUP, SCOPE, WHEN, REPEAT, REVIEWS }

/** Tipos de registro dos módulos. Todos usam a mesma tabela, o mesmo formulário e a mesma busca. */
enum class RecordType(
    val label: String,
    val plural: String,
    val statuses: List<String>,
    val fields: Set<Field> = emptySet(),
    val groupLabel: String = "",
    val whenLabel: String = "",
) {
    TASK("Tarefa", "Tarefas", listOf("Aberta", "Concluída"), setOf(Field.WHEN, Field.GROUP), "Projeto", "Lembrar em"),
    ROUTINE(
        "Rotina", "Rotinas", listOf("Ativa", "Pausada"),
        setOf(Field.WHEN, Field.REPEAT, Field.GROUP), "Ação", "Próxima execução",
    ),
    NOTE("Nota", "Notas", listOf("Ativa", "Arquivada"), setOf(Field.GROUP), "Assunto"),
    PROJECT(
        "Projeto", "Projetos", listOf("Planejado", "Em andamento", "Pausado", "Concluído"),
        setOf(Field.WHEN), whenLabel = "Prazo",
    ),
    TRANSACTION(
        "Lançamento", "Lançamentos", listOf("Despesa", "Receita"),
        setOf(Field.AMOUNT, Field.GROUP, Field.SCOPE, Field.WHEN), "Categoria", "Data",
    ),
    CLIENT("Cliente", "Clientes", listOf("Contato", "Ativo", "Inativo"), setOf(Field.GROUP), "Telefone ou e-mail"),
    PROPOSAL(
        "Proposta", "Propostas", listOf("Rascunho", "Enviada", "Aprovada", "Entregue", "Recusada"),
        setOf(Field.AMOUNT, Field.GROUP, Field.WHEN), "Cliente", "Prazo",
    ),
    PIECE(
        "Peça criativa", "Peças criativas", listOf("Briefing", "Criação", "Revisão", "Aprovada", "Entregue"),
        setOf(Field.GROUP, Field.WHEN, Field.REVIEWS), "Cliente", "Prazo",
    ),
    ;

    /** Situações em que o registro ainda pede atenção. */
    val openStatuses: List<String>
        get() = when (this) {
            TASK, ROUTINE, NOTE -> statuses.take(1)
            PROJECT -> statuses.take(2)
            TRANSACTION -> statuses
            CLIENT -> statuses.take(2)
            PROPOSAL -> statuses.take(3)
            PIECE -> statuses.take(4)
        }

    /** Só estes geram notificações. */
    val reminds: Boolean get() = this == TASK || this == ROUTINE

    companion object {
        const val EXPENSE = "Despesa"
        const val INCOME = "Receita"
    }
}

enum class Repeat(val label: String) {
    NONE("Não repetir"),
    DAILY("Todos os dias"),
    WEEKDAYS("De segunda a sexta"),
    WEEKLY("Toda semana"),
    MONTHLY("Todo mês"),
}

enum class Scope(val label: String) { PERSONAL("Pessoal"), BUSINESS("Empresa") }

/** O que uma rotina faz ao disparar. Todas funcionam sem internet. */
enum class RoutineAction(val label: String) {
    REMINDER("Lembrete"),
    DAY("Resumo do dia"),
    FINANCE("Resumo financeiro"),
    BUSINESS("Resumo empresarial"),
    ;

    companion object {
        fun of(group: String) = entries.firstOrNull { it.label == group } ?: REMINDER
    }
}

data class Record(
    val id: Long = 0,
    val type: RecordType,
    val title: String,
    val body: String = "",
    val status: String = type.statuses.first(),
    val amountCents: Long = 0,
    val group: String = "",
    val scope: Scope = Scope.PERSONAL,
    val whenAt: Long? = null,
    val repeat: Repeat = Repeat.NONE,
    val reviews: Int = 0,
    val notifiedAt: Long = 0,
    val updatedAt: Long = 0,
) {
    val isOpen: Boolean get() = status in type.openStatuses

    /** Uma peça criativa só avança para aprovação e entrega depois das três avaliações. */
    fun canBe(newStatus: String): Boolean =
        type != RecordType.PIECE || type.statuses.indexOf(newStatus) < 3 || Creative.canApprove(reviews)

    /** Corrige valores inválidos vindos de importação ou da IA. */
    fun sanitized(): Record = copy(
        title = title.trim().take(MAX_TITLE),
        body = body.trim().take(MAX_BODY),
        group = group.trim().take(MAX_TITLE),
        status = status.takeIf { it in type.statuses } ?: type.statuses.first(),
        amountCents = amountCents.coerceIn(0, MAX_CENTS),
        reviews = reviews and CreativeReview.ALL,
    )

    companion object {
        const val MAX_TITLE = 200
        const val MAX_BODY = 20_000
        const val MAX_CENTS = 100_000_000_000L
    }
}

enum class MemoryKind(val label: String, val tag: String) {
    DIRECTIVE("Diretriz", "DIRETRIZ"),
    FACT("Memória", "MEMORIA"),
    KNOWLEDGE("Conhecimento", "CONHECIMENTO"),
}

data class Memory(
    val id: Long = 0,
    val kind: MemoryKind,
    val text: String,
    val source: String = "manual",
    val updatedAt: Long = 0,
)

/** As três avaliações de qualidade da MO CRIATIVE, definidas desde o protótipo web. */
enum class CreativeReview(val label: String, val question: String) {
    VISUAL("Impacto visual", "A peça chama atenção e é entendida em poucos segundos?"),
    CLIENT("Perspectiva do contratante", "Atende ao pedido, ao público e à marca do contratante?"),
    COMMERCIAL("Potencial comercial", "Conduz a uma ação clara e ajuda a vender?"),
    ;

    val bit: Int get() = 1 shl ordinal

    companion object {
        val ALL = entries.sumOf { it.bit }
    }
}
