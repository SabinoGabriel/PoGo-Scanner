# IV de Bolso · PoGo Scanner

Leia a avaliação de um Pokémon no Android, compare suas evoluções para PvP e monte equipes de reide com os exemplares da sua coleção. A leitura funciona offline, sem login. O app não controla o jogo.

**[Baixar o APK de teste 0.4.8-A para Android](https://raw.githubusercontent.com/SabinoGabriel/PoGo-Scanner/4acc00885182ad8392597e9329501b7120928da0/android/IV-de-bolso-0.4.8-A.apk)** · 21,5 MiB · Android 11 ou superior · ARM64

Abra o link acima no celular. O arquivo desta branch é `IV-de-bolso-0.4.8-A.apk`. O arquivo sem número de versão, `IV-de-bolso.apk`, continua sendo o da [versão 0.4.7 na main](https://github.com/SabinoGabriel/PoGo-Scanner/tree/main#readme).

> **Antes de atualizar**, abra **Minha coleção → Exportar, importar e busca → Exportar coleção** e guarde o `colecao.csv` fora do app. Instale a 0.4.8-A por cima da 0.4.7 e confira o total da coleção. A atualização migra o banco para a versão 4 e impede voltar diretamente à 0.4.7. Se o Android recusar a instalação, não desinstale o app. Isso apagaria os dados locais.

[Guia do aplicativo](android/README.md) · [Scanner para Windows](scanner/README.md) · [Compilar e contribuir](CONTRIBUTING.md)

## O que testar na 0.4.8-A

- **Formas regionais.** Use **Corrigir** no cartão para trocar a forma de um exemplar salvo. Confira se a quantidade na coleção continua igual.
- **Datas.** Releia um Pokémon e confira a data de captura nos detalhes. A data de cadastro é mantida ao atualizar o exemplar após evolução ou fortalecimento.
- **Apelidos.** Ajuste os limites em **Nomes para copiar**. Se nenhuma evolução ou forma atingir os dois mínimos de PvP, **Copiar nome** copia o nome normal com um toque.
- **Leitura.** Confira o nome de um Pokémon sortudo e tente ler enquanto as barras de IV ainda se movem. O scanner tenta novamente por até dois segundos quando a leitura das barras fica incompleta.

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

O APK de teste é distribuído fora da Play Store e usa a mesma assinatura da 0.4.7. Para verificar o download no Windows, rode `Get-FileHash .\IV-de-bolso-0.4.8-A.apk -Algorithm SHA256` na pasta do arquivo e compare o resultado com o SHA-256 da 0.4.8-A.

```text
4F0FC08E520AEFE880E167FD58039607AD7F76BC155F182FB9F8EF48C13D448D
```

## Ajuda e fontes

- [Solução de problemas no Android](android/README.md#problemas) e [instruções para relatar um erro](CONTRIBUTING.md#relatar).
- O [gerador do catálogo](android/ferramentas/gerar_dados.py) usa [PvPoke](https://github.com/pvpoke/pvpoke) para dados e rankings, [PoGoAPI](https://pogoapi.net/) para golpes, custos e evoluções e [PokeMiners](https://github.com/PokeMiners/pogo_assets) para textos em português. A partir da 0.4.7, use [Catálogo e atualizações](android/README.md#atualizacoes) para consultar o GitHub sem reinstalar o app. A consulta diária é opcional. O catálogo incluído continua disponível offline.
- Projeto independente, sem vínculo oficial com os responsáveis pelo Pokémon GO. Consulte as regras do jogo antes de usar ferramentas de terceiros.
