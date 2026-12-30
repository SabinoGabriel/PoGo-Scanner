# IV de Bolso · plano de desenvolvimento

O foco é ler avaliações com segurança, manter uma coleção portátil e ajudar a escolher onde investir para PvP e reides. A leitura automática e a exportação da coleção em CSV permanecem gratuitas.

## 0.5.2 · validação no Android

O ramo `develop` reúne as entregas do scanner, da coleção e da lixeira. A [versão estável](https://github.com/SabinoGabriel/PoGo-Scanner/tree/main) continua separada. Os testes no aparelho ainda estão pendentes.

- [ ] Ler 50 avaliações em sequência no S23 FE. Meta de 48 sem intervenção, nenhum IV incorreto salvo e nenhuma duplicata inesperada.
- [ ] Passar por 30 exemplares sem que o cartão anterior aceite uma ação durante a troca.
- [ ] Conferir Oranguru, Walrein, um apelido personalizado, um sombroso e duas formas regionais com os mesmos atributos.
- [ ] Verificar se o arco permite tocar no jogo e se a faixa deixa tipo, PS, IVs e data visíveis.
- [ ] Revisar uma divergência de data, proteger um exemplar, mover outro para a lixeira e restaurá-lo.
- [ ] Conferir contagem e identificadores após exportar e importar em instalação de teste separada.
- [ ] Conferir a legibilidade das abas, filtros e telas de cálculo nos dois temas.

## Próximas entregas propostas

| Marco | Objetivo | Como avaliar |
|---|---|---|
| 0.6.2 | Simulador de PvP, formação de trios com líder, troca e finalizador | Comparar confrontos de referência e cenários de escudo com o PvPoke |
| 0.7.1 | Reides, reservas e planejamento de investimento | Comparar seis atacantes reais e planos sob limites de poeira, doces e MT |
| 0.8.1 | Mais sinais visuais e backup completo | Verificar privacidade, compatibilidade de dados antigos e restauração em outro aparelho |
| 0.9.5 | Personalização e beta com aparelhos diferentes | Medir erros, estabilidade e consumo por aparelho e versão do Android |
| 1.0 | Distribuição estável | Validar atualização, recuperação, licenças, privacidade e suporte |

## Publicação

Uma compilação de teste só passa para a `main` após validação no aparelho e aprovação. Consulte o [guia de contribuição](CONTRIBUTING.md) e o [histórico](CHANGELOG.md).
