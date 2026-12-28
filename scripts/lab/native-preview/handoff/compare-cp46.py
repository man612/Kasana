"""Compare actual CP45/CP46 Compose captures. Never write the golden reference."""
import csv
import json
from pathlib import Path
import sys

from PIL import Image, ImageChops

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "cloud"))
import audit
from surfaces import surface_checks

latest, *baselines = (Path(p) / "renders" for p in sys.argv[1:])
out = Path("docs/lab/native/preview/performance/g45/motion/cp46")
out.mkdir(exist_ok=True)
assert latest.is_dir() and baselines and all(p.is_dir() for p in baselines)
seen = set()
with (out / "banding.tsv").open("w") as target:
    save = csv.writer(target, delimiter="\t", lineterminator="\n").writerow
    save(["Gambar", "Lebar", "Tinggi", "Piksel berubah", "Persen"])
    for before in baselines:
        for old in sorted(before.glob("*.png")):
            if old.name in seen:
                raise ValueError("Ambiguous baseline " + old.name)
            seen.add(old.name)
            with Image.open(old) as a, Image.open(latest / old.name) as b:
                assert a.size == b.size, old.name
                r, g, blue = ImageChops.difference(a.convert("RGB"), b.convert("RGB")).split()
                total = a.width * a.height
                delta = total - ImageChops.lighter(ImageChops.lighter(r, g), blue).histogram()[0]
                save([old.name, *a.size, delta, f"{100 * delta / total:.3f}"])
for size in ("360", "390"):
    for theme in ("day", "night"):
        for tab in ("Dashboard", "Accounts", "Journal", "Analysis", "Add"):
            assert f"cp46-{size}-{theme}-{tab}.png" in seen
print(f"{len(seen)} gambar dengan ukuran yang sama")
reference = json.loads((audit.HERE / "visual.json").read_text())
with (out / "acuan.tsv").open("w") as target:
    save = csv.writer(target, delimiter="\t", lineterminator="\n").writerow
    save(["Gambar", "Hasil perbandingan acuan"])
    for name, expected in reference.items():
        issue = audit.compare(expected, audit.signature(latest / (name + ".png")))
        save([name, issue or "Dalam toleransi"])
surface_checks(latest)
print("Bentuk lembar, perforasi struk dan lengkungan dompet sesuai pemeriksaan piksel.")
