# IV de Bolso · PoGo Scanner

Leia a avaliação de um Pokémon no Android, compare suas evoluções para PvP e monte equipes de reide com os exemplares da sua coleção. A leitura funciona offline, sem login. O app não controla o jogo.

**[Baixar o APK de teste 0.4.9-dev2 para Android](https://raw.githubusercontent.com/SabinoGabriel/PoGo-Scanner/0773e30e4e78db8cd7625674a9bfcf7b4d241cd7/android/IV-de-bolso-0.4.9-dev2.apk)** · 21,6 MiB · Android 11 ou superior · ARM64

Abra o link acima no celular e confira se o arquivo é **IV-de-bolso-0.4.9-dev2.apk**. Esta compilação experimental corrige a leitura das barras de IV e ainda precisa de validação no celular. O arquivo sem número de versão continua sendo o da [0.4.7 na main](https://github.com/SabinoGabriel/PoGo-Scanner/tree/main#readme).

> **Antes de instalar**, abra **Minha coleção → Exportar, importar e busca → Exportar coleção** e guarde o `colecao.csv` fora do app. A 0.4.9-dev2 substitui a 0.4.9-dev, a 0.4.8-A ou a 0.4.7 no aparelho. O Android normalmente bloqueia a volta direta a essas versões. Instale por cima e confira o total da coleção. Se a instalação falhar, não desinstale o app. Isso apagaria os dados locais.

[Guia do aplicativo](android/README.md) · [Scanner para Windows](scanner/README.md) · [Compilar e contribuir](CONTRIBUTING.md)

## O que testar na 0.4.9-dev2

- **Coleção e ficha.** Busque pelo nome, apelido ou PC exato. Toque no exemplar para conferir IVs, nível, golpes e captura. Em **Corrigir dados**, o app valida os números antes de salvar.
- **PvP por fase.** Compare as opções de Grande Liga e Ultraliga que atingem a nota mínima e toque em **Calcular custo**.
- **Fortalecer e evoluir.** Simule PC, PS, poeira, doces e doces GG sem alterar o registro. Em **Como evoluir**, consulte as condições especiais e os descontos por troca.
- **Nomes para copiar.** Use **Montar por blocos** para personalizar os modelos normal e PvP. Confira a prévia e o limite de 12 caracteres.

O scanner agora verifica as divisórias da avaliação quando o fundo parece formar uma quarta barra. Nos testes com capturas de tela, reconheceu Oranguru (2/11/9) e Walrein (0/3/15). Se houver mais de uma interpretação possível, o app pede nova leitura. A nova faixa e o arco de nível ainda estão pendentes.

**Problemas conhecidos.** Se o tipo ficar ilegível, o app pode perguntar de novo a forma de um exemplar já salvo. Uma data de captura lida incorretamente pode gerar uma duplicata. Na importação, uma data inválida em `pego_em` pode fazer o app ignorar a linha inteira. Mantenha essa coluna vazia ou no formato `AAAA-MM-DD` e preserve o CSV original.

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

O APK 0.4.9-dev2 (código 20) é distribuído fora da Play Store e usa a mesma assinatura da 0.4.7 e da 0.4.8-A. Para verificar o download no Windows, rode `Get-FileHash .\IV-de-bolso-0.4.9-dev2.apk -Algorithm SHA256` na pasta do arquivo e compare o resultado com o SHA-256 abaixo.

```text
802FBF9A367A5F763F98BC66F204AAFA3F1D30CD27A98E09BA8F304469991619
```

## Ajuda e fontes

- [Solução de problemas no Android](android/README.md#problemas) e [instruções para relatar um erro](CONTRIBUTING.md#relatar).
- O [gerador do catálogo](android/ferramentas/gerar_dados.py) usa [PvPoke](https://github.com/pvpoke/pvpoke) para dados e rankings, [PoGoAPI](https://pogoapi.net/) para golpes, custos e evoluções e [PokeMiners](https://github.com/PokeMiners/pogo_assets) para textos em português. A partir da 0.4.7, use [Catálogo e atualizações](android/README.md#atualizacoes) para consultar o GitHub sem reinstalar o app. A consulta diária é opcional. O catálogo incluído continua disponível offline.
- Projeto independente, sem vínculo oficial com os responsáveis pelo Pokémon GO. Consulte as regras do jogo antes de usar ferramentas de terceiros.
