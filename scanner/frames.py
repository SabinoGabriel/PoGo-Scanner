"""Pick one still frame per Pokemon from a screen recording."""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
from typing import Iterator

import cv2
import numpy as np

from .config import Box


def crop(image: np.ndarray, box: Box) -> np.ndarray:
    h, w = image.shape[:2]
    x0, y0, x1, y1 = box
    return image[int(y0 * h) : int(y1 * h), int(x0 * w) : int(x1 * w)]


@dataclass
class StillFrame:
    time_s: float
    image: np.ndarray
    possible_duplicate: bool = False


def _signature(image: np.ndarray, probe: Box) -> np.ndarray:
    gray = cv2.cvtColor(crop(image, probe), cv2.COLOR_BGR2GRAY)
    return cv2.resize(gray, (64, 64)).astype(np.float32)


def still_frames(
    video: Path,
    probe: Box,
    sample_fps: float = 6.0,
    still_threshold: float = 4.0,
    change_threshold: float = 12.0,
    min_still: int = 3,
    details: tuple[Box, ...] = (),
) -> Iterator[StillFrame]:
    """Yield the frame where the screen settles after each change.

    A frame counts as "still" when it barely differs from the previous sample.
    When details are provided, compare each field separately. A transition
    followed by identical fields is preserved for manual review.
    """
    capture = cv2.VideoCapture(str(video))
    if not capture.isOpened():
        raise FileNotFoundError(f"Nao consegui abrir o video: {video}")
    fps = capture.get(cv2.CAP_PROP_FPS) or 30.0
    step = max(1, round(fps / sample_fps))

    previous = None
    last_emitted = None
    last_details = None
    previous_details = None
    transition = False
    still_count = 0
    index = 0
    try:
        while True:
            ok, frame = capture.read()
            if not ok:
                break
            if index % step:
                index += 1
                continue
            sig = _signature(frame, probe)
            fields = np.stack([_signature(frame, box) for box in details]) if details else None
            stable = previous is not None and np.abs(sig - previous).mean() < still_threshold
            if fields is not None and previous_details is not None:
                # Ignore character animations when text and appraisal bars are steady.
                stable = np.abs(fields - previous_details).mean(axis=(1, 2)).max() < still_threshold
            if stable:
                still_count += 1
            else:
                still_count = 0
                if previous is not None and np.abs(sig - previous).mean() > change_threshold:
                    transition = True
            previous = sig
            previous_details = fields

            is_new = last_emitted is None or np.abs(sig - last_emitted).mean() > change_threshold
            possible_duplicate = False
            if fields is not None and last_details is not None:
                delta = np.abs(fields - last_details).mean(axis=(1, 2)).max()
                possible_duplicate = transition and delta <= still_threshold
                is_new = delta > still_threshold or transition
            if still_count >= min_still and is_new:
                last_emitted = sig
                last_details = fields
                transition = False
                yield StillFrame(time_s=index / fps, image=frame.copy(), possible_duplicate=possible_duplicate)
            index += 1
    finally:
        capture.release()
