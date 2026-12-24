"""OCR for CP, HP and name with Tesseract."""

from __future__ import annotations

import re
from dataclasses import dataclass

import cv2
import numpy as np
import pytesseract

from .config import TESSERACT_CMD

pytesseract.pytesseract.tesseract_cmd = TESSERACT_CMD


@dataclass
class TextReading:
    text: str
    confidence: float  # 0-100, Tesseract's mean word confidence


def _prepare(image: np.ndarray) -> np.ndarray:
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
    gray = cv2.resize(gray, None, fx=2, fy=2, interpolation=cv2.INTER_CUBIC)
    _, binary = cv2.threshold(gray, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
    # Tesseract prefers dark text on a light background.
    if binary.mean() < 127:
        binary = 255 - binary
    return binary


def read_text(image: np.ndarray, whitelist: str | None = None) -> TextReading:
    if image.size == 0:
        return TextReading("", 0.0)
    config = "--psm 7"
    if whitelist:
        config += f" -c tessedit_char_whitelist={whitelist.replace(' ', '')}"
    data = pytesseract.image_to_data(
        _prepare(image), config=config, output_type=pytesseract.Output.DICT
    )
    words = [(w, float(c)) for w, c in zip(data["text"], data["conf"]) if w.strip() and float(c) >= 0]
    if not words:
        return TextReading("", 0.0)
    return TextReading(" ".join(w for w, _ in words), sum(c for _, c in words) / len(words))


def parse_cp(text: str) -> int | None:
    """'CP 1234', 'PC1234', 'cp 1 234' -> 1234."""
    digits = re.sub(r"\D", "", text)
    if not digits:
        return None
    value = int(digits)
    return value if 10 <= value <= 9999 else None


def parse_hp(text: str) -> int | None:
    """'123/123 PS', '123 / 123 HP' -> 123 (the maximum HP)."""
    match = re.fullmatch(r"(\d{1,3})\s*/\s*(\d{1,3})\s*(?:HP|PS)?", text.strip(), re.I)
    if match:
        current, maximum = map(int, match.groups())
        if current <= maximum and maximum >= 10:
            return maximum
    return None
