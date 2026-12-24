import cv2
import numpy as np
import pytest

from scanner.bars import read_bar
from scanner.frames import still_frames
from scanner.ocr import parse_cp, parse_hp, read_text
from scanner.species import Species, match_name

ORANGE = (59, 138, 232)  # BGR
GREY = (226, 226, 226)
WHITE = (255, 255, 255)


def make_bar(value: int, width: int = 300) -> np.ndarray:
    """Three-segment bar like the appraisal screen, with gaps between segments."""
    img = np.full((20, width + 40, 3), WHITE, np.uint8)
    seg = width // 3
    for s in range(3):
        x0 = 20 + s * seg + 3
        x1 = 20 + (s + 1) * seg - 3
        img[5:15, x0:x1] = GREY
        filled_cols = min(max(value - s * 5, 0), 5) / 5 * (x1 - x0)
        img[5:15, x0 : x0 + int(filled_cols)] = ORANGE
    return img


@pytest.mark.parametrize("value", [0, 1, 4, 5, 7, 10, 13, 14, 15])
def test_bar_values(value):
    reading = read_bar(make_bar(value))
    assert reading.value == value
    assert reading.confident


def test_empty_crop_is_not_confident():
    assert not read_bar(np.full((20, 100, 3), WHITE, np.uint8)).confident


def test_parse_cp_and_hp():
    assert parse_cp("CP 1234") == 1234
    assert parse_cp("PC1 500") == 1500
    assert parse_cp("CP") is None
    assert parse_hp("123/145 PS") == 145
    assert parse_hp("98 / 98 HP") == 98


def test_ocr_reads_rendered_digits():
    img = np.full((60, 300, 3), WHITE, np.uint8)
    cv2.putText(img, "CP 1234", (10, 45), cv2.FONT_HERSHEY_SIMPLEX, 1.4, (0, 0, 0), 3)
    assert parse_cp(read_text(img, whitelist="CP0123456789 ").text) == 1234


SPECIES = [
    Species("stunfisk", "Stunfisk", 618),
    Species("stunfisk_galarian", "Stunfisk (Galarian)", 618),
    Species("nidoqueen", "Nidoqueen", 31),
    Species("kommo_o", "Kommo-o", 784),
]


def test_name_match_tolerates_ocr_errors_and_nicknames():
    assert match_name("Nid0queen", SPECIES).species.dex == 31
    assert match_name("Kommo-o", SPECIES).species.dex == 784
    assert match_name("Stunfisk", SPECIES).species.species_id == "stunfisk"
    assert match_name("Fofinho", SPECIES).species is None


def test_still_frames_one_per_screen(tmp_path):
    path = tmp_path / "video.avi"
    writer = cv2.VideoWriter(str(path), cv2.VideoWriter_fourcc(*"MJPG"), 30, (200, 400))
    colours = [(30, 30, 200), (30, 200, 30), (200, 30, 30)]
    for colour in colours:
        for _ in range(30):  # 1 s still per "Pokemon"
            writer.write(np.full((400, 200, 3), colour, np.uint8))
        for t in range(6):  # swipe: noisy transition
            writer.write(np.random.default_rng(t).integers(0, 255, (400, 200, 3), np.uint8))
    writer.release()

    frames = list(still_frames(path, (0.1, 0.1, 0.9, 0.4)))
    assert len(frames) == 3
