# IV de Bolso · PoGo Scanner

Leia a avaliação de um Pokémon no Android, compare suas evoluções para PvP e monte equipes de reide com os exemplares da sua coleção. O app processa a tela no celular, sem pedir login, acessar a internet ou controlar o jogo.

**[Baixar o APK 0.4.6 para Android](https://github.com/SabinoGabriel/PoGo-Scanner/raw/f08c9159bd5b8ca1beed9795142430091f916a21/android/IV-de-bolso.apk)** · [Guia do aplicativo](android/README.md) · [Scanner para Windows](scanner/README.md) · [Compilar e contribuir](CONTRIBUTING.md)

A versão de teste ocupa cerca de 21,5 MiB para baixar e exige **Android 11 ou superior e processador ARM64**. Você pode usar o aplicativo sem computador. Quem prefere analisar capturas ou gravações no Windows pode usar o scanner Python separadamente.

> **Já usa o aplicativo?** Antes de atualizar, abra **Minha coleção → Exportar, importar e busca → Exportar coleção** e guarde o `colecao.csv` fora do app. Instale a atualização sobre a versão anterior. Desinstalar apaga os dados locais.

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

O APK é uma compilação de teste assinada, distribuída fora da Play Store. Para verificar o download no Windows, rode `Get-FileHash .\IV-de-bolso.apk -Algorithm SHA256` na pasta do arquivo e compare o resultado com o da versão 0.4.6.

```text
286C1294646DA47CA01CA9D5D693CCF96E9E48CB9A9A9422DF5F1B938BD0D778
```

## Ajuda e fontes

- [Solução de problemas no Android](android/README.md#problemas) e [instruções para relatar um erro](CONTRIBUTING.md#relatar).
- O [gerador do catálogo](android/ferramentas/gerar_dados.py) usa [PvPoke](https://github.com/pvpoke/pvpoke) para dados e rankings, [PoGoAPI](https://pogoapi.net/) para golpes, custos e evoluções e [PokeMiners](https://github.com/PokeMiners/pogo_assets) para textos em português. Os dados são incorporados à compilação e podem ficar desatualizados.
- Projeto independente, sem vínculo oficial com os responsáveis pelo Pokémon GO. Consulte as regras do jogo antes de usar ferramentas de terceiros.
