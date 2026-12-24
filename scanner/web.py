"""Small web page so the phone can send a recording to this computer.

Only the standard library. Meant for the home network: every request needs the
random key that is part of the address printed at startup.
"""

from __future__ import annotations

import json
import re
import secrets
import socket
import threading
from datetime import datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

import cv2

from .__main__ import IMAGES, process_file, write_csv
from .config import REGIONS_FILE, ROOT

VIDEOS = {".mp4", ".mov", ".webm", ".mkv", ".avi"}
MAX_BYTES = 1024**3
RESULT_PATH = re.compile(r"^/saida/(web-[0-9-]+)/(leitura\.csv|\d{3,}\.png)$")

PAGE = """<!doctype html>
<html lang="pt-br"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>pogo-scanner</title>
<style>
body{font-family:system-ui,sans-serif;margin:16px;max-width:640px}
input,button,.csv{font-size:1rem;margin:6px 0;display:block}
button{padding:12px 20px}
.card{border:1px solid #ccc;border-radius:8px;padding:10px;margin:8px 0}
.warn{background:#fff3cd;border-color:#e0b000}
</style></head><body>
<h1>pogo-scanner</h1>
__WARNING__
<p>Escolha a gravação (ou captura) da tela com a avaliação aberta.</p>
<input type="file" id="file" accept="video/*,image/*">
<button id="send">Ler</button>
<p id="status"></p><div id="result"></div>
<script>
const key = new URLSearchParams(location.search).get("k");
const $ = id => document.getElementById(id);
function add(parent, tag, text, cls) {
  const el = document.createElement(tag);
  el.textContent = text; if (cls) el.className = cls;
  parent.appendChild(el); return el;
}
$("send").onclick = async () => {
  const file = $("file").files[0];
  if (!file) { $("status").textContent = "Escolha um arquivo."; return; }
  const ext = file.name.slice(file.name.lastIndexOf(".")).toLowerCase();
  $("send").disabled = true; $("result").textContent = "";
  $("status").textContent = "Enviando e lendo, aguarde...";
  try {
    const res = await fetch(`/ler?k=${key}&ext=${encodeURIComponent(ext)}`, {method: "POST", body: file});
    const data = await res.json();
    if (!res.ok) throw new Error(data.error);
    const base = `/saida/${data.id}/`;
    const review = data.rows.filter(r => r.revisar === "sim").length;
    $("status").textContent = `${data.rows.length} Pokémon lidos, ${review} para revisar.`;
    const csv = add($("result"), "a", "Baixar CSV", "csv");
    csv.href = `${base}leitura.csv?k=${key}`;
    for (const r of data.rows) {
      const card = add($("result"), "div", "", r.revisar === "sim" ? "card warn" : "card");
      add(card, "strong", `${r.n}. ${r.especie || r.nome_lido || "?"}`);
      add(card, "div", `CP ${r.cp ?? "?"} · PS ${r.ps ?? "?"} · IV ${r.iv_ataque ?? "?"}/${r.iv_defesa ?? "?"}/${r.iv_ps ?? "?"}`);
      if (r.motivo) add(card, "small", r.motivo);
      const img = add(card, "a", "Ver imagem", "csv");
      img.href = `${base}${r.quadro}?k=${key}`; img.target = "_blank";
    }
  } catch (e) {
    $("status").textContent = "Erro: " + e.message;
  } finally {
    $("send").disabled = false;
  }
};
</script></body></html>"""

WARNING = ('<p class="card warn">Ainda sem calibração (regions.json): '
           "as leituras provavelmente sairão erradas.</p>")


def make_server(port: int, key: str, host: str = "0.0.0.0") -> ThreadingHTTPServer:
    lock = threading.Lock()  # one reading at a time

    class Handler(BaseHTTPRequestHandler):
        def reply(self, status: int, body: bytes, kind: str, extra: dict | None = None) -> None:
            self.send_response(status)
            self.send_header("Content-Type", kind)
            self.send_header("Content-Length", str(len(body)))
            for name, value in (extra or {}).items():
                self.send_header(name, value)
            self.end_headers()
            self.wfile.write(body)

        def fail(self, status: int, message: str) -> None:
            self.reply(status, json.dumps({"error": message}).encode(), "application/json")

        def authorized(self, query: dict) -> bool:
            sent = query.get("k", [""])[0]
            return secrets.compare_digest(sent.encode(), key.encode())

        def do_GET(self) -> None:
            url = urlsplit(self.path)
            if not self.authorized(parse_qs(url.query)):
                return self.fail(403, "Use o endereço completo mostrado no computador.")
            if url.path == "/":
                page = PAGE.replace("__WARNING__", "" if REGIONS_FILE.exists() else WARNING)
                return self.reply(200, page.encode(), "text/html; charset=utf-8")
            match = RESULT_PATH.match(url.path)
            file = ROOT / "saida" / match[1] / match[2] if match else None
            if not file or not file.is_file():
                return self.fail(404, "Não encontrado.")
            if file.suffix == ".csv":
                attach = {"Content-Disposition": 'attachment; filename="leitura.csv"'}
                return self.reply(200, file.read_bytes(), "text/csv; charset=utf-8", attach)
            self.reply(200, file.read_bytes(), "image/png")

        def do_POST(self) -> None:
            url = urlsplit(self.path)
            query = parse_qs(url.query)
            ext = query.get("ext", [""])[0].lower()
            size = int(self.headers.get("Content-Length") or 0)
            if not self.authorized(query) or url.path != "/ler":
                return self.fail(403, "Acesso negado.")
            if ext not in VIDEOS | IMAGES:
                return self.fail(400, "Envie um vídeo ou uma imagem.")
            if not 0 < size <= MAX_BYTES:
                return self.fail(413, "Arquivo vazio ou maior que 1 GB.")

            run = "web-" + datetime.now().strftime("%Y%m%d-%H%M%S-%f")
            out_dir = ROOT / "saida" / run
            out_dir.mkdir(parents=True)
            source = out_dir / f"envio{ext}"
            with source.open("wb") as target:
                while size:
                    chunk = self.rfile.read(min(size, 1 << 20))
                    if not chunk:
                        return self.fail(400, "Envio interrompido.")
                    target.write(chunk)
                    size -= len(chunk)
            try:
                with lock:
                    rows = process_file(source, out_dir)
                    write_csv(rows, out_dir / "leitura.csv")
            except (ValueError, OSError, cv2.error) as error:
                return self.fail(422, str(error))
            body = json.dumps({"id": run, "rows": rows}).encode()
            self.reply(200, body, "application/json")

        def log_message(self, *args) -> None:  # keeps the key out of the terminal log
            pass

    return ThreadingHTTPServer((host, port), Handler)


def lan_addresses() -> list[str]:
    found = set(socket.gethostbyname_ex(socket.gethostname())[2])
    return sorted(ip for ip in found if not ip.startswith(("127.", "169.254.")))


def serve(port: int) -> None:
    key = secrets.token_hex(4)
    server = make_server(port, key)
    print("No celular (mesma rede Wi-Fi), abra um destes endereços:\n")
    for ip in lan_addresses():
        print(f"  http://{ip}:{port}/?k={key}")
    print(f"\nNeste computador: http://localhost:{port}/?k={key}\nCtrl+C para desligar.")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
