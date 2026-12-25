# Plano do M.O. INTELLIGENCE 5.0

## Etapas

| Etapa | Entrega | Situação |
|---|---|---|
| 0. Preservação | Protótipos intactos e documentação | Implementada |
| 1. App básico | Telas, 12 módulos, comandos locais, perfis, diagnóstico e APK na nuvem | Implementada; falta testar nos aparelhos |
| 2. Memória local e voz | Histórico, registros, busca, toque para falar e respostas faladas | Implementada; voz depende de teste no aparelho |
| 3. Nuvem | Servidor com código de acesso | Implementada, sem conta nem sincronização entre aparelhos |
| 4. IA | Conversa generativa com ações confirmadas | Implementada; falta o proprietário publicar o servidor e testar |
| 5. Memória inteligente | Diretrizes e memórias relacionadas em cada pergunta; corrigir e esquecer | Implementada; busca por palavras, não por significado |
| 6. Automações | Rotinas, lembretes, resumos e notificações | Implementada |
| 7. Integrações | Agenda, e-mail, WhatsApp e outras, uma por vez | Não iniciada |
| 8. Distribuição | Assinatura definitiva, privacidade e publicação | Aguarda aprovação |

Nenhuma etapa é dada como concluída sem testes nos aparelhos reais, nem se as metas do Galaxy J2 Core forem ultrapassadas.

## Decisões

- **Um só aplicativo, dois perfis.** Mesmas telas e código; os perfis mudam tema, animações e uso de memória.
- **Kotlin com Views do Android, sem bibliotecas externas.** É a opção mais leve para 1 GB de RAM.
- **IA generativa na nuvem nos dois perfis.** Um modelo local não cabe na meta de 30 MB.
- **Voz por toque.** O reconhecedor do Android não foi feito para escuta contínua.
- **Nuvem: Cloudflare Workers com Workers AI, em um Worker novo.** O servidor já testado pelo proprietário não foi acessado nem alterado; seu código e endereço não estão neste repositório.
- **Dados no aparelho.** O servidor não guarda nada. A sincronização entre os dois celulares é feita, por ora, com a cópia de segurança.
- **Um alarme por vez, sem serviço permanente.** Economiza RAM e bateria no J2.
- **Departamento Criativo Integrado.** As seis funções (atendimento, direção de criação, redação, direção de arte, redes sociais e qualidade) são uma proposta desta implementação, sobre as três avaliações do protótipo original. O proprietário pode ajustá-las.

## Autorização de ações

| Nível | Exemplo | Regra |
|---|---|---|
| Leitura | Consultar notas | Automático |
| Reversível | Criar lembrete | Direto se você pediu com um comando local; com confirmação se a IA sugeriu |
| Externa | Enviar mensagem | Não implementada; exigirá confirmação a cada vez |
| Financeira | Comprar, investir | Bloqueada na primeira versão |

A regra é imposta pelo aplicativo, não pelo modelo de IA: ele só aceita os tipos de registro conhecidos e nunca executa uma sugestão sem o toque de confirmação.
