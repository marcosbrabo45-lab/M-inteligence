package com.mocriative.intelligence.core

/** Os 12 módulos originais do protótipo, na ordem original de `alpha2.html`. */
enum class Module(val title: String, val subtitle: String, val description: String, val types: List<RecordType> = emptyList()) {
    ASSISTANT("Assistente", "Conversa e voz", "Conversa por texto ou voz, com comandos locais e IA na nuvem quando configurada."),
    PLANNING("Planejamento", "Tarefas", "Tarefas com data e lembrete.", listOf(RecordType.TASK)),
    BUSINESS(
        "Empresarial", "Clientes e propostas",
        "MO CRIATIVE • @mocriative047. Transformamos ideias em realidade.",
        listOf(RecordType.PROPOSAL, RecordType.CLIENT),
    ),
    FINANCE(
        "Finanças", "Receitas e despesas",
        "Controle pessoal e da empresa. O aplicativo registra valores, mas não movimenta dinheiro.",
        listOf(RecordType.TRANSACTION),
    ),
    RESEARCH("Pesquisa", "Busca geral", "Busca em registros, memórias e conhecimentos importados."),
    MEMORY("Memória", "O que devo lembrar", "Diretrizes, fatos e conhecimentos guardados neste aparelho."),
    ROUTINES("Rotinas", "Automações", "Lembretes e resumos automáticos, mesmo sem internet.", listOf(RecordType.ROUTINE)),
    SECURITY("Segurança", "Proteção e backup", "Bloqueio, privacidade, cópia de segurança e histórico de ações."),
    CREATIVITY(
        "Criatividade", "MO CRIATIVE",
        "Departamento Criativo Integrado: do briefing à entrega, com três avaliações de qualidade.",
        listOf(RecordType.PIECE),
    ),
    PROJECTS("Projetos", "Andamento", "Projetos com prazo e progresso das tarefas ligadas a eles.", listOf(RecordType.PROJECT)),
    NOTES("Notas", "Anotações", "Notas livres, incluídas na busca geral.", listOf(RecordType.NOTE)),
    DIAGNOSTICS("Diagnóstico", "Este aparelho", "Medições reais, autoteste e relatório, na tela Sistema."),
}
