# IV de bolso · beta para Android

O aplicativo funciona sem o servidor Python. A versão de teste é destinada a celulares ARM64 com Android 11 ou superior. A compilação usa o SDK 35 e o modelo latino do ML Kit incorporado.

## Primeiro uso no Galaxy S23 FE

1. Copie o APK para o celular e abra em Meus Arquivos. Se o sistema pedir autorização para instalar a partir dessa fonte, confira o arquivo antes de permitir. Revogue essa autorização após instalar.
2. Abra **IV de bolso** e toque em **Permitir sobreposição**. Procure IV de bolso na lista de aplicativos e habilite a permissão. Volte ao app.
3. Toque em **Iniciar captura**. Se disponível, escolha compartilhar somente o Pokémon GO. O Android solicita autorização a cada nova sessão.
4. Em modo retrato, abra a avaliação de um Pokémon e espere as barras pararem. Com **Ler e salvar sozinho** ligado, o cartão aparece sem tocar em nada; deslize para o próximo. Com a opção desligada, toque em **IV** e depois em **Salvar**.
5. Mantenha **IV** pressionado e solte para encerrar. Também é possível parar pela tela inicial do app ou pelo indicador de captura do sistema.

Para atualizar, instale o APK novo por cima do antigo. Não desinstale, ou a coleção salva será apagada.

## O que o app faz

- **Identificação:** o nome lido é comparado com a lista do PvPoke. Entre formas com o mesmo nome (Kanto e Alola), vale a que tem exatamente o PC, o PS e os IVs lidos em algum nível. Se mais de uma servir, o cartão mostra botões. Números que não servem para nenhuma não são salvos.
- **Copiar nome:** gera o apelido pelo modelo escolhido e copia. Você cola no jogo.
- **Minha coleção:** filtros, análise completa (PvP, fortalecer, evoluir, purificar), correção, CSV e busca do jogo para os candidatos a transferir.
- **Pokédex, Reides e Montar time PvP:** funcionam sem a captura.

## Limites

- Sombrosos: marque no botão **Sombroso** do cartão. O app não reconhece brilhantes, trajes, golpes nem o clima.
- Dois Pokémon com nome, PC, PS e IVs idênticos contam como um só.
- Depois de fortalecer ou evoluir, a nova leitura vira outro registro. Exclua o antigo.
- Reides são uma estimativa, sem esquivas. Golpes recentes podem não ter dados.
- Lendários, míticos e Ultracriaturas nunca são sugeridos para transferência. Mesmo assim, confira um por um: a transferência não tem volta.

## Privacidade

O app não tem permissão de internet, não grava imagens, não acessa a conta e não controla o jogo. Só os dados lidos ficam em um banco de dados neste celular. Ao compartilhar a tela inteira, outros aplicativos também passam pela captura. Encerre a sessão ao terminar.

## Atualizar os dados do jogo

Apague `ferramentas/cache`, execute `python ferramentas/gerar_dados.py` e recompile.

## Desenvolvimento

Abra esta pasta no Android Studio com JDK 17, Gradle 8.9, Android SDK Platform 35 e Build Tools 34.0.0. Com o Gradle disponível no PATH, execute `gradle :app:testDebugUnitTest :app:assembleDebug`. O APK fica em `app/build/outputs/apk/debug/app-debug.apk`. Neste computador, o script `compilar.ps1` usa as ferramentas locais já baixadas.

