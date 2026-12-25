# Baixar e instalar o APK pelo celular

O APK é uma **versão de testes**, compilada pelo GitHub Actions.

## Baixar

1. No navegador do celular, entre na sua conta em `github.com`. O GitHub exige login para baixar.
2. Abra <https://github.com/marcosbrabo45-lab/M-inteligence/actions/workflows/android.yml>.
3. Toque na execução mais recente com ✓ verde.
4. Role até **Artifacts** e toque em `MO-Intelligence-alfa3-N.apk`.

Se a lista **Artifacts** não aparecer, ative **Site para computador** no menu do navegador. Se o link abrir o aplicativo do GitHub, mantenha o dedo sobre ele e escolha abrir no navegador.

Cada APK fica disponível por 30 dias.

## Instalar

1. Abra o arquivo baixado.
2. Se o Android pedir, permita **instalar apps desconhecidos** para o navegador ou gerenciador de arquivos.
3. Toque em **Instalar**.
4. Depois, desative essa permissão.

O Play Protect pode avisar que não conhece o desenvolvedor. Isso é esperado em uma versão de testes. Instale apenas arquivos baixados da página acima.

Em aparelhos Xiaomi, o HyperOS pode exibir uma contagem regressiva e avisos adicionais.

## Atualizar

Nesta fase, cada compilação é assinada com uma chave temporária diferente. Por isso, **desinstale a versão anterior antes de instalar a nova**. O único conteúdo perdido são o perfil escolhido e o histórico de medições.

Se aparecer "App não instalado", esse é o motivo mais provável.

## Testar e enviar os resultados

1. Feche o aplicativo pela tela de recentes e abra de novo. Repita 10 vezes para medir a abertura.
2. Em **Sistema**, toque em **Executar autoteste** e aguarde cerca de 20 segundos.
3. Toque em **Compartilhar relatório** e envie o texto.

Faça isso nos dois celulares. No Redmi, repita com o perfil Lite. O roteiro completo está em [COMPATIBILIDADE.md](COMPATIBILIDADE.md).
