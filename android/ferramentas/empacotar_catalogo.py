"""Pack the four tested tables. Preserve the previous timestamp for identical data."""
from hashlib import sha256
from pathlib import Path
import sys
import time

FILES = ("pokemon.tsv", "moves.tsv", "levels.tsv", "types.tsv")


def pack(src: Path, out: Path) -> None:
    tables = [ (src / name).read_text(encoding="utf-8") for name in FILES ]
    if any(not t or "\f" in t or "\0" in t for t in tables):
        raise ValueError("Tabela vazia ou com delimitador inválido")
    data = "\f".join(tables).encode("utf-8")
    if len(data) > 2_000_000:
        raise ValueError("Catálogo maior que o limite do aplicativo")
    out.mkdir(exist_ok=True, parents=True)
    file, index = out / "catalogo.dat", out / "indice.txt"
    digest = sha256(data).hexdigest()
    if file.exists():
        previous = file.read_bytes()
        if previous == data and index.exists() and index.read_text().strip().endswith(" " + digest):
            print("Catálogo sem alterações")
            return
        old = previous.decode("utf-8").split("\f")
        for n in (0, 1):
            def ids(table):
                return {line.partition("\t")[0] for line in table.splitlines()}
            lost = ids(old[n]) - ids(tables[n])
            if lost:
                raise ValueError(f"IDs removidos em {FILES[n]}: {sorted(lost)[:10]}")
    file.write_bytes(data)
    index.write_text(f"1 {int(time.time())} {digest}\n", encoding="ascii")
    print("Catálogo pronto", digest)


if __name__ == "__main__":
    pack(Path(sys.argv[1]), Path(sys.argv[2]))
