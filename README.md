# M-inteligence

**M.O. INTELLIGENCE 5.0** é um assistente pessoal em desenvolvimento, em português do Brasil.

> **Estágio: Alfa 3, versão de testes.** Tudo funciona localmente, com respostas programadas. Ainda não há IA generativa, voz, memória permanente, automações nem conexão com a internet.

## O que há aqui

| Caminho | Conteúdo |
|---|---|
| `index.html` | Protótipo web original, Alpha 0.2 (preservado) |
| [`alpha2.html`](alpha2.html) | Protótipo web Alfa 2 Lite, a versão web mais completa (preservado) |
| `android/` | Aplicativo Android nativo em Kotlin |
| `.github/workflows/android.yml` | Testes e compilação do APK na nuvem |
| [`docs/INSTALAR.md`](docs/INSTALAR.md) | Como baixar e instalar o APK pelo celular |
| [`docs/COMPATIBILIDADE.md`](docs/COMPATIBILIDADE.md) | Metas, testes e situação de cada aparelho |
| [`docs/PLANO.md`](docs/PLANO.md) | Etapas, arquitetura e decisões |

Os dois arquivos HTML são idênticos aos do commit `78ae970`, estado do projeto antes do aplicativo Android.

## Aplicativo Android

- Android 8.1 ou superior (`minSdk 27`, `targetSdk 36`).
- 12 módulos originais, com indicação clara do que está disponível, é informativo ou está planejado.
- Perfis **Automático**, **Lite** e **Performance**, com detecção pela memória do aparelho.
- Diagnóstico, autoteste e medição de bateria no próprio celular, sem computador.
- Nenhuma permissão solicitada, nem acesso à internet.
- Sem bibliotecas externas além da biblioteca padrão do Kotlin.

### Compilar

A compilação é automática a cada envio para a branch de desenvolvimento. Para compilar em um computador com JDK 21 e o SDK do Android 36:

```bash
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

## Segurança

Este repositório é público. Não inclua chaves de API, senhas, chaves de assinatura, endereços de servidores privados ou dados pessoais.
