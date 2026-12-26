# Compatibilidade e desempenho

## Situação

| Aparelho | Perfil esperado | Estado |
|---|---|---|
| Samsung Galaxy J2 Core | Lite | **Não testado no aparelho** |
| Xiaomi Redmi Note 14S | Performance | **Não testado no aparelho** |

Estados possíveis: *não testado*, *testado em emulador*, *testado no aparelho*, *aprovado*. Resultados de emulador ficam no resumo de cada execução do GitHub Actions e **não comprovam** compatibilidade.

## Metas

| Meta | Limite | Como medir no celular |
|---|---|---|
| Tamanho instalado, sem dados | 30 MB | Sistema → Diagnóstico |
| RAM no J2 (PSS total) | 90 MB | Sistema → Diagnóstico, após 5 minutos de uso |
| Abertura a frio | 5 s, pior de 10 | Sistema → Diagnóstico |

A abertura é contada do início do processo até a primeira tela desenhada. O tempo entre o toque no ícone e o início do processo não entra na conta.

## Perfis

| | Lite | Performance |
|---|---|---|
| Módulos, comandos, textos e cores | Iguais | Iguais |
| Animações | Nenhuma | Transições, entrada dos módulos e reflexo no logotipo |
| Superfícies | Cores sólidas | Gradientes e elevação |
| Telas em memória | Só a visível | Todas as já abertas |
| Mensagens exibidas | 20 | 100 |
| Taxa de atualização | Definida pelo sistema | Maior disponível, no Android 11 ou superior |

O modo Automático usa, nesta ordem:

1. `ActivityManager.isLowRamDevice()` verdadeiro: Lite.
2. RAM total abaixo de 3 GB: Lite. É um limite inicial, sujeito às medições reais.
3. Demais casos: Performance.

Economia de bateria ou animações desativadas no sistema suspendem as animações sem mudar o perfil. Duas falhas em dez minutos no perfil Performance fazem o aplicativo reabrir em Lite, até que um perfil seja escolhido de novo.

## Testes automáticos

| Onde | O quê |
|---|---|
| JVM | Comandos, datas e valores em português, finanças, resumos, importação, ações da IA, módulos, detecção de perfil, proteção contra falhas, limites e cálculos |
| Node.js | Servidor de IA: acesso, validação, limites e falhas, com uma IA falsa |
| Emuladores API 27, 34 e 35 | Banco, backup, importação, lembretes, cifra do código, interface nos dois perfis, rotação, troca de perfil, autoteste, 10 aberturas a frio, 1.000 eventos aleatórios e RAM |

O emulador de Android 8.1 exige pelo menos 1,5 GB de RAM. Por isso, ele não reproduz o 1 GB do J2 Core, e o comportamento com pouca memória só pode ser comprovado no aparelho.

### Resultados da Alfa 4, em emuladores com aceleração (GitHub Actions, 26/12/2026)

| Verificação | Android 8.1 (1,5 GB) | Android 14 (4 GB) | Android 15 (2 GB) |
|---|---|---|---|
| 17 testes de interface e dados | Aprovados | Aprovados | Aprovados |
| Pior de 10 aberturas a frio | 117 ms | 638 ms | 795 ms |
| Percurso externo nos dois perfis | Aprovado | Aprovado | Não executado: o emulador cai |
| 1.000 eventos aleatórios | Sem falhas | Sem falhas | Sem falhas |
| RAM após uso (PSS total) | 20 MB | 33 MB | 23 MB |

No Android 15, o processo do emulador encerra com uma falha gráfica própria durante trocas seguidas de perfil. O registro do Android não mostra falha do aplicativo, mas isso precisa ser confirmado no Redmi.

Também conferido em um emulador Android 8.1: um lembrete criado por texto disparou no minuto certo, inclusive com o processo do aplicativo encerrado.

### O que ainda não foi testado

- Qualquer função nos dois aparelhos reais, inclusive bateria, fluidez e 120 Hz.
- IA e transcrição com o Workers AI real, e o aplicativo ligado ao servidor.
- Reconhecimento e síntese de voz com fala de verdade.
- Bloqueio pela senha do celular e lembretes após reiniciar o aparelho.
- Importação de uma exportação verdadeira do ChatGPT; o teste usa um arquivo criado no mesmo formato.

## Roteiro no aparelho real, sem computador

| Área | Passos | Aprovado quando |
|---|---|---|
| Compatibilidade | Instalar; abrir as 4 telas e os 12 módulos; girar a tela; usar a maior fonte do sistema | Nada cortado ou inacessível |
| Funções | Falar um pedido; criar um lembrete para 5 minutos e fechar o aplicativo; salvar e restaurar uma cópia; ligar o bloqueio | Cada função conclui sem erro |
| Perfil | Conferir o perfil Automático; alternar Lite e Performance | Perfil esperado; escolha mantida ao reabrir |
| Desempenho | Abrir a frio 10 vezes | Pior abertura abaixo de 5 s |
| Memória | Usar por 5 minutos e medir; executar o autoteste | Dentro da meta; autoteste aprovado |
| Estabilidade | Usar por 30 minutos, alternando com outros aplicativos | "Nenhuma falha registrada" |
| Bateria | Medir 30 minutos de uso com a tela ligada e, separadamente, 8 horas em repouso | Comparar com o mesmo período sem o aplicativo |

A medição de bateria considera o aparelho inteiro. Só a comparação entre períodos semelhantes, com e sem o aplicativo, é informativa.

Ao terminar, use **Compartilhar relatório** e registre aqui a data, a versão e os resultados.
