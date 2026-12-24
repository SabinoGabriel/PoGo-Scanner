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
- **PvP no cartão:** posição dos IVs na evolução final (GL, UL e LM), até o nível 50. Toque em **Mais** para ver cada estágio, com nível e PC.
- **Copiar nome:** gera o apelido pelo modelo escolhido e copia. Você cola no jogo.
- **Minha coleção:** filtros, destaques, análise completa (PvP, fortalecer, evoluir, purificar), correção e CSV.
- **Ler golpes:** no cartão, toque em **Mais** e **Ler golpes**. Feche a avaliação e role a tela do Pokémon até os golpes. Também dá para informar à mão em **Minha coleção**.
- **Fortaleceu ou evoluiu:** ao ler de novo, o cartão oferece **Comparar** com o registro antigo antes de atualizar.
- **Reides e Atacantes por tipo:** sua equipe como está, com os melhores golpes ou evoluída no nível 40.
- **Exportar:** `colecao.csv`, `pvp.csv` e `reides.csv`. A coluna `pokemon_id` é a mesma nos três e não muda ao fortalecer, evoluir ou restaurar o backup. CSVs antigos continuam aceitos.
- **Pokédex, Reides e Montar time PvP:** funcionam sem a captura.

## Nomes para copiar

**Copiar nome** oferece o nome normal e um nome de PvP para cada evolução e liga em que o IV é bom. Um Charmander 0/13/15 pode ser copiado como `Chariz⁶²Ⓤ100`: Charizard, IV 62%, Ultraliga, melhor que 100% das combinações. Se nenhuma liga passar do mínimo, a evolução final de cada liga ainda é oferecida, com o aviso "abaixo do mínimo". Os códigos `{liga}`, `{pvp}` e `{pos}` também funcionam no nome normal: ele usa a evolução e a liga em que o IV é melhor. A espécie salva continua sendo a que foi lida, e o app reconhece o Charmander com nome de Charizard.

O mínimo compara a **posição** entre as 4096 combinações de IV: 90% são as 410 melhores. Ele não usa o produto dos atributos, que passa de 95% até para IVs ruins. Os modelos, o mínimo e as letras das ligas ficam em **Nomes para copiar**, na tela inicial. O mínimo também muda no cartão, em **Mais > Mínimo de PvP**.

## Limites

- Sombrosos: marque no botão **Sombroso** do cartão. O app não reconhece brilhantes, sortudos, trajes nem o clima.
- Se nome, PC, PS e IVs já estiverem salvos, o cartão fica laranja. Toque em **É outro** se for um exemplar diferente.
- **Comparar** aparece quando os IVs são iguais e o PC subiu. Dois irmãos com os mesmos IVs também causam a pergunta: confira antes de tocar.
- Reides são uma estimativa, sem esquivas. Golpes recentes podem não ter dados.
- O app não sugere transferências nesta versão. Estar fora dos destaques não significa que o Pokémon pode ser descartado.

## Privacidade

O app não tem permissão de internet, não grava imagens, não acessa a conta e não controla o jogo. Só os dados lidos ficam em um banco de dados neste celular. Ao compartilhar a tela inteira, outros aplicativos também passam pela captura. Encerre a sessão ao terminar.

## Atualizar os dados do jogo

Apague `ferramentas/cache`, execute `python ferramentas/gerar_dados.py` e recompile.

## Desenvolvimento

Abra esta pasta no Android Studio com JDK 17, Gradle 8.9, Android SDK Platform 35 e Build Tools 34.0.0. Com o Gradle disponível no PATH, execute `gradle :app:testDebugUnitTest :app:assembleDebug`. O APK fica em `app/build/outputs/apk/debug/app-debug.apk`. Neste computador, o script `compilar.ps1` usa as ferramentas locais já baixadas.

