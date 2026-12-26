# Continuidade do desenvolvimento

Leia este arquivo ao retomar o projeto em uma nova sessão.

## Regras do proprietário

- Desenvolver só na branch `claude/lucid-rubin-ngpyyw`. A `main` não muda sem autorização.
- `index.html` e `alpha2.html` permanecem idênticos ao commit `78ae970`.
- Não contratar serviços, não expor credenciais, não simular funções e não declarar testes não realizados.
- Não publicar a versão definitiva sem aprovação. Relatórios em português do Brasil, para leitura no celular.
- Identidade preta, dourada e prata; 12 módulos; perfis Automático, Lite e Performance.

## Pontos de recuperação

| Commit | Conteúdo |
|---|---|
| `78ae970` | Protótipos web originais |
| `d1b9602` | Alfa 3: aplicativo local, etapas 0 e 1 |
| `184cdf4` | Alfa 4: banco, IA, voz, lembretes e 12 módulos; testes aprovados na execução 7 do GitHub Actions |

Para voltar a um ponto, crie uma branch a partir do commit; não reescreva o histórico.

## Mapa do código (`android/app/src/main/kotlin/com/mocriative/intelligence`)

| Pasta | Função |
|---|---|
| `core/` | Regras puras, testadas na JVM: comandos, datas e valores em português, resumos, protocolo da IA |
| `data/` | SQLite, cofre do código de acesso, backup e importação |
| `cloud/` | Cliente do servidor em `backend/` |
| `voice/` | Reconhecimento e síntese de voz |
| `automation/` | Lembretes e rotinas com um único alarme |
| `ui/` | Telas; `RecordsScreen` e `RecordEditor` atendem 7 módulos |
| `Conversation.kt` | Fluxo da conversa: comando local, depois IA, com ações confirmadas pelo usuário |

Um novo tipo de registro exige só uma entrada em `RecordType` e em `Module.types`. Uma mudança nas tabelas exige aumentar a versão e escrever a migração em `Database.onUpgrade`, sem apagar dados.

## Bloqueios que dependem do proprietário

| Bloqueio | O que fazer |
|---|---|
| IA nunca testada com o Workers AI real | Seguir [IA.md](IA.md); o endereço e o código ficam só no celular |
| Chave de assinatura estável | Ver "Assinatura estável" em [INSTALAR.md](INSTALAR.md) |
| Aparelhos reais não testados | Seguir [COMPATIBILIDADE.md](COMPATIBILIDADE.md) nos dois celulares |
| Memória do ChatGPT | O proprietário exporta e importa pelo módulo Memória |
