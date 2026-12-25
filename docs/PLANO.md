# Plano do M.O. INTELLIGENCE 5.0

## Etapas

| Etapa | Entrega | Situação |
|---|---|---|
| 0. Preservação | Protótipos intactos e documentação | Implementada |
| 1. App básico | Telas, 12 módulos, comandos locais, perfis, diagnóstico e APK na nuvem | Implementada; falta testar nos aparelhos |
| 2. Memória local e voz | Histórico e notas no aparelho, toque para falar, respostas faladas | Aguarda autorização |
| 3. Nuvem e login | Conta, sincronização e isolamento de dados | Aguarda autorização |
| 4. IA | Conversa generativa com limite de uso | Aguarda autorização |
| 5. Memória inteligente | Lembrar, corrigir e esquecer | Aguarda autorização |
| 6. Automações | Rotinas, lembretes, notificações e autorizações | Aguarda autorização |
| 7. Integrações | Uma por vez, com permissão mínima | Aguarda autorização |
| 8. Distribuição | Assinatura definitiva, privacidade e publicação | Aguarda autorização |

Nenhuma etapa é concluída se as metas do Galaxy J2 Core forem ultrapassadas.

## Decisões

- **Um só aplicativo, dois perfis.** Mesmas telas e código; os perfis mudam tema, animações e uso de memória.
- **Kotlin com Views do Android, sem bibliotecas externas.** É a opção mais leve para 1 GB de RAM.
- **IA generativa na nuvem nos dois perfis.** Um modelo local não cabe na meta de 30 MB.
- **Voz por toque.** O reconhecedor do Android não foi feito para escuta contínua.
- **Nuvem: Cloudflare Workers com Workers AI.** Já existe um servidor testado pelo proprietário. Ele não foi acessado nem alterado nas etapas 0 e 1, e seu código e endereço não estão neste repositório público. Substitui a proposta anterior de usar Supabase.

## Antes de cada etapa

**Etapa 2.** Criar uma chave de assinatura estável, guardada fora do repositório. Sem ela, cada atualização exige desinstalar o aplicativo e apagaria a memória. Verificar no relatório do J2 se existe serviço de reconhecimento de voz.

**Etapas 3 e 4.** Revisar o servidor Cloudflare existente: autenticação, limite de uso, registro de dados e teto do plano gratuito. O aplicativo nunca guardará a chave da IA.

## Autorização de ações

| Nível | Exemplo | Regra |
|---|---|---|
| Leitura | Consultar notas | Automático |
| Reversível | Criar lembrete | Automático, com opção de desfazer |
| Externa | Enviar mensagem | Confirmação a cada vez |
| Financeira | Comprar, investir | Bloqueada na primeira versão |

A regra será imposta pelo servidor, não pelo modelo de IA. Textos vindos da internet nunca autorizam ações.
