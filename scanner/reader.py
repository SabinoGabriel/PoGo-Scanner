"""Turn one still frame into one row of the CSV."""

from __future__ import annotations

from dataclasses import dataclass, field

import numpy as np

from .bars import read_bar
from .config import Regions
from .frames import crop
from .ocr import parse_cp, parse_hp, read_text
from .species import Species, match_name

OCR_MIN_CONFIDENCE = 60


@dataclass
class Reading:
    time_s: float
    name_text: str = ""
    species: str = ""
    species_id: str = ""
    candidates: str = ""
    confidence: float = 0
    alias: bool = False
    dex: int | None = None
    cp: int | None = None
    hp: int | None = None
    iv_attack: int | None = None
    iv_defense: int | None = None
    iv_stamina: int | None = None
    reasons: list[str] = field(default_factory=list)

    @property
    def review(self) -> bool:
        return bool(self.reasons)

    def as_row(self) -> dict:
        ivs = (self.iv_attack, self.iv_defense, self.iv_stamina)
        return {
            "tempo_s": round(self.time_s, 2),
            "nome_lido": self.name_text,
            "especie": self.species,
            "id_especie": self.species_id,
            "formas_possiveis": self.candidates,
            "apelido_cadastrado": "sim" if self.alias else "nao",
            "confianca": round(self.confidence, 1),
            "iv_percentual": round(sum(ivs) * 100 / 45, 2) if None not in ivs else None,
            "dex": self.dex,
            "cp": self.cp,
            "ps": self.hp,
            "iv_ataque": self.iv_attack,
            "iv_defesa": self.iv_defense,
            "iv_ps": self.iv_stamina,
            "revisar": "sim" if self.review else "nao",
            "motivo": "; ".join(self.reasons),
        }


def read_frame(image: np.ndarray, time_s: float, regions: Regions, species: list[Species],
               aliases: dict[str, Species] | None = None) -> Reading:
    reading = Reading(time_s=time_s)

    cp_text = read_text(crop(image, regions.cp), whitelist="CPcp0123456789 ")
    reading.cp = parse_cp(cp_text.text)
    if reading.cp is None or cp_text.confidence < OCR_MIN_CONFIDENCE:
        reading.reasons.append(f"CP incerto ('{cp_text.text}')")

    hp_text = read_text(crop(image, regions.hp), whitelist="0123456789/ PSHP")
    reading.hp = parse_hp(hp_text.text)
    if reading.hp is None or hp_text.confidence < OCR_MIN_CONFIDENCE:
        reading.reasons.append(f"PS incerto ('{hp_text.text}')")

    name_text = read_text(crop(image, regions.name))
    reading.name_text = name_text.text
    match = match_name(name_text.text, species, aliases=aliases)
    reading.alias = match.alias
    reading.confidence = min(cp_text.confidence, hp_text.confidence, name_text.confidence, match.score)
    if reading.cp is None or reading.hp is None or not match.species:
        reading.confidence = 0
    if name_text.confidence < OCR_MIN_CONFIDENCE:
        reading.reasons.append("baixa confiança no nome")
    if match.species:
        if match.score < 100:
            reading.reasons.append("nome aproximado, conferir espécie ou apelido")
        if match.candidates:
            reading.candidates = "|".join(match.candidates)
            reading.species = match.species.name.split(" (")[0]
            reading.reasons.append("forma não confirmada")
        else:
            reading.species = match.species.name
            reading.species_id = match.species.species_id
        reading.dex = match.species.dex
    else:
        reading.reasons.append(f"nome nao reconhecido, talvez apelido ('{name_text.text}')")

    for attr, box, label in (
        ("iv_attack", regions.bar_attack, "ataque"),
        ("iv_defense", regions.bar_defense, "defesa"),
        ("iv_stamina", regions.bar_stamina, "PS"),
    ):
        bar = read_bar(crop(image, box))
        setattr(reading, attr, bar.value if bar.confident else None)
        if not bar.confident:
            reading.confidence = 0
        if bar.value is None:
            reading.reasons.append(f"barra de {label} ilegível")
        elif not bar.confident:
            reading.reasons.append(f"barra de {label} ambigua ({bar.fraction * 15:.1f}/15)")

    return reading
