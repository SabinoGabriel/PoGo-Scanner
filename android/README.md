# Guia do IV de Bolso para Android

[Baixar e instalar](../README.md) · [Exportar a coleção](#exportacao) · [Resolver problemas](#problemas) · [Compilar o app](../CONTRIBUTING.md)

## Captura e privacidade

A sobreposição coloca o botão **IV** e o cartão acima do jogo. A captura permite ler a tela durante a sessão. A notificação de serviço indica quando a captura está ativa. O Android solicita autorização a cada sessão.

O reconhecimento de texto usa o modelo local do ML Kit. O aplicativo mantém quadros temporários em memória e grava os registros da coleção no aparelho. Não salva capturas em disco. A partir da 0.4.7, o app solicita acesso à internet para consultar atualizações. O atualizador não envia imagens, nomes, leituras nem a coleção. O GitHub recebe os dados normais de uma conexão, como o endereço IP. Prefira compartilhar só o jogo quando essa opção estiver disponível.

Arraste **IV** para reposicionar. Para encerrar, mantenha o botão recolhido pressionado e solte ou use **Encerrar captura** na tela inicial.

<a id="atualizacoes"></a>
## Catálogo e atualizações

Na versão 0.4.7 ou superior, abra **Catálogo e atualizações** na tela inicial. Toque em **Verificar atualizações** para consultar os dados e a versão do app. A opção **Verificar diariamente** começa desligada. Ao ativá-la, o Android agenda consultas inclusive após reiniciar o celular. Conectividade e economia de bateria podem atrasar a execução. A consulta pode usar dados móveis.

O app compara o SHA-256 do catálogo e só baixa o pacote se houver mudanças. Depois de validar as quatro tabelas, ele recalcula as recomendações ao reabrir os times, sem precisar reler os Pokémon. Se o download falhar, continue usando os dados anteriores e tente novamente mais tarde. A data de verificação indica a consulta ao GitHub, não a data de cada fonte.

Se houver outro APK, o botão **Baixar versão** abre o navegador. Se as notificações estiverem permitidas, o app também avisa quando detectar uma versão nova. Exporte a coleção antes de instalar por cima. O catálogo nunca instala um APK automaticamente.

## Catalogar e conferir

1. Ative **Salvar sozinho** para registrar vários exemplares. Passe de um para outro com a avaliação aberta e espere o cartão atualizar. No modo manual, use **IV → Salvar**.
2. Confira o PC, o PS máximo e os IVs de ataque, defesa e PS. Se houver dúvida de espécie ou forma, o app aguarda sua escolha antes de salvar. Use **Corrigir** no cartão ou **Minha coleção → exemplar → Corrigir espécie**. A correção mantém o registro e pede confirmação antes de remover golpes incompatíveis.
3. Se aparecer **É outro**, confirme só quando houver dois exemplares distintos com os mesmos dados. Uma troca rápida pode passar despercebida. Compare a contagem com a quantidade de exemplares lidos.
4. Após fortalecer ou evoluir, procure **Comparar com…**. Confira os dois registros antes de usar **É o mesmo: atualizar**. Isso mantém o identificador anterior. Se forem diferentes, mantenha os dois.
5. Confira **Sombroso** na faixa ou em **Detalhes**. A leitura pode detectar o texto de purificação, mas não reconhece todos os ícones, trajes, brilhantes ou sortudos.

### Faixa, arco e correção na 0.5.2

Toque no aviso de leitura para examinar o resultado. Confira o estado **Sombroso** e abra os detalhes para consultar o nível, os golpes e as ligas. Quando faltar um atributo, use **Ver texto lido** para conferir as barras ou **Corrigir** para preencher os números manualmente. A combinação de espécie, PC, PS e IVs precisa ser possível. Confira no jogo antes de salvar.

Em **Início → Ajustes**, escolha o tema, a exibição do arco e o nível máximo do arco. Use o limite de fortalecimento disponível no jogo. O nível é calculado pelos atributos. Um ponto compatível no arco confirma a estimativa. Uma divergência gera um aviso sem impedir a leitura. O alinhamento depende do aparelho e da área compartilhada.

### Ficha do Pokémon

Em **Minha coleção**, procure pelo nome, apelido ou PC exato e toque em um exemplar. A ficha reúne IVs, PC, PS, nível, captura e golpes. Os filtros e a ordenação continuam disponíveis na lista.

- **PvP por fase** compara a Grande Liga e a Ultraliga nas etapas que atingem a nota mínima de destaque e ainda cabem no limite de PC. Toque em **Calcular custo** para abrir a simulação com a fase e o nível da liga.
- **Fortalecer e evoluir** permite escolher a fase e ajustar o nível de meio em meio ponto. Os atalhos de 1.500 e 2.500 PC buscam o maior nível permitido, até 50. O total soma os doces para fortalecer e evoluir. Se faltar o custo de uma etapa, o total fica a confirmar. A simulação não muda o exemplar.
- **Corrigir dados** permite ajustar espécie, forma, PC, PS, IVs, data de captura e condição de sombroso. Use DD/MM/AAAA ou deixe a data em branco. Confira os valores antes de salvar. A correção preserva o identificador e a data de cadastro e pede confirmação se tiver de remover golpes incompatíveis.

### Como evoluir

Na **Pokédex**, escolha a espécie e a forma para consultar os caminhos de evolução. Em **Minha coleção**, toque em um exemplar e escolha **Como evoluir** para ver também PC e PS estimados no nível e com os IVs atuais. A mesma seção aparece na análise completa.

O guia mostra as condições especiais conhecidas, como itens, horário, clima, gênero e tarefas com o companheiro. Para Tyrogue, mostra apenas os caminhos compatíveis com os IVs lidos. O app não acompanha o progresso das tarefas nem sabe se o exemplar já foi trocado. Confira a silhueta e o custo no jogo antes de gastar doces, especialmente durante eventos.

O desconto por troca só vale para determinadas evoluções. Uma troca muda o dono e recalcula os IVs. Não use as estimativas anteriores para decidir se vale a pena trocar um exemplar valioso. Os custos em doces vêm do catálogo. As regras especiais acompanham a versão do aplicativo.

### Registrar os golpes

Com o exemplar identificado e salvo, abra **Detalhes → Ler golpes**. Feche a avaliação e role até os ataques do mesmo Pokémon. Confirme o exemplar se o PC não estiver visível e indique se existe um segundo golpe carregado quando solicitado. Para corrigir, use **Minha coleção → exemplar → Informar golpes**.

Para começar com uma coleção grande, cadastre os IVs primeiro. Use **Hoje, incluindo golpes estimados** para identificar candidatos. Depois registre os golpes deles e recalcule em **Hoje, só com golpes confirmados**.

## Entender o PvP e os apelidos

Em **Nomes para copiar**, escolha os modelos normal e PvP, o mínimo e as letras da liga. No cartão, toque em **Copiar**. Quando houver só o nome normal, ele é copiado diretamente. Cole o apelido no jogo manualmente.

Abra **Montar por blocos** no modelo desejado. Cada toque adiciona um bloco ao final. Toque de novo para remover. Para mudar a ordem, remova e acrescente os blocos na sequência desejada ou edite o texto. Confira a prévia e o contador de 12 caracteres antes de salvar.

Um Charmander com IV 0/13/15 pode receber o nome `Chariz⁶²Ⓤ100`. A coleção continua registrando Charmander até que você atualize o exemplar.

| Parte | Significado |
|---|---|
| `Chariz` | Evolução avaliada, abreviada para o apelido caber em 12 caracteres |
| `⁶²` | IV geral, calculado a partir de 28 pontos em 45 |
| `Ⓤ` | Ultra-liga. G indica Grande, U indica Ultra e M indica Mestra. As letras também podem aparecer sem círculo. |
| `100` | Primeiro lugar no ranking de IV da espécie nessa liga |

O mínimo padrão de **90%** inclui as 410 primeiras posições entre as 4.096 combinações. A fase evolutiva também precisa atingir a nota competitiva mínima da liga, configurada em **Regras de destaque** (80 por padrão). O modelo `{adp}{liga}{pvp}{nome}` reserva um caractere para cada IV e abrevia o nome, como em `⓪⑬⑮Ⓤ100Chari`.

O modelo padrão de PvP é `{nome}{iv^}{liga}{pvp}`. Troque `{pvp}` por `{pos}` para mostrar a posição ou por `{pvp^}` para usar números sobrescritos. Comece pelo nome para facilitar a releitura. Teste os símbolos em um exemplar antes de renomear vários.

## Montar times

- **Reides** permite escolher chefe, dificuldade, clima e amizade. Compare a equipe atual com o potencial após trocar golpes ou evoluir e fortalecer. O modo ideal usa o catálogo. A simulação estima o dano sem esquivas e considera uma média dos golpes possíveis do chefe.
- **Atacantes por tipo** usa um alvo neutro. Para considerar as fraquezas de um chefe específico, use **Reides**.
- **Montar time PvP** procura três espécies com boas notas e poucas fraquezas compartilhadas. A opção **Considerar evoluções** permite sugerir outras fases. Mesmo desligada, o nível-alvo pode exigir fortalecimento. Confira o custo, os golpes atuais e os recomendados. A seleção não simula confrontos nem define a ordem de entrada.
- **Copiar busca** gera uma consulta para colar no jogo. A combinação de espécie, PC e PS pode incluir exemplares extras. Confira os resultados.

<a id="exportacao"></a>
## Exportação e restauração

Abra **Coleção → Exportar / importar**. Salve os arquivos fora do aplicativo. Ao abrir em uma planilha, use UTF-8, separador ponto e vírgula e trate `pokemon_id` como texto.

| Arquivo | Conteúdo | Pode restaurar a coleção? |
|---|---|---|
| `colecao.csv` | Registros ativos com datas, IVs, nível, espécie, estado sombroso, proteção, golpes e identificador | Sim |
| `lixeira.csv` | Registros arquivados localmente | Sim, voltam para a lixeira |
| `pvp.csv` | Uma linha por estágio e liga elegível, com posição, nota e custos de fortalecimento | Não |
| `reides.csv` | Até 20 atacantes por tipo | Não |
| `reides-todos.csv` | Todos os atacantes classificados por tipo | Não |

Use `pokemon_id` para relacionar as linhas das exportações. No PvP, `percentual` compara o produto dos atributos com o melhor possível. Já `melhor_que_percentual` usa a posição no ranking e corresponde ao filtro de apelidos. Em reides, confira `golpes_confirmados` antes de comparar os atacantes.

Para restaurar, selecione **Importar coleção** e escolha o `colecao.csv` original. Registros com identificador já presente mantêm os dados do celular. Confira a quantidade importada e as linhas ignoradas. Preserve uma cópia sem edições antes de abrir em planilhas. O backup não inclui preferências nem histórico. Para conservar os itens arquivados, exporte também a lixeira. O arquivo `leitura.csv` do scanner Python tem outro formato.

### Revisão e lixeira

Em **Coleção → Lixeira**, consulte sugestões, motivos de reserva, possíveis duplicatas e protegidos. Uma coincidência de atributos não prova que dois registros são o mesmo exemplar. Confira as datas, os golpes e a forma. Abra a ficha para proteger um exemplar ou ver seu histórico. O histórico é local e não faz parte dos CSVs.

Para trabalhar em lote, segure um item, marque os demais e abra **Ações**. Mover um item para a lixeira local retira o registro dos times e relatórios ativos. Abra **Lixeira local** para restaurar. A busca copiável apenas localiza possíveis candidatos no jogo. **Revise cada resultado antes de transferir.** A lixeira do app não desfaz uma transferência feita no Pokémon GO.

### Datas e migração

Exporte um backup antes de instalar. A 0.5.2 migra o banco para a versão 5 e mantém os identificadores. O CSV usa `data_ms` para a última leitura, `cadastro_ms` para o cadastro e `pego_em` para a captura. A importação aceita AAAA-MM-DD e DD/MM/AAAA. Uma data de captura inválida deixa o campo vazio. Leituras sem data preservam a informação anterior. Se o app mostrar duas datas diferentes, escolha **É o mesmo** para manter a data salva ou **É outro** para cadastrar um segundo exemplar.

Se duas formas diferentes coincidirem em PC, PS e IVs, use **É o mesmo** para corrigir o exemplar mostrado ou **É outro** para cadastrar um novo. A escolha vale somente para aquele exemplar.

<a id="problemas"></a>
## Solução de problemas

| Sintoma | O que conferir |
|---|---|
| **Iniciar captura** desativado | Abra **Permitir sobreposição**, encontre IV de bolso e volte após autorizar. |
| Um número não foi lido | O app calcula o PC ou o PS que faltou e escreve “(calculado)”. Se houver mais de um valor possível, ele lê de novo. |
| Leitura não reconhecida | Toque em **Ver texto lido → Copiar texto** e envie junto com o print. O local da captura não aparece nesse texto. |
| Botão visível, mas sem leitura | Confira se compartilhou o jogo, abra a avaliação em retrato e espere as barras pararem. Teste o modo manual. |
| Imagem preta | Encerre e reinicie a sessão. O sistema ou aplicativo de origem pode bloquear a captura. |
| Nenhum atacante confirmado | Registre os golpes da coleção ou use o modo com estimativas para escolher quais conferir primeiro. |
| Atualização recusada | Confira se o APK é da mesma origem e de versão superior. Uma assinatura diferente impede a atualização direta. Exporte os dados antes de qualquer desinstalação. |

Se o problema persistir, [relate o erro](../CONTRIBUTING.md#relatar) sem enviar dados pessoais.
