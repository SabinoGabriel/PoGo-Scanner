import csv
from argparse import Namespace

import cv2
import numpy as np
import pytest

from scanner import __main__ as cli
from scanner.bars import read_bar
from scanner.config import Regions
from scanner.frames import still_frames, crop
from scanner.ocr import parse_hp
from scanner.species import load_aliases, match_name
from tests.test_scanner import SPECIES, make_bar


@pytest.mark.parametrize("color", [(0, 255, 0), (210, 210, 210), (255, 0, 0), (0, 0, 0)])
def test_invalid_bar(color):
    assert read_bar(np.full((20, 300, 3), color, np.uint8)).value is None


def test_forms_and_aliases(tmp_path):
    assert match_name("Stunfisk", SPECIES).candidates == ("stunfisk", "stunfisk_galarian")
    assert match_name("Stunfisk (Galarian)", SPECIES).species.species_id == "stunfisk_galarian"
    path = tmp_path / "apelidos.json"
    path.write_text('{"Fofo":"stunfisk_galarian"}')
    match = match_name("fofo", SPECIES, aliases=load_aliases(SPECIES, path))
    assert match.alias and match.species.species_id == "stunfisk_galarian"
    path.write_text('{"Fofo":"desconhecido"}')
    with pytest.raises(ValueError):
        load_aliases(SPECIES, path)


@pytest.mark.parametrize("text", ["123123", "130/120 PS", "12/", "0/0"])
def test_bad_hp(text):
    assert parse_hp(text) is None


def test_similar_screens(tmp_path):
    path = tmp_path / "similar.avi"
    writer = cv2.VideoWriter(str(path), cv2.VideoWriter_fourcc(*"MJPG"), 30, (200, 400))
    for width in [20, 40, 40]:
        frame = np.full((400, 200, 3), 255, np.uint8)
        frame[300:320, 20:20+width] = 0
        for _ in range(30):
            writer.write(frame)
    writer.release()
    assert len(list(still_frames(path, (0, 0, 1, .5), details=((.1, .75, .9, .8),)))) == 2


def test_matching_fields_after_swipe(tmp_path):
    path = tmp_path / "swipe.avi"
    writer = cv2.VideoWriter(str(path), cv2.VideoWriter_fourcc(*"MJPG"), 6, (200, 400))
    for color in [255] * 6 + [0] + [255] * 6:
        writer.write(np.full((400, 200, 3), color, np.uint8))
    writer.release()
    frames = list(still_frames(path, (0, 0, 1, .5), details=((0, .5, 1, 1),)))
    assert [f.possible_duplicate for f in frames] == [False, True]


def test_calibration(monkeypatch):
    frame = np.zeros((400, 200, 3), np.uint8)
    monkeypatch.setattr(cv2, "destroyWindow", lambda *_: None)
    monkeypatch.setattr(cv2, "destroyAllWindows", lambda: None)
    monkeypatch.setattr(cv2, "selectROI", lambda *_: (20, 40, 100, 200))
    regions = Regions()
    cli.select_regions(frame, regions)
    assert set(regions.boxes().values()) == {(.1, .1, .6, .6)}
    monkeypatch.setattr(cv2, "selectROI", lambda *_: (0, 0, 0, 0))
    with pytest.raises(SystemExit):
        cli.select_regions(frame, regions)


@pytest.mark.parametrize("ext", ["png", "avi"])
def test_csv(tmp_path, monkeypatch, ext):
    monkeypatch.setattr(cli, "ROOT", tmp_path)
    monkeypatch.setattr(cli, "load_species", lambda: SPECIES)
    monkeypatch.setattr(cli, "load_aliases", lambda _: {})
    monkeypatch.setattr(cli.Regions, "load", lambda: Regions())
    image = np.full((1600, 850, 3), 255, np.uint8)
    regions = Regions()
    for box, text in [(regions.cp, "CP 1234"), (regions.hp, "123/145"), (regions.name, "Nidoqueen")]:
        cv2.putText(crop(image, box), text, (12, 45), cv2.FONT_HERSHEY_SIMPLEX, 1.4, (0, 0, 0), 3)
    for box, value in [(regions.bar_attack, 15), (regions.bar_defense, 0), (regions.bar_stamina, 10)]:
        area = crop(image, box)
        area[:] = cv2.resize(make_bar(value), (area.shape[1], area.shape[0]))
    path = tmp_path / f"teste.{ext}"
    if ext == "png":
        assert cv2.imwrite(str(path), image)
    else:
        writer = cv2.VideoWriter(str(path), cv2.VideoWriter_fourcc(*"MJPG"), 6, (850, 1600))
        for _ in range(6):
            writer.write(image)
        writer.release()
    cli.cmd_read(Namespace(video=str(path), output=None))
    folder = tmp_path / "saida" / "teste"
    with (folder / "leitura.csv").open(encoding="utf-8-sig") as f:
        row, = csv.DictReader(f)
    assert (folder / row["quadro"]).exists()
    assert (row["especie"], row["cp"], row["ps"]) == ("Nidoqueen", "1234", "145")
    assert (row["iv_ataque"], row["iv_defesa"], row["iv_ps"]) == ("15", "0", "10")
    assert row["iv_percentual"] == "55.56"
    assert 0 <= float(row["confianca"]) <= 100
