# Baixar e instalar o APK pelo celular

O APK é uma **versão de testes**, compilada pelo GitHub Actions.

## Baixar

1. No navegador do celular, entre na sua conta em `github.com`. O GitHub exige login para baixar.
2. Abra <https://github.com/marcosbrabo45-lab/M-inteligence/actions/workflows/android.yml>.
3. Toque na execução mais recente com ✓ verde.
4. Role até **Artifacts** e toque em `MO-Intelligence-alfa4-N.apk`.

Se a lista **Artifacts** não aparecer, ative **Site para computador** no menu do navegador. Se o link abrir o aplicativo do GitHub, mantenha o dedo sobre ele e escolha abrir no navegador.

Cada APK fica disponível por 30 dias.

## Instalar

1. Abra o arquivo baixado.
2. Se o Android pedir, permita **instalar apps desconhecidos** para o navegador ou gerenciador de arquivos.
3. Toque em **Instalar**.
4. Depois, desative essa permissão.

O Play Protect pode avisar que não conhece o desenvolvedor. Isso é esperado em uma versão de testes. Instale apenas arquivos baixados da página acima.

Em aparelhos Xiaomi, o HyperOS pode exibir uma contagem regressiva e avisos adicionais.

## Atualizar sem perder dados

Enquanto não houver uma assinatura estável, cada compilação usa uma chave diferente e o Android recusa instalar uma sobre a outra ("App não instalado"). **Desinstalar apaga seus registros.** Por isso:

1. No aplicativo, abra **Segurança → Salvar cópia** e guarde o arquivo.
2. Desinstale a versão anterior e instale a nova.
3. Abra **Segurança → Restaurar cópia** e escolha o arquivo.
4. Configure de novo a conexão com a IA. O código de acesso não faz parte da cópia.

A versão Alfa 3 não guardava registros; ao sair dela, basta desinstalar.

### Assinatura estável

Com dois segredos no GitHub, os próximos APKs passam a atualizar o anterior sem desinstalar. A chave é criada com `android/scripts/criar-chave.sh`, em um ambiente de confiança, e **nunca** deve ser colocada no repositório. Depois, em **Settings → Secrets and variables → Actions** do repositório, crie:

- `MO_KEYSTORE_BASE64`: o conteúdo do arquivo gerado
- `MO_KEYSTORE_PASSWORD`: a senha escolhida

Guarde uma cópia da chave e da senha: sem elas, volta a ser necessário desinstalar.

## Testar e enviar os resultados

1. Feche o aplicativo pela tela de recentes e abra de novo. Repita 10 vezes para medir a abertura.
2. Em **Sistema**, toque em **Executar autoteste** e aguarde cerca de 20 segundos.
3. Toque em **Compartilhar relatório** e envie o texto.

Faça isso nos dois celulares. No Redmi, repita com o perfil Lite. O roteiro completo está em [COMPATIBILIDADE.md](COMPATIBILIDADE.md).
