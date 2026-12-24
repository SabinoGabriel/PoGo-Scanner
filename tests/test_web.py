import json
import threading
from urllib.error import HTTPError
from urllib.request import Request, urlopen

import pytest

from scanner import web


@pytest.fixture
def server(tmp_path, monkeypatch):
    monkeypatch.setattr(web, "ROOT", tmp_path)
    rows = [{"n": 1, "especie": "Nidoqueen", "revisar": "nao", "quadro": "001.png"}]
    monkeypatch.setattr(web, "process_file", lambda source, out_dir: rows)
    srv = web.make_server(0, "segredo", host="127.0.0.1")
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    yield f"http://127.0.0.1:{srv.server_address[1]}"
    srv.shutdown()
    srv.server_close()


def status(url, data=None):
    try:
        with urlopen(Request(url, data=data)) as response:
            return response.status, response.read()
    except HTTPError as error:
        return error.code, error.read()


def test_upload_and_download(server):
    assert status(f"{server}/?k=segredo")[0] == 200
    code, body = status(f"{server}/ler?k=segredo&ext=.mp4", b"video")
    assert code == 200
    run = json.loads(body)["id"]
    code, csv = status(f"{server}/saida/{run}/leitura.csv?k=segredo")
    assert code == 200 and b"Nidoqueen" in csv


def test_rejects(server):
    assert status(f"{server}/?k=errado")[0] == 403
    assert status(f"{server}/ler?k=segredo&ext=.exe", b"x")[0] == 400
    assert status(f"{server}/saida/../regions.json?k=segredo")[0] == 404
