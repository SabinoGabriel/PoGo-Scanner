"""Read the three appraisal bars (0-15) by colour, without OCR."""

from __future__ import annotations

from dataclasses import dataclass

import cv2
import numpy as np


@dataclass
class BarReading:
    value: int | None
    fraction: float
    confident: bool


def read_bar(bar: np.ndarray, saturation_min: int = 70) -> BarReading:
    """Fraction of the bar that is coloured (orange/red) versus grey.

    Looks at the middle rows of the crop. White/background columns (gaps between
    segments, margins) are ignored; coloured columns count as filled, grey ones
    as empty.
    """
    if bar.size == 0:
        return BarReading(None, 0.0, False)
    h = bar.shape[0]
    band = bar[max(0, h // 2 - 2) : h // 2 + 3]
    hsv = cv2.cvtColor(band, cv2.COLOR_BGR2HSV)
    sat = hsv[..., 1].mean(axis=0)
    val = hsv[..., 2].mean(axis=0)

    hue = hsv[..., 0]
    warm = ((hue <= 28) | (hue >= 165)).mean(axis=0) >= 0.6
    filled = warm & (sat >= saturation_min) & (val >= 110)
    # Grey track: low saturation and not almost white.
    empty = (sat < saturation_min / 2) & (val >= 150) & (val < 240)
    track = filled | empty
    if track.sum() < max(15, 0.55 * len(track)) or (sat >= saturation_min).sum() - filled.sum() > len(track) * .04:
        return BarReading(None, 0.0, False)
    # A blank grey panel is not evidence of an empty appraisal bar.
    runs = np.split(np.flatnonzero(track), np.where(np.diff(np.flatnonzero(track)) > 1)[0] + 1)
    if not filled.any() and sum(len(run) >= len(track) * .12 for run in runs) != 3:
        return BarReading(None, 0.0, False)
    sequence = filled[track]
    boundary = int(sequence.sum())
    if np.count_nonzero(sequence[boundary:]) > max(1, len(sequence) * .025):
        return BarReading(None, 0.0, False)

    columns = np.flatnonzero(track)
    start, end = columns[0], columns[-1] + 1
    fraction = float(filled[start:end].sum() / track[start:end].sum())
    value = int(round(fraction * 15))
    # Close to a half step means the reading could go either way.
    confident = abs(fraction * 15 - round(fraction * 15)) < 0.35
    return BarReading(value, fraction, confident)
