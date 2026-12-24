# pogo-scanner

Leitor local de avaliações do Pokémon GO para Windows. Processa vídeos e capturas de tela, sem acessar a conta ou controlar o celular.

## Preparação

Use Python 3.11 e Tesseract OCR em `C:\Program Files\Tesseract-OCR` ou configure a variável `TESSERACT_CMD` com o caminho do executável. Para instalar em uma pasta nova, execute no PowerShell:

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

A primeira leitura baixa o catálogo do PvPoke se faltar `cache/species.json`. As imagens ficam no computador.

## Calibração

Coloque o vídeo na pasta do projeto. Deixe a avaliação aberta e pause cerca de dois segundos por Pokémon. Escolha um instante com as barras já preenchidas. Também é possível usar um PNG, JPG, BMP ou WebP no lugar do vídeo.

```powershell
.\.venv\Scripts\python.exe -m scanner calibrar teste.mp4 --segundo 1 --visual
```

Arraste o mouse sobre cada área e pressione Enter para confirmar. Esc cancela sem salvar. Selecione, na ordem:

1. PC ou CP com o número.
2. Nome sem os ícones.
3. PS atual e máximo, incluindo a barra entre os números.
4. Barra de ataque inteira, incluindo a parte cinza.
5. Barra de defesa inteira.
6. Barra de PS inteira.
7. Área onde aparece o Pokémon.

Centralize cada barra no recorte, com pouca margem e sem o rótulo. Confira `saida/calibracao.png`. A configuração fica em `regions.json`. Repita se mudar o layout. Sem `--visual`, o comando só gera uma prévia.

## Leitura

```powershell
.\.venv\Scripts\python.exe -m scanner ler teste.mp4
.\.venv\Scripts\python.exe -m scanner ler captura.png
```

Abra `saida/teste/leitura.csv` e compare cada linha com o PNG indicado por `quadro`. Arquivos de mesmo nome-base usam a mesma pasta e podem sobrescrever resultados. Confira também o total de linhas. Uma troca muito rápida pode passar despercebida.

- `revisar` e `motivo` indicam dúvidas, inclusive possíveis duplicatas. Sem configuração, todas as linhas vão para revisão.
- `confianca` é o menor índice entre os três resultados do OCR e a semelhança do nome, de 0 a 100. Fica em zero se faltar um campo essencial ou houver barra incerta. Não é probabilidade de acerto e não confirma a forma.
- Um IV vazio indica leitura inconclusiva. Zero indica uma barra vazia reconhecida. O percentual só aparece com os três IVs e corresponde à soma dividida por 45, multiplicada por 100.
- Quando o nome corresponde a várias formas, confira `formas_possiveis`. O campo `id_especie` fica vazio. O scanner não reconhece a forma pela aparência.

## Apelidos

Opcionalmente, crie `apelidos.json` na raiz usando identificadores de `cache/species.json`. Use apelidos únicos. A comparação ignora acentos, pontuação e maiúsculas.

```json
{
  "Fofinho": "stunfisk_galarian",
  "Miau": "meowth_alolan"
}
```

## Validação

```powershell
.\.venv\Scripts\python.exe -m pytest -q
```

Os testes usam imagens e vídeos sintéticos. Antes de processar a coleção, confira uma gravação de cerca de dez Pokémon com valores conhecidos, incluindo espécies repetidas, apelidos e formas regionais.

## Usar pelo celular

```powershell
.\.venv\Scripts\python.exe -m scanner web
```

Abra no celular, na mesma rede Wi-Fi, o endereço que aparecer no terminal (ele inclui uma chave, nova a cada vez). Envie a gravação pela página. Os arquivos enviados e os resultados ficam em `saida/web-<data>/` no computador. A conexão é HTTP sem criptografia: use só na rede de casa. Se o Windows perguntar sobre o firewall, libere apenas redes privadas.
