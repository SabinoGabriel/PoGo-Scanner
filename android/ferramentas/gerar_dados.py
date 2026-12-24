"""Gera os arquivos de dados embutidos no app (app/src/main/assets/*.tsv).

    python gerar_dados.py [PASTA_DE_CACHE]

Fontes: PvPoke (especies, golpes PvP, pontuacao), pogoapi.net (golpes de reide,
custos, evolucoes) e PokeMiners (textos do jogo em portugues). Rode de novo para
atualizar os dados e recompile. Os downloads ficam na pasta de cache.
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path
from urllib.request import Request, urlopen

HERE = Path(__file__).resolve().parent
OUT = HERE.parent / "app/src/main/assets"
PVPOKE = "https://raw.githubusercontent.com/pvpoke/pvpoke/master/src/"
POGO = "https://pogoapi.net/api/v1/"
TEXTS = "https://raw.githubusercontent.com/PokeMiners/pogo_assets/master/Texts/Latest%20APK/BrazilianPortuguese.txt"
SOURCES = {
    "gm.json": PVPOKE + "data/gamemaster.json",
    "r1500.json": PVPOKE + "data/rankings/all/overall/rankings-1500.json",
    "r2500.json": PVPOKE + "data/rankings/all/overall/rankings-2500.json",
    "r10000.json": PVPOKE + "data/rankings/all/overall/rankings-10000.json",
    "Pokemon.js": PVPOKE + "js/pokemon/Pokemon.js",
    "fast.json": POGO + "fast_moves.json",
    "charged.json": POGO + "charged_moves.json",
    "power.json": POGO + "pokemon_powerup_requirements.json",
    "types.json": POGO + "type_effectiveness.json",
    "evo.json": POGO + "pokemon_evolutions.json",
    "pt_APK.txt": TEXTS,
}
FORMS = {"Alolan": "Alola", "Galarian": "Galar", "Hisuian": "Hisui", "Paldean": "Paldea"}
REGIONS = [(151, "Kanto"), (251, "Johto"), (386, "Hoenn"), (493, "Sinnoh"), (649, "Unova"),
           (721, "Kalos"), (809, "Alola"), (905, "Galar"), (9999, "Paldea")]
MOVE_ALIASES = {"vicegrip": "visegrip", "watergunfastblastoise": "watergun"}


def key(text: str) -> str:
    return "".join(c for c in text.lower() if c.isalnum())


def main() -> None:
    cache = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE / "cache"
    cache.mkdir(parents=True, exist_ok=True)
    for name, url in SOURCES.items():
        if not (cache / name).exists():
            print("baixando", name)
            with urlopen(Request(url, headers={"User-Agent": "Mozilla/5.0"}), timeout=120) as r:
                (cache / name).write_bytes(r.read())

    def text(name): return (cache / name).read_text(encoding="utf-8-sig")
    def load(name): return json.loads(text(name))

    pt = {m[1].strip(): m[2].strip() for m in
          re.finditer(r"RESOURCE ID: (.+)\nTEXT: (.*)", text("pt_APK.txt").replace("\r", ""))}
    gm = load("gm.json")
    OUT.mkdir(parents=True, exist_ok=True)

    def write(name, rows):
        (OUT / name).write_text("\n".join("\t".join(map(str, r)) for r in rows) + "\n", encoding="utf-8", newline="\n")
        print(name, len(rows))

    # moves
    pve = {}
    for source in ("fast.json", "charged.json"):
        for m in load(source):
            pve.setdefault((source, key(m["name"])), m)
    rows, missing = [], []
    for m in gm["moves"]:
        source = "fast.json" if m["energyGain"] > 0 else "charged.json"
        k = "hiddenpower" if m["moveId"].startswith("HIDDEN_POWER") else key(m["name"])
        k = MOVE_ALIASES.get(k, k)
        r = pve.get((source, k))
        if not r:
            missing.append(m["moveId"])
        name = pt.get(f"move_name_{r['move_id']:04d}") if r else None
        rows.append([m["moveId"], name or m["name"], m["type"], m["power"], m["energy"], m["energyGain"],
                     m.get("turns") or max(1, m["cooldown"] // 500),
                     *((r["power"], r["duration"], abs(r["energy_delta"])) if r else (0, 0, 0))])
    write("moves.tsv", rows)
    print("golpes sem dados de reide:", len(missing))

    # species
    scores, sets = {}, {}
    for cup in ("1500", "2500", "10000"):
        for r in load(f"r{cup}.json"):
            scores[r["speciesId"], cup] = r["score"]
            sets[r["speciesId"], cup] = ",".join(r["moveset"])
    candy = {}
    for e in load("evo.json"):
        for x in e["evolutions"]:
            candy.setdefault((e["pokemon_id"], x["pokemon_id"]), x.get("candy_required") or 0)

    species, seen = [], set()
    for p in gm["pokemon"]:
        tags = p.get("tags", [])
        if "shadow" in tags or p["speciesId"].endswith("_shadow") or "duplicate" in tags:
            continue
        english, _, form = p["speciesName"].partition(" (")
        form = form.rstrip(")")
        flags = "".join(c for c, t in (("L", "legendary"), ("L", "wildlegendary"), ("M", "mythical"),
                                       ("U", "ultrabeast"), ("G", "mega"), ("G", "supermega")) if t in tags)
        stats = tuple(p["baseStats"].values())
        same = (p["dex"], english, stats, tuple(p["types"]))
        # Costumes and cosmetic forms are identical for every calculation.
        if same in seen and not flags:
            continue
        seen.add(same)
        species.append((p, english, form, flags, stats))
    regional = {p["dex"] for p, _, form, _, _ in species if form in FORMS}
    ids = {p["speciesId"]: p for p, *_ in species}
    rows = []
    for p, english, form, flags, stats in species:
        dex = p["dex"]
        name = pt.get(f"pokemon_name_{dex:04d}") or english
        label = FORMS.get(form, form)
        if not label and dex in regional:
            label = next(r for top, r in REGIONS if dex <= top)
        family = p.get("family") or {}
        evolutions = [e for e in family.get("evolutions", []) if e in ids]
        sid = p["speciesId"]
        rows.append([
            sid, dex, name.replace("’", "'"), english, label, *stats,
            p["types"][0], p["types"][1], flags or "-",
            ",".join(f"{e}:{candy.get((dex, ids[e]['dex']), 0)}" for e in evolutions),
            ",".join(p["fastMoves"]), ",".join(p["chargedMoves"]), ",".join(p.get("eliteMoves", [])),
            p.get("buddyDistance") or 0, p.get("thirdMoveCost") or 0,
            *(scores.get((sid, c), 0) for c in ("1500", "2500", "10000")),
            *(sets.get((sid, c), "") for c in ("1500", "2500", "10000")),
            1 if p.get("released", True) else 0, family.get("id", sid),
            *(scores.get((sid + "_shadow", c), 0) for c in ("1500", "2500", "10000"))])
    write("pokemon.tsv", rows)

    # levels: cp multiplier and the cost to go up half a level
    js = re.search(r"cpms\s*=\s*\[(.*?)\]", text("Pokemon.js"), re.S)[1]
    cost = {float(k): v for k, v in load("power.json").items()}
    rows = []
    for i, cpm in enumerate(js.split(",")[:101]):
        level = 1 + i / 2
        c = cost.get(level, {})
        rows.append([level, cpm.strip(), c.get("stardust_to_upgrade", 0), c.get("candy_to_upgrade", 0),
                     c.get("xl_candy_to_upgrade", 0)])
    write("levels.tsv", rows)

    chart = load("types.json")
    names = [t.lower() for t in chart]
    write("types.tsv", [["", *names]] + [[t.lower(), *(row[n.capitalize()] for n in names)] for t, row in chart.items()])


if __name__ == "__main__":
    main()
