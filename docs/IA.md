# Ligar a inteligência artificial

A IA roda na sua conta da Cloudflare, no plano gratuito. O aplicativo conversa com um pequeno servidor (*Worker*), cujo código está em [`backend/worker.js`](../backend/worker.js).

**Crie um Worker novo.** Não substitua o servidor que você já tem: o código dele não foi analisado, e assim ele continua intacto.

## Passo a passo no celular (cerca de 10 minutos)

Os nomes dos botões podem mudar um pouco no painel. No navegador, ative **Site para computador**.

1. Entre em <https://dash.cloudflare.com> e abra **Workers & Pages**.
2. Crie um Worker a partir do modelo **Hello World**, com o nome `mo-intelligence`, e publique (**Deploy**).
3. Abra o código em <https://raw.githubusercontent.com/marcosbrabo45-lab/M-inteligence/claude/lucid-rubin-ngpyyw/backend/worker.js>, selecione tudo e copie.
4. No Worker, toque em **Edit code**, apague o conteúdo, cole o código e publique.
5. Em **Settings → Bindings**, adicione **Workers AI** com o nome `AI`, em maiúsculas.
6. Em **Settings → Variables and Secrets**, adicione uma variável do tipo **Secret**:
   - nome: `MO_TOKEN`
   - valor: um código longo e aleatório, com 24 caracteres ou mais. Gere no gerenciador de senhas do celular.
7. Publique e copie o endereço do Worker, parecido com `https://mo-intelligence.SEU-NOME.workers.dev`.
8. No aplicativo, abra **Sistema → Configurar conexão** e informe o endereço e o mesmo código. Depois, toque em **Testar conexão**.

Não envie o código em conversas nem o coloque neste repositório. Para trocá-lo, altere `MO_TOKEN` no painel e no aplicativo.

## Custos e limites

- O plano gratuito inclui [10.000 neurons por dia](https://developers.cloudflare.com/workers-ai/platform/pricing/). **No plano gratuito**, ao acabar a cota, os pedidos falham até as 21h de Brasília; não há cobrança.
- **Se a sua conta for paga (Workers Paid), o excedente é cobrado.** Nesse caso, crie um KV, ligue-o ao Worker com o nome `USAGE` e defina a variável `DAILY_LIMIT` (por exemplo, `40`).
- Com o modelo padrão, uma pergunta com 3.000 tokens de entrada e 400 de saída consome cerca de 160 neurons, ou seja, perto de 60 perguntas por dia. É uma estimativa pelos preços publicados, não uma medição.
- Um modelo menor rende mais perguntas: defina a variável `MODEL`, por exemplo `@cf/meta/llama-3.1-8b-instruct-fast`, se estiver disponível no seu painel.

## O que é enviado

| Dado | Quando |
|---|---|
| Mensagens recentes da conversa | A cada pergunta à IA |
| Suas diretrizes e até 8 memórias relacionadas | A cada pergunta à IA |
| Resumos de agenda, finanças e empresa | Só se você ativar a opção em Sistema |
| Áudio de até 20 s | Só se o celular não tiver reconhecimento de voz próprio |

Comandos reconhecidos no aparelho não saem dele. O Worker não grava nem registra o conteúdo. O reconhecimento de voz do Android é prestado pelo app de voz do celular, normalmente o do Google, e segue as regras dele.

## Se algo falhar

| Mensagem | Solução |
|---|---|
| O servidor recusou o código de acesso | O código no aplicativo é diferente de `MO_TOKEN` |
| Defina no Worker o segredo MO_TOKEN | Falta o segredo, ou ele tem menos de 24 caracteres |
| Falta o binding AI | Repita o passo 5 e publique de novo |
| Este endereço não tem o servidor | Endereço errado, ou o passo 4 não foi publicado |
| A cota gratuita de IA de hoje acabou | Aguarde a renovação |
