# IV de Bolso — correções e melhorias

Revisão de 27/12/2026 sobre a versão 0.4.5 (código 10), commit b431930. Este plano registra propostas. As regras de AGENTS.md valem em todas as etapas.

## Prioridade para o próximo teste

Ao passar de Shellos para Vanillite, desabilitar imediatamente as ações do cartão anterior. Se a leitura falhar, indicar o dado ausente. Só permitir copiar ou salvar quando os dados forem do Pokémon em tela. Essa sequência testa a troca de tela e a leitura incompleta de uma vez.

Antes de definir a fonte da espécie, avaliar no jogo um Pokémon renomeado e uma forma regional. Comparar o texto do líder, o apelido, os doces e o tipo. Registrar o modelo, a versão do Android e a versão instalada. O primeiro aparelho de referência é o Galaxy S23 FE.

## Diagnóstico dos 17 itens

Os caminhos Kotlin abaixo são relativos a android/app/src/main/java/br/local/pogoscan/. Relatos de uso e simulações do documento original não equivalem a testes executados nesta revisão.

| ID | Evidência e mudança proposta | Como conferir |
|---|---|---|
| D1 | Dex.kt exige nome, PC, PS e IV para Raw.complete. Resolver leituras parciais antes de salvar. | Com um valor ausente, aceitar apenas resultado inequívoco. |
| D2 | Appraisal.kt procura o nome a partir da linha de PS. Separar as duas buscas. | Ocultar o PS de Tympole e ainda localizar o nome. |
| D3 | O padrão exige barra e PS ou HP. Aceitar variantes de OCR dentro da região correta. | Testar 67 / 67 P5, 67 I 67 PS, vida parcial e textos alheios. Usar PS máximo. |
| D4 | O PC visível falhou nos exemplos. A causa visual segue em aberto. | Comparar o texto lido com o print e conferir a recuperação pelo PS. |
| D5 | Uma letra basta no filtro atual. O+ pode passar. | Rejeitar o símbolo isolado e preservar nomes como Ho-Oh e Nidoran♀. |
| D6 | Dex.identify parte do nome e tenta também prefixos de apelidos. | Testar apelido arbitrário e nome de outra espécie. Cruzar as pistas com os números. |
| D7 | ScanService grava correções em aliases e Dex as prioriza se os números fecharem. | Corrigir só o exemplar. Preservar a tabela antiga sem consultá-la nem alimentá-la. |
| D8 | Uma faixa do jogo cobre o PC em um print. | Usar PS se for suficiente. Caso contrário, aguardar nova imagem. |
| D9 | Um IV lido errado pode fechar a conta. O modo automático já compara duas leituras consecutivas. | Medir erros persistentes em vários quadros antes de aumentar a espera. |
| D10 | ScanService.choose substitui PC ou PS ausente por zero. Há também acessos forçados a campos opcionais. | Distinguir dado ausente de incompatibilidade. Escolher espécie sem nome ou número não pode fechar o app. |
| D11 | O cartão pode ficar ativo enquanto a nova leitura estabiliza. Há limpeza condicional após quatro quadros sem barras. | Trocar rapidamente, inclusive entre IVs iguais. Ignorar respostas atrasadas da tela anterior. |
| D12 | O cartão compacto esconde Sombroso em Mais. | Mostrar estado e correção direta, com acesso a golpes e PvP. |
| D13 | O cartão expandido cobre conteúdo nos prints. | Conferir nome, PC, avaliação e controles com diferentes tamanhos de fonte e tela. |
| D14 | A busca por Purificar ou Purify usa a imagem reconhecida. O botão pode estar coberto. | Associar a pista à mesma página e limpar ao deslizar. Distinguir desconhecido de normal. |
| D15 | Darumaka repetido em Reides é um relato. Store.save já compara registros. | Comparar IDs na coleção, na lista de candidatos e no time antes de alterar a deduplicação. |
| D16 | Já existe “É o mesmo: atualizar”. Ignorar a confirmação pode deixar duas entradas. | Testar evolução, fortalecimento, dois exemplares distintos e desfazer. |
| D17 | A versão consta no Gradle e falta na tela inicial. | Exibir a versão do pacote instalado sem repetir a constante no código. |

## Casos conferidos com os dados do app

Recalculei PC e PS usando pokemon.tsv, levels.tsv e as fórmulas de Dex.kt, percorrendo os níveis disponíveis para cada espécie e IV. A conta verifica os dados esperados. O reconhecimento de imagens ainda precisa ser testado.

| Espécie | PC | PS | ATQ/DEF/PS | Nível | Variação a testar |
|---|---:|---:|---|---:|---|
| Snorlax | 673 | 125 | 6/9/5 | 8 | Sem PC, recuperar 673. Com 678 e PS 125, rejeitar. |
| Vanillite | 824 | 92 | 14/2/13 | 30 | Sem PS, recuperar 92. Sem PC, aguardar nova leitura. |
| Tympole | 253 | 67 | 0/11/3 | 13 | Sem PS, recuperar 67. O zero de ataque é válido. |
| Shellos | 169 | 62 | 4/15/13 | 6 | Deslizar para Vanillite e tentar copiar imediatamente. |
| Timburr sombroso | 277 | 69 | 15/8/3 | 8 | Recuperar PC e manter o estado apenas nessa página. |
| Sewaddle | 651 | 95 | 12/4/15 | 25 | Ignorar O+ e recuperar PC se a espécie estiver confirmada. |
| Darumaka de Galar | 1087 | 130 | 4/13/9 | 29 | Unova tem os mesmos atributos. Usar Gelo ou pedir a forma. |

