# Desenvolvimento e contribuições

Para instalar o aplicativo, use o [guia de uso](README.md). Para trabalhar no leitor de vídeo e imagens, siga o [guia de Python](scanner/README.md). Os dois programas podem ser desenvolvidos separadamente.

<a id="relatar"></a>
## Relatar um problema

[Abra uma issue](https://github.com/SabinoGabriel/PoGo-Scanner/issues) e informe a versão, o dispositivo, o sistema operacional, o idioma do jogo, os passos para reproduzir, o resultado esperado e o observado. Para erros de reconhecimento, inclua os valores corretos e os valores lidos. Para um erro de PvP, indique também a forma, a liga, o nível e os IVs.

Remova dados pessoais de qualquer imagem ou registro. Não publique códigos de treinador, localização, notificações, backups da coleção, links de sessão do scanner web nem chaves de assinatura.

## Operar as atualizações

O fluxo [catalogo.yml](.github/workflows/catalogo.yml) roda na main diariamente às 08h23 UTC, por disparo manual e quando o gerador ou o fluxo muda. O repositório precisa ser público, com Actions habilitado e permissão de escrita para o job de publicação na ramificação `catalogo`. Nenhuma chave Android é necessária. Uma falha de coleta ou de teste interrompe o fluxo antes da publicação. Consulte o histórico de Actions para verificar a última coleta.

O gerador usa cache novo no CI. A suíte Android lê as tabelas recém-geradas. O empacotador publica `indice.txt` (esquema, horário Unix, SHA-256) e `catalogo.dat` (quatro TSV em UTF-8 separados por form feed) em um único commit quando o conteúdo muda. O cliente aceita apenas HTTPS nos caminhos públicos fixos e verifica o hash, o esquema, os limites e as referências antes da gravação atômica. O hash detecta corrupção. A confiança na origem depende do HTTPS e do controle do repositório.

Para anunciar um APK após a aprovação, inclua no **segundo commit**, junto com o README, a atualização de [android/versao.txt](android/versao.txt). Use uma linha com `versionCode versionName SHA_COMPLETO_DO_COMMIT_COM_APK`. Aponte para o commit que já contém o APK assinado. O cliente só oferece versões de código maior. Não anuncie builds locais.

## Compilar para Android

O projeto está em `android/` e contém os dados necessários para compilar sem executar o gerador de catálogo. A primeira compilação precisa de internet para resolver as dependências.

| Componente | Configuração do projeto |
|---|---|
| JDK | 17 |
| Gradle | 8.9, instalado separadamente. O repositório não inclui o Gradle Wrapper. |
| SDK Android | Platform 35 e Build Tools 34.0.0 |
| Aplicativo | Android 11 ou superior, ARM64, pacote `br.local.pogoscan` |

Use o SDK Manager do [Android Studio](https://developer.android.com/studio) para instalar os componentes. Configure `JAVA_HOME` para o JDK e `ANDROID_HOME` para o SDK, ou indique o SDK em `android/local.properties` com `sdk.dir`. Coloque o executável do [Gradle 8.9](https://gradle.org/releases/) no PATH. Antes de compilar, confira `gradle --version`.

A partir da raiz do repositório, no PowerShell:

```powershell
.\android\compilar.ps1
```

Para usar uma instalação de Gradle fora do PATH, passe `-GradlePath 'C:\caminho\gradle-8.9\bin\gradle.bat'`. Também é possível usar o terminal diretamente:

```sh
cd android
gradle :app:testDebugUnitTest :app:assembleDebug
```

O APK local fica em `android/app/build/outputs/apk/debug/app-debug.apk`. Os relatórios de testes ficam em `android/app/build/reports/tests/testDebugUnitTest/`. O script não substitui o APK distribuído no GitHub.

**Assinatura.** A compilação local usa uma chave de depuração. Um APK com chave diferente não atualiza diretamente o já instalado. Para evitar perda de dados, use um dispositivo de teste ou exporte a coleção antes de trocar de distribuição. Se você mantém a distribuição existente, configure `ANDROID_USER_HOME` para a pasta privada que contém a chave original antes de compilar. Nunca envie chaves ao GitHub. Consulte o [guia de assinatura do Android](https://developer.android.com/studio/publish/app-signing).

## Alterar dados e código

- **Android** — o código Kotlin fica em [pogoscan](android/app/src/main/java/br/local/pogoscan/). Os testes de cálculo, reconhecimento e migração ficam em [src/test](android/app/src/test/java/br/local/pogoscan/).
- **Catálogo** — a partir da raiz, rode `python android/ferramentas/gerar_dados.py` com Python 3.11. O script baixa dados externos e reescreve os TSV em `android/app/src/main/assets/`. Para atualizar sem apagar o cache anterior, passe uma pasta vazia como argumento, por exemplo `python android/ferramentas/gerar_dados.py android/ferramentas/cache/nova-coleta`. Revise as diferenças e recompile. As fontes e seus endereços estão em [gerar_dados.py](android/ferramentas/gerar_dados.py).
- **Python** — instale o Tesseract e as dependências conforme o [guia do scanner](scanner/README.md). Na raiz, rode `python -m pytest -q` com o ambiente virtual ativo.

## Antes de propor mudanças

1. Crie uma branch e descreva o problema e o comportamento esperado.
2. Execute os testes do componente alterado. Para uma correção, inclua um caso de regressão usando dados fictícios.
3. Para mudanças na captura ou interface, registre o que foi validado em um Android real. Os testes locais não exercitam a sobreposição do sistema.
4. Se alterar a estrutura da coleção, teste migração, exportação e reimportação. Confira se `pokemon_id` permanece estável.
5. Revise `git status` e `git diff --cached`. Evite enviar mídias pessoais, dados locais e APKs de desenvolvimento.

## Publicar uma versão de teste

Trabalhe a partir de `develop`. O fluxo [Verificar IV de Bolso](.github/workflows/android.yml) executa os testes JVM e compila o APK nos envios e propostas de alteração que tocam o Android em `develop` ou `main`. Os relatórios ficam disponíveis por sete dias. A compilação do servidor usa uma chave temporária e não é distribuída.

Para testar pelo ramo, salve o APK local assinado com nome versionado em `android/`, confira o certificado contra o APK anterior e faça o commit do binário. Em outro commit, aponte o README para o primeiro commit pelo SHA completo. Confira o SHA-256 do arquivo baixado. O ramo de testes não altera o aviso da versão estável.

Para uma futura publicação por GitHub Releases, abra um rascunho com uma tag referente ao commit verificado, use as notas do [histórico](CHANGELOG.md), marque o pré-lançamento se ainda houver testes pendentes e anexe apenas o APK assinado e seu SHA-256. A configuração de notas está em [release.yml](.github/release.yml). A publicação de um Release é independente da atualização da `main`.

### Distribuição estável

O mantenedor deve atualizar `versionCode` e `versionName` em [app/build.gradle](android/app/build.gradle), executar os testes e verificar a assinatura do APK com `apksigner verify --print-certs`. Compare o certificado com o da versão anterior. Somente depois substitua intencionalmente `android/IV-de-bolso.apk`. Atualize o link de download, a versão e o SHA-256 no README. Um link fixado em um commit precisa apontar para um commit que já contenha o novo binário.
