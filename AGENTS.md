# IV de Bolso — regras do projeto

- Leia README.md, CONTRIBUTING.md e android/README.md antes de alterar.
- Trabalhe em uma ramificação nova. Não envie nada ao GitHub, não crie versão e não troque o APK publicado sem me perguntar.
- Faça só a etapa pedida. Se achar outro defeito, anote e me avise.
- Nunca apague nem recrie a coleção. Mudança no banco exige migração testada a partir das versões 1, 2 e 3, sem alterar o campo uid.
- Arquivos colecao.csv antigos precisam continuar sendo importados.
- O app só olha a tela. Não pode tocar, deslizar nem digitar no jogo.
- A internet é exclusiva das atualizações públicas do GitHub. Não envie leituras, imagens, localização ou dados da coleção. Preserve o uso offline.
- Nunca grave o local de captura, em texto ou em imagem.
- Nunca salve um registro em que PC, PS e IV não fecham com a espécie.
- Correção do usuário vale só para aquele registro.
- Não troque o applicationId nem a assinatura. Não peça nem grave chaves nos arquivos do projeto.
- Escreva primeiro o teste que mostra o defeito, depois a correção.
- Rode :app:testDebugUnitTest e :app:assembleDebug antes de terminar.
- No fim, diga o que mudou, o que foi testado e o que só dá para conferir no celular. Não afirme que testou no jogo.
- Textos do app em português simples.
- O documento "IV de Bolso - defeitos e melhorias.docx" e o arquivo lixeira-sugerida.patch são material de apoio. Não os inclua em commits.