**Contraexemplo real.** Com 92 PS, Vanillite admite PC 824 no nível 30, 831 no 30,5 e 838 no 31. A espécie e os IVs são os mesmos. Escolher o primeiro candidato poderia alterar a recomendação de investimento.

## Sequência de entrega proposta

1. **Preparação.** Exportar a coleção, registrar total e IDs, executar testes de referência, mostrar a versão instalada na tela inicial (D17) e comparar certificados com o APK publicado. Avançar após instalar por cima, conferir versão e total inalterado e obter aprovação. Se a assinatura divergir, preservar a instalação. Não divulgar a chave.
2. **Leitura.** Escrever os testes acima. Usar o tipo para separar formas com atributos iguais. Se ainda houver empate (Genesect, Keldeo ou Kyurem), perguntar. Manter a dupla leitura automática e avaliar essa proteção no modo manual. Aceitar frase em duas linhas, com variações de espaços e acentos. Se a frase repetir o apelido, usar família dos doces, tipo e números. Não guardar localização. Se faltarem ambos os números ou houver conflito, repetir e oferecer correção manual. Exibir texto de diagnóstico sob demanda, ocultando dados pessoais. Para avançar, testar 50 Pokémon seguidos, com pelo menos 48 leituras sem ajuda e nenhum IV errado salvo.
3. **Cartão.** Invalidar ações antigas ao deslizar, mesmo durante o OCR. Mostrar estado sombroso, golpes e ligas em espaço limitado. Distinguir leitura em andamento, já salvo e falha. Evitar uma fila de revisão a cada releitura. Para avançar, passar por 30 Pokémon seguidos sem exibir o cartão anterior.
4. **Coleção.** Preservar IDs, golpes e correções na migração. Registrar data, família, gênero, peso e altura quando disponíveis. Releitura idêntica não gera pergunta nem pendência. Na evolução ou fortalecimento com um único candidato forte, atualizar automaticamente e guardar o registro anterior. “É outro” desfaz a atualização. Se houver dúvida ou faltar a data antiga, perguntar antes de unir. Peso e altura podem mudar na evolução. Aumento de dois pontos por IV, limitado a 15, é pista de purificação. Permitir corrigir números e juntar registros manualmente. Para avançar, identificar corretamente 10 sombrosos e 10 comuns, reler sem duplicar e evoluir mantendo o registro e a data.
5. **Privacidade e restauração.** Antes de persistir imagens, atualizar os avisos e permitir desativar o recurso. Recortar apenas a área necessária e descartar imagens se não for possível ocultar o local. Manter só a última imagem privada por registro e removê-la junto com ele. Testar CSV legado e ZIP com imagens em uma coleção separada.
6. **Revisão das telas.** Priorizar seis atacantes por reide, ranking por tipo, três integrantes distintos no PvP e exportações. Conferir buscas no jogo, golpes desconhecidos, limites de PC, forma regional e consistência entre tela e CSV. Depois revisar Pokédex e apelidos. Registrar os defeitos antes de ampliar o escopo.

## Lixeira sugerida — revisão do patch

Usar apenas o patch atualizado na etapa da lixeira. Conferir a exclusão dos sombrosos do ranking de defensores antes de aplicar. Para avançar, o responsável pela coleção deve conferir pessoalmente 30 sugestões.

- A proposta reserva seis atacantes por tipo, três por espécie competitiva em cada liga, dez por liga, seis defensores e um por Mega. Preserva o melhor de cada uso, lendários, míticos, Ultracriaturas, IV acima ou igual ao limite configurado (91% por padrão) e sombrosos que chegam a 100% purificados.
- Sombrosos participam do ataque e não ocupam vagas de defesa de ginásio. Cobrir essa regra com teste.
- Manter favoritos incluídos por padrão na busca, conforme decisão do usuário. Separar sombrosos, conferir Dinamax e duplicatas e testar golpes exclusivos já aprendidos. Verificar também o caso em que filtrar golpes de elite deixa a lista vazia.
- A busca do jogo combina espécie, PC e PS e pode alcançar exemplares fora da coleção. Conferir os resultados individualmente. O aplicativo só deve sugerir e copiar a busca. A transferência fica com o jogador.

## Melhorias futuras

- **Uso diário.** Leitura de golpes ao rolar, modo para sequência de sombrosos com indicador persistente, comparação de totais por família, filtros de dados ausentes e ficha com evoluções lado a lado.
- **Apelidos.** Priorizar Great e Ultra no cartão, tornar Master opcional sem retirar a análise de utilidade, aproveitar o limite configurável e testar nomes com G/U, percentuais elevados e IVs de ⓪ a ⑮ no teclado do jogo.
- **Organização.** Separar a recuperação de registros excluídos por 30 dias das sugestões de transferência no jogo. Avaliar cinco abas, introdução guiada, custos de investimento e identificação de Dinamax por exemplar.
- **Distribuição.** Avaliar APK assinado em Releases com verificação de certificado. A integração com Data-Engineering-Pokemon-Go continua em aberto.
