"""Command line.

    python -m scanner ler VIDEO [-o saida.csv]
    python -m scanner calibrar VIDEO [--segundo 3]
"""

from __future__ import annotations

import argparse
from pathlib import Path

import cv2
import pandas as pd

from .config import ROOT, REGIONS_FILE, Regions
from .frames import StillFrame, still_frames
from .reader import read_frame
from .species import load_species, load_aliases

IMAGES = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}


def source_frames(path, regions, second=None):
    if not path.is_file():
        raise ValueError(f"Arquivo não encontrado: {path.resolve()}")
    if path.suffix.lower() in IMAGES:
        frame = cv2.imread(str(path))
        if frame is None:
            raise ValueError(f"Imagem ilegível: {path}")
        yield StillFrame(0, frame)
    elif second is None:
        details = tuple(v for k, v in regions.boxes().items() if k != "change_probe")
        yield from still_frames(path, regions.change_probe, details=details)
    else:
        capture = cv2.VideoCapture(str(path))
        try:
            capture.set(cv2.CAP_PROP_POS_MSEC, second * 1000)
            ok, frame = capture.read()
        finally:
            capture.release()
        if not ok:
            raise ValueError("Não consegui ler esse ponto do vídeo. Tente --segundo 0.")
        yield StillFrame(second, frame)


def save_image(path, image):
    if not cv2.imwrite(str(path), image):
        raise OSError(f"Falha ao salvar {path}")


def select_regions(frame, regions):
    labels = ["CP / PC", "Nome", "PS atual / maximo", "Barra de ataque",
              "Barra de defesa", "Barra de PS", "Area do Pokemon"]
    h, w = frame.shape[:2]
    scale = min(1, 680 / h, 1000 / w)
    view = cv2.resize(frame, (round(w * scale), round(h * scale)), interpolation=cv2.INTER_AREA)
    height, width = view.shape[:2]
    try:
        for i, (key, label) in enumerate(zip(regions.boxes(), labels), 1):
            title = f"{i}/7 {label} - ENTER confirma, ESC cancela tudo"
            x, y, rw, rh = cv2.selectROI(title, view, False, False)
            cv2.destroyWindow(title)
            if not rw or not rh:
                raise SystemExit("Calibração cancelada. Configuração preservada.")
            setattr(regions, key, (x / width, y / height, (x + rw) / width, (y + rh) / height))
    finally:
        cv2.destroyAllWindows()


def process_file(source: Path, out_dir: Path) -> list[dict]:
    """Read a video or image, save one PNG per Pokemon and return the CSV rows."""
    regions = Regions.load()
    species = load_species()
    aliases = load_aliases(species)
    if not REGIONS_FILE.exists():
        print("Aviso: usando regiões estimadas. Execute calibrar --visual.")
    out_dir.mkdir(parents=True, exist_ok=True)

    rows = []
    for number, still in enumerate(source_frames(source, regions), start=1):
        reading = read_frame(still.image, still.time_s, regions, species, aliases)
        if still.possible_duplicate:
            reading.reasons.append("dados semelhantes após transição, conferir duplicata")
        if not REGIONS_FILE.exists():
            reading.reasons.append("regiões padrão sem calibração")
        frame_file = out_dir / f"{number:03d}.png"
        save_image(frame_file, still.image)
        row = {"n": number, **reading.as_row(), "quadro": frame_file.name}
        rows.append(row)
        flag = "  <- REVISAR" if reading.review else ""
        print(f"{number:3d}  {row['especie'] or row['nome_lido']:<15} CP {row['cp']}  PS {row['ps']}  "
              f"IV {row['iv_ataque']}/{row['iv_defesa']}/{row['iv_ps']}{flag}")

    if not rows:
        raise ValueError("Nenhuma tela estável encontrada. Pause mais tempo em cada avaliação.")
    return rows


def write_csv(rows: list[dict], path: Path) -> None:
    pd.DataFrame(rows).convert_dtypes().to_csv(path, index=False, encoding="utf-8-sig")


def cmd_read(args: argparse.Namespace) -> None:
    out_dir = ROOT / "saida" / Path(args.video).stem
    rows = process_file(Path(args.video), out_dir)
    csv_path = Path(args.output) if args.output else out_dir / "leitura.csv"
    write_csv(rows, csv_path)
    review = sum(r["revisar"] == "sim" for r in rows)
    print(f"\n{len(rows)} Pokemon lidos, {review} para revisar. CSV: {csv_path}")


def cmd_calibrate(args: argparse.Namespace) -> None:
    """Save a frame with the current regions drawn, plus a 10% grid."""
    regions = Regions.load()
    frame = next(source_frames(Path(args.video), regions, args.segundo)).image
    if args.visual:
        select_regions(frame, regions)

    h, w = frame.shape[:2]
    for i in range(1, 10):
        cv2.line(frame, (int(w * i / 10), 0), (int(w * i / 10), h), (200, 200, 200), 1)
        cv2.line(frame, (0, int(h * i / 10)), (w, int(h * i / 10)), (200, 200, 200), 1)
        cv2.putText(frame, f"{i / 10:.1f}", (int(w * i / 10) + 2, 20), cv2.FONT_HERSHEY_SIMPLEX, 0.5, (0, 0, 255), 1)
        cv2.putText(frame, f"{i / 10:.1f}", (2, int(h * i / 10) - 2), cv2.FONT_HERSHEY_SIMPLEX, 0.5, (0, 0, 255), 1)
    for name, (x0, y0, x1, y1) in regions.boxes().items():
        cv2.rectangle(frame, (int(x0 * w), int(y0 * h)), (int(x1 * w), int(y1 * h)), (0, 255, 0), 2)
        cv2.putText(frame, name, (int(x0 * w), int(y0 * h) - 4), cv2.FONT_HERSHEY_SIMPLEX, 0.5, (0, 255, 0), 1)
    out = ROOT / "saida" / "calibracao.png"
    out.parent.mkdir(exist_ok=True)
    save_image(out, frame)
    if args.visual:
        regions.save()
    print(f"Resolução {w}x{h}. Prévia: {out}")
    print("Regiões salvas." if args.visual else "Para ajustar e salvar, use --visual.")


def cmd_web(args: argparse.Namespace) -> None:
    from .web import serve

    serve(args.porta)


def main() -> None:
    parser = argparse.ArgumentParser(prog="scanner")
    sub = parser.add_subparsers(dest="command", required=True)
    read = sub.add_parser("ler", help="ler vídeo ou imagem e gerar CSV")
    read.add_argument("video")
    read.add_argument("-o", "--output")
    read.set_defaults(func=cmd_read)
    calibrate = sub.add_parser("calibrar", help="desenhar as regioes sobre um quadro")
    calibrate.add_argument("video")
    calibrate.add_argument("--visual", action="store_true", help="selecionar regiões com o mouse")
    calibrate.add_argument("--segundo", type=float, default=2.0)
    calibrate.set_defaults(func=cmd_calibrate)
    web = sub.add_parser("web", help="abrir a página para usar pelo celular")
    web.add_argument("--porta", type=int, default=8000)
    web.set_defaults(func=cmd_web)
    args = parser.parse_args()
    try:
        args.func(args)
    except (ValueError, OSError, cv2.error) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
