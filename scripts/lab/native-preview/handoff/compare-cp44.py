"""Report CP43/CP44 pixels and the independent cloud reference without changing its gates."""
import csv
import json
from pathlib import Path
import sys

from PIL import Image, ImageChops

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "cloud"))
import audit
from surfaces import surface_checks

previous, latest = [Path(folder) / "renders" for folder in sys.argv[1:]]
output = Path("docs/lab/native/preview/performance/g45/motion/cp44")
output.mkdir(exist_ok=True)
reference = json.loads((audit.HERE / "visual.json").read_text())


def rgb(path):
    with Image.open(path) as image:
        return image.convert("RGB")


def count_changed(a, b):
    assert a.size == b.size
    r, g, blue = ImageChops.difference(a, b).split()
    return a.width * a.height - ImageChops.lighter(ImageChops.lighter(r, g), blue).histogram()[0]


def edges(paper, y):
    flags = [paper.getpixel((x, y)) != paper.getpixel((24, y)) for x in range(26, 364)]
    return sum(a != b for a, b in zip(flags, flags[1:]))


notes = []
for name, renders in (("CP43", previous), ("CP44", latest)):
    try:
        surface_checks(renders)
    except ValueError as exc:
        notes.append(f"{name} · surface_checks · {exc}")
    else:
        notes.append(f"{name} · surface_checks · OK")
    for tone in ("Classic", "Soft", "Round"):
        receipt = rgb(renders / f"paper-{tone}.png")
        assert receipt.size == (390, 844)
        detail = ", ".join(f"y={y} → {edges(receipt, y)}" for y in (416, 417, 479))
        notes.append(f"{name} · {tone} · transisi warna {detail}")
(output / "acuan.txt").write_text("\n".join(notes) + "\n")
print("\n".join(notes))
views = list(reference) + [stem + tone + suffix for tone in ("Classic", "Soft", "Round")
                           for stem, suffix in [("paper-", ""), ("sheet-corners-", "-390"), ("sleeve-", "")]]
with (output / "acuan.tsv").open("w") as f:
    write = csv.writer(f, delimiter="\t", lineterminator="\n").writerow
    write(["Gambar", "CP43 vs visual.json", "CP44 vs visual.json", "Piksel RGB berubah CP43 ke CP44"])
    for name in views:
        pair = [renders / (name + ".png") for renders in [previous, latest]]
        details = [audit.compare(reference[name], audit.signature(file)) or "OK"
                   for file in pair] if name in reference else ["—", "—"]
        write([name, *details, count_changed(*map(rgb, pair))])
