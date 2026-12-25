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
| Mensagens mantidas | 20 | 100 |
| Taxa de atualização | Definida pelo sistema | Maior disponível, no Android 11 ou superior |

O modo Automático usa, nesta ordem:

1. `ActivityManager.isLowRamDevice()` verdadeiro: Lite.
2. RAM total abaixo de 3 GB: Lite. É um limite inicial, sujeito às medições reais.
3. Demais casos: Performance.

Economia de bateria ou animações desativadas no sistema suspendem as animações sem mudar o perfil. Duas falhas em dez minutos no perfil Performance fazem o aplicativo reabrir em Lite, até que um perfil seja escolhido de novo.

## Testes automáticos

| Onde | O quê |
|---|---|
| JVM | Comandos, módulos, detecção de perfil, proteção contra falhas, limites e cálculos |
| Emuladores API 27 e API 35 | Interface nos dois perfis, rotação, troca de perfil, autoteste, 10 aberturas a frio, 1.000 eventos aleatórios e RAM |

O emulador de Android 8.1 exige pelo menos 1,5 GB de RAM. Por isso, ele não reproduz o 1 GB do J2 Core, e o comportamento com pouca memória só pode ser comprovado no aparelho.

### Resultados de 25/12/2026, em emulador sem aceleração

| Verificação | Android 8.1 (1,5 GB) | Android 15 (4 GB) |
|---|---|---|
| Abertura do aplicativo | Aprovada | Aprovada (uma vez) |
| Perfil automático | Lite | Performance |
| 6 testes de interface | Aprovados | **Inconclusivos**: o emulador ficou instável |
| Pior de 10 aberturas a frio | 3,99 s | Não medida |
| 1.000 eventos aleatórios | Sem falhas | Não executado |
| RAM após uso (PSS total) | 17 MB | Não medida |

## Roteiro no aparelho real, sem computador

| Área | Passos | Aprovado quando |
|---|---|---|
| Compatibilidade | Instalar; abrir as 4 telas e os 12 módulos; girar a tela; usar a maior fonte do sistema | Nada cortado ou inacessível |
| Perfil | Conferir o perfil Automático; alternar Lite e Performance | Perfil esperado; escolha mantida ao reabrir |
| Desempenho | Abrir a frio 10 vezes | Pior abertura abaixo de 5 s |
| Memória | Usar por 5 minutos e medir; executar o autoteste | Dentro da meta; autoteste aprovado |
| Estabilidade | Usar por 30 minutos, alternando com outros aplicativos | "Nenhuma falha registrada" |
| Bateria | Medir 30 minutos de uso com a tela ligada e, separadamente, 8 horas em repouso | Comparar com o mesmo período sem o aplicativo |

A medição de bateria considera o aparelho inteiro. Só a comparação entre períodos semelhantes, com e sem o aplicativo, é informativa.

Ao terminar, use **Compartilhar relatório** e registre aqui a data, a versão e os resultados.
