"""Periksa arsip tanpa jaringan. Jalankan dari folder mana pun dengan Python 3.9+."""
import json
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def walk(obj):
    if isinstance(obj, dict):
        yield obj
        for value in obj.values():
            yield from walk(value)
    elif isinstance(obj, list):
        for value in obj:
            yield from walk(value)


for relative in ("Desain-01/Lajur.pen", "Desain-02/Lajur.pen", "Desain-03/Dasbor.pen"):
    pen = root / "Pen" / relative
    doc = json.loads(pen.read_bytes())
    ids, refs, links = [], set(), set()
    for node in walk(doc):
        if "id" in node:
            ids.append(node["id"])
        if node.get("type") == "ref":
            refs.add(node["ref"])
        for key in ("url", "scriptUri"):
            if node.get(key):
                links.add(node[key])
    require(len(ids) == len(set(ids)), f"{pen} memuat ID ganda")
    require(not refs.difference(ids), f"{pen} kehilangan komponen {refs.difference(ids)}")
    for uri in links:
        asset = (pen.parent / uri).resolve()
        require(pen.parent in asset.parents and asset.is_file() and asset.stat().st_size,
                f"{pen} kehilangan aset lokal {uri}")
    print(f"{relative} · {len(doc['children'])} halaman · {len(links)} aset tertaut")

base = "apps/android/shared/src/commonMain/kotlin/"
kit = root / "Integrasi" / "Lajur-Kasana.zip"
with zipfile.ZipFile(kit) as z:
    require(z.testzip() is None and len(z.namelist()) == 18, "Paket Kasana tidak utuh")
    for name in z.namelist():
        require(name.startswith(base), name)
        rel = name[len(base):]
        if rel.startswith("lajur/kit/"):
            src = root / "LajurMotion/lajur/src/commonMain/kotlin" / rel
        elif rel.startswith("lajur/studio/"):
            src = root / "LajurStudio/design/src/commonMain/kotlin" / rel
        elif rel == "id/lajur/mobile/StudioAdapter.kt":
            src = root / "LajurStudio/integration/kasana/StudioAdapter.kt"
        else:
            raise SystemExit(f"Sumber tak dikenal dalam paket {rel}")
        require(src.read_bytes() == z.read(name), f"Versi kit dan sumber berbeda di {rel}")
print("Kit Kasana · 18 sumber Kotlin sama persis")

contract = root / "LajurStudio/verification/contract/LajurUi.kt"
patch = (root / "Integrasi/Kasana/Lajur-UI.patch").read_text(encoding="utf8")
marker = "+++ b/" + base + "id/lajur/mobile/LajurUi.kt"
require(marker in patch, "Kontrak tidak ditemukan dalam patch")
hunk = patch.split(marker, 1)[1].split("\ndiff --git ", 1)[0]
lines = [x[1:] for x in hunk.splitlines() if x.startswith("+")]
require(lines == contract.read_text(encoding="utf8").splitlines(), "Kontrak berbeda dari patch")
print("Kontrak · LajurUi.kt sesuai dengan patch")
