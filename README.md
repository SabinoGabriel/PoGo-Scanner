# IV de Bolso · PoGo Scanner

Leia a avaliação de um Pokémon no Android, compare suas evoluções para PvP e monte equipes de reide com os exemplares da sua coleção. A leitura funciona offline, sem login. O app não controla o jogo.

**[Baixar o APK de teste 0.5.2 para Android](https://raw.githubusercontent.com/SabinoGabriel/PoGo-Scanner/bb0cc55fdc917eda9b1346f065c927c9f8dce435/android/IV-de-bolso-0.5.2.apk)** · 22,4 MiB · Android 11 ou superior · ARM64

Abra o link acima no celular e confira se o arquivo é **IV-de-bolso-0.5.2.apk**. Esta compilação experimental traz a nova faixa de leitura, a coleção com filtros e a lixeira local. Ela passou nos testes automatizados e ainda precisa de validação no celular. O arquivo sem número de versão continua sendo o da [0.4.7 na main](https://github.com/SabinoGabriel/PoGo-Scanner/tree/main#readme).

> **Antes de instalar**, abra **Minha coleção → Exportar, importar e busca → Exportar coleção** e guarde o `colecao.csv` fora do app. A 0.5.2 substitui a 0.4.9-dev2 ou uma versão anterior no aparelho e atualiza o banco da coleção. O Android normalmente bloqueia a volta direta a essas versões. Instale por cima e confira o total da coleção. Se a instalação falhar, não desinstale o app. Isso apagaria os dados locais.

[Guia do aplicativo](android/README.md) · [Scanner para Windows](scanner/README.md) · [Compilar e contribuir](CONTRIBUTING.md)

## O que testar na 0.5.2

- **Faixa e detalhes.** Leia vários exemplares em sequência. Confira se a faixa deixa os dados do jogo visíveis e se o arco de nível permite tocar na tela.
- **Correção manual.** Em uma leitura incompleta, use **Ver texto lido** ou **Corrigir**. O app só aceita números que combinam com a espécie.
- **Formas e datas.** Releia um exemplar com forma regional já salvo. Se a data de captura for diferente, o app pergunta se é o mesmo.
- **Coleção.** Experimente os filtros, a proteção, a seleção múltipla e o histórico de alterações.
- **Lixeira local.** Mova um registro e restaure. As sugestões servem para revisão. O app não transfere nada no jogo, então confira cada exemplar antes de decidir.
- **Aparência.** Alterne entre os temas em **Início → Ajustes**.

Veja todas as mudanças no [histórico](CHANGELOG.md) e as próximas etapas no [plano de desenvolvimento](ROADMAP.md).

**Problema conhecido.** A importação de CSV ainda aceita linhas em que PC, PS e IVs não combinam com a espécie. Preserve o CSV original e evite editar esses números.

## Primeira leitura

1. Baixe o APK no celular e abra o arquivo. Se o Android solicitar permissão para instalar por essa fonte, autorize apenas se confiar no arquivo e revogue a permissão depois.
2. Abra **IV de bolso → Permitir sobreposição**. Selecione o aplicativo na lista do Android e volte.
3. Toque em **Iniciar captura**. Se possível, compartilhe apenas o Pokémon GO. Encerre a captura antes de abrir telas com informações pessoais.
4. Abra a avaliação de um Pokémon em modo retrato e aguarde as três barras pararem. No modo automático, o cartão aparece e a leitura é salva. No manual, toque em **IV → Salvar**.
5. Confira nome, forma, PC, PS e IVs em **Minha coleção**. Faça algumas leituras antes de passar pela coleção inteira. Para parar, toque em **Encerrar captura** na tela inicial.

## O que fazer com a coleção

| Quero… | Onde começar |
|---|---|
| Escolher um apelido por evolução e liga | **Nomes para copiar** configura o modelo. **Copiar nome** no cartão mostra as opções. |
| Montar um time para um chefe | Em **Reides**, selecione o chefe, a dificuldade e os bônus. Use golpes confirmados para avaliar sua equipe atual. |
| Encontrar atacantes de um tipo | Em **Atacantes por tipo**, escolha o tipo e confira os golpes sugeridos. |
| Preparar um trio de PvP | Em **Montar time PvP**, escolha a liga e decida se quer considerar evoluções. |
| Analisar os dados no computador | [Exporte a coleção e os relatórios CSV](android/README.md#exportacao). Cruze os arquivos usando `pokemon_id`. |

Os resultados dependem da leitura da tela e dos dados incluídos no APK. Confira as sugestões antes de gastar recursos. As equipes de PvP são recomendações por pontuação e cobertura de tipos. Os tempos de reide são estimativas.

## Conferir o arquivo

O APK 0.5.2 (código 21) é distribuído fora da Play Store e usa a mesma assinatura das versões anteriores. Para verificar o download no Windows, rode `Get-FileHash .\IV-de-bolso-0.5.2.apk -Algorithm SHA256` na pasta do arquivo e compare o resultado com o SHA-256 abaixo.

```text
30ACE441A97F2299752B58557A9DB7D6EC54238961C947F719234CE31C9DB9A3
```

## Ajuda e fontes

- [Solução de problemas no Android](android/README.md#problemas) e [instruções para relatar um erro](CONTRIBUTING.md#relatar).
- O [gerador do catálogo](android/ferramentas/gerar_dados.py) usa [PvPoke](https://github.com/pvpoke/pvpoke) para dados e rankings, [PoGoAPI](https://pogoapi.net/) para golpes, custos e evoluções e [PokeMiners](https://github.com/PokeMiners/pogo_assets) para textos em português. A partir da 0.4.7, use [Catálogo e atualizações](android/README.md#atualizacoes) para consultar o GitHub sem reinstalar o app. A consulta diária é opcional. O catálogo incluído continua disponível offline.
- Projeto independente, sem vínculo oficial com os responsáveis pelo Pokémon GO. Consulte as regras do jogo antes de usar ferramentas de terceiros.
