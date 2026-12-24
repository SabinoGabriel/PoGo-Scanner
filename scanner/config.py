"""Settings and screen regions.

Regions are fractions of the frame (x0, y0, x1, y1), so they work for any
resolution with the same aspect ratio. The defaults are rough guesses: run
``python -m scanner calibrar VIDEO --visual`` and adjust ``regions.json``.
"""

from __future__ import annotations

import json
import os
from dataclasses import asdict, dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
REGIONS_FILE = ROOT / "regions.json"
CACHE_DIR = ROOT / "cache"

TESSERACT_CMD = os.environ.get(
    "TESSERACT_CMD", r"C:\Program Files\Tesseract-OCR\tesseract.exe"
)

Box = tuple[float, float, float, float]


@dataclass
class Regions:
    cp: Box = (0.30, 0.04, 0.70, 0.10)
    name: Box = (0.15, 0.40, 0.85, 0.46)
    hp: Box = (0.30, 0.48, 0.70, 0.52)
    bar_attack: Box = (0.10, 0.70, 0.50, 0.72)
    bar_defense: Box = (0.10, 0.76, 0.50, 0.78)
    bar_stamina: Box = (0.10, 0.82, 0.50, 0.84)
    # Any region that changes when you swipe to the next Pokemon.
    change_probe: Box = (0.10, 0.10, 0.90, 0.40)
    extra: dict = field(default_factory=dict)

    @classmethod
    def load(cls, path: Path = REGIONS_FILE) -> "Regions":
        if not path.exists():
            return cls()
        data = json.loads(path.read_text(encoding="utf-8"))
        result = cls(**{k: tuple(v) if isinstance(v, list) else v for k, v in data.items()})
        for key, (x0, y0, x1, y1) in result.boxes().items():
            if not (0 <= x0 < x1 <= 1 and 0 <= y0 < y1 <= 1):
                raise ValueError(f"Região inválida em regions.json: {key}")
        return result

    def save(self, path: Path = REGIONS_FILE) -> None:
        path.write_text(json.dumps(asdict(self), indent=2), encoding="utf-8")

    def boxes(self) -> dict[str, Box]:
        return {k: v for k, v in asdict(self).items() if k != "extra"}
