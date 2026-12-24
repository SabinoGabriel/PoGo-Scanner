"""Species names from the PvPoke gamemaster, matched fuzzily against OCR text."""

from __future__ import annotations

import json
import unicodedata
from dataclasses import dataclass

import requests
from rapidfuzz import fuzz, process

from .config import CACHE_DIR, ROOT

GAMEMASTER_URL = "https://raw.githubusercontent.com/pvpoke/pvpoke/master/src/data/gamemaster.json"
CACHE_FILE = CACHE_DIR / "species.json"


@dataclass(frozen=True)
class Species:
    species_id: str
    name: str
    dex: int


def _normalize(text: str) -> str:
    text = text.replace("♀", " female").replace("♂", " male")
    text = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode()
    return "".join(ch for ch in text.lower() if ch.isalnum())


def load_species(refresh: bool = False) -> list[Species]:
    if CACHE_FILE.exists() and not refresh:
        rows = json.loads(CACHE_FILE.read_text(encoding="utf-8"))
    else:
        gamemaster = requests.get(GAMEMASTER_URL, timeout=60).json()
        seen: dict[str, dict] = {}
        for entry in gamemaster["pokemon"]:
            sid = entry["speciesId"]
            # One row per base name: skip shadow and other duplicates.
            if sid.endswith("_shadow"):
                continue
            seen[sid] = {"species_id": sid, "name": entry["speciesName"], "dex": entry["dex"]}
        rows = list(seen.values())
        CACHE_DIR.mkdir(exist_ok=True)
        CACHE_FILE.write_text(json.dumps(rows, ensure_ascii=False), encoding="utf-8")
    return [Species(**row) for row in rows]


@dataclass
class NameMatch:
    species: Species | None
    score: float  # 0-100
    candidates: tuple[str, ...] = ()
    alias: bool = False


def load_aliases(species: list[Species], path=ROOT / "apelidos.json") -> dict[str, Species]:
    if not path.exists():
        return {}
    by_id = {sp.species_id: sp for sp in species}
    data = json.loads(path.read_text(encoding="utf-8-sig"))
    if not isinstance(data, dict):
        raise ValueError("apelidos.json deve conter um objeto JSON")
    result = {}
    for name, sid in data.items():
        key = _normalize(name)
        if not key or key in result or not isinstance(sid, str) or sid not in by_id:
            raise ValueError(f"Apelido repetido, vazio ou espécie inválida: {name} → {sid}")
        result[key] = by_id[sid]
    return result


def match_name(text: str, species: list[Species], min_score: float = 80,
               aliases: dict[str, Species] | None = None) -> NameMatch:
    """Best species for an OCR'd name. Below ``min_score`` it is probably a nickname."""
    query = _normalize(text)
    if not query:
        return NameMatch(None, 0.0)
    if aliases and query in aliases:
        return NameMatch(aliases[query], 100, alias=True)
    by_name: dict[str, list[Species]] = {}
    for sp in species:
        base = _normalize(sp.name.split(" (")[0])
        by_name.setdefault(base, []).append(sp)
        if "(" in sp.name and query == _normalize(sp.name):
            return NameMatch(sp, 100)
    best = process.extractOne(query, list(by_name), scorer=fuzz.ratio)
    if best is None or best[1] < min_score:
        return NameMatch(None, best[1] if best else 0.0)
    options = by_name[best[0]]
    candidates = tuple(sp.species_id for sp in options) if len(options) > 1 else ()
    return NameMatch(options[0], best[1], candidates)
