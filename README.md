# M-inteligence

**M.O. INTELLIGENCE 5.0** é um assistente pessoal em desenvolvimento, em português do Brasil.

> **Estágio: Alfa 4, versão de testes.** Os 12 módulos, a memória, os lembretes e os comandos funcionam no aparelho, sem internet. A IA generativa depende de o proprietário ligar o servidor dele e ainda não foi testada com o serviço real.

## O que há aqui

| Caminho | Conteúdo |
|---|---|
| `index.html` | Protótipo web original, Alpha 0.2 (preservado) |
| [`alpha2.html`](alpha2.html) | Protótipo web Alfa 2 Lite, a versão web mais completa (preservado) |
| `android/` | Aplicativo Android nativo em Kotlin |
| `backend/` | Servidor de IA para Cloudflare Workers |
| `.github/workflows/android.yml` | Testes e compilação do APK na nuvem |
| [`docs/INSTALAR.md`](docs/INSTALAR.md) | Como baixar e instalar o APK pelo celular |
| [`docs/IA.md`](docs/IA.md) | Como ligar a inteligência artificial |
| [`docs/COMPATIBILIDADE.md`](docs/COMPATIBILIDADE.md) | Metas, testes e situação de cada aparelho |
| [`docs/PLANO.md`](docs/PLANO.md) | Etapas, arquitetura e decisões |
| [`docs/CONTINUIDADE.md`](docs/CONTINUIDADE.md) | Como retomar o trabalho e pontos de recuperação |

Os dois arquivos HTML são idênticos aos do commit `78ae970`, estado do projeto antes do aplicativo Android.

## Aplicativo Android

- Android 8.1 ou superior (`minSdk 27`, `targetSdk 36`).
- Conversa em português com comandos locais ("gastei 50 no mercado", "lembrar de ligar amanhã às 9h") e IA opcional.
- Memória permanente com diretrizes, fatos e conhecimentos, e importação do ChatGPT.
- Voz por toque e respostas faladas, com os serviços do aparelho.
- 12 módulos: tarefas, clientes, propostas, finanças, pesquisa, memória, rotinas, segurança, MO CRIATIVE, projetos, notas e diagnóstico.
- Lembretes e rotinas sem serviço em segundo plano, cópia de segurança e bloqueio pela senha do celular.
- Perfis **Automático**, **Lite** e **Performance**, com detecção pela memória do aparelho.
- Diagnóstico, autoteste e medição de bateria no próprio celular, sem computador.
- Permissões: internet (só para o seu servidor), microfone e notificações (pedidas no primeiro uso), alarmes e início com o aparelho.
- Sem bibliotecas externas além da biblioteca padrão do Kotlin.

### Compilar

A compilação é automática a cada envio para a branch de desenvolvimento. Para compilar em um computador com JDK 21 e o SDK do Android 36:

```bash
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

## Segurança

Este repositório é público. Não inclua chaves de API, senhas, chaves de assinatura, endereços de servidores privados ou dados pessoais.
