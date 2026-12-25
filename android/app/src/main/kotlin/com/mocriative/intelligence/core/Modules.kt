package com.mocriative.intelligence.core

/** O que o módulo realmente entrega nesta versão. */
enum class ModuleStatus(val label: String) {
    AVAILABLE("Disponível"),
    INFORMATIVE("Informativo"),
    PLANNED("Planejado"),
}

/** Os 12 módulos originais do protótipo, na ordem original de `alpha2.html`. */
enum class Module(val title: String, val status: ModuleStatus, val description: String) {
    ASSISTANT(
        "Assistente", ModuleStatus.AVAILABLE,
        "Comandos locais na tela Conversa. A IA generativa ainda não está integrada.",
    ),
    PLANNING(
        "Planejamento", ModuleStatus.PLANNED,
        "Módulo planejado, ainda sem integração ativa.",
    ),
    BUSINESS(
        "Empresarial", ModuleStatus.INFORMATIVE,
        "MO CRIATIVE • @mocriative047. Transformamos ideias em realidade. " +
            "Revisões: impacto visual, perspectiva do contratante e potencial comercial.",
    ),
    FINANCE(
        "Finanças", ModuleStatus.PLANNED,
        "Módulo planejado, ainda sem integração ativa. " +
            "Nenhuma compra ou investimento será feito sem sua autorização.",
    ),
    RESEARCH(
        "Pesquisa", ModuleStatus.PLANNED,
        "Módulo planejado. A pesquisa online ainda não está integrada.",
    ),
    MEMORY(
        "Memória", ModuleStatus.PLANNED,
        "A conversa é temporária e some quando o aplicativo é encerrado. " +
            "A memória permanente privada ainda está em desenvolvimento.",
    ),
    ROUTINES(
        "Rotinas", ModuleStatus.PLANNED,
        "Módulo planejado, ainda sem integração ativa.",
    ),
    SECURITY(
        "Segurança", ModuleStatus.INFORMATIVE,
        "Ações externas, compras e investimentos exigem autorização. " +
            "Esta versão não pede permissões e não acessa a internet. " +
            "Não digite senhas nem chaves de API.",
    ),
    CREATIVITY(
        "Criatividade", ModuleStatus.PLANNED,
        "Módulo planejado, ainda sem integração ativa.",
    ),
    PROJECTS(
        "Projetos", ModuleStatus.PLANNED,
        "Módulo planejado, ainda sem integração ativa.",
    ),
    NOTES(
        "Notas", ModuleStatus.PLANNED,
        "Módulo planejado, ainda sem integração ativa.",
    ),
    DIAGNOSTICS(
        "Diagnóstico", ModuleStatus.AVAILABLE,
        "Medições reais deste aparelho, autoteste e relatório, na tela Sistema.",
    ),
}
