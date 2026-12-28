"""Join the CP34 route list to successful synthetic tests. Run from the repo root."""
import csv
from collections import Counter, defaultdict
from pathlib import Path
import re
import subprocess
import sys
from xml.etree import ElementTree as ET

root = Path("docs/lab/native/preview/performance/g45/motion")
# Older checkpoints remain reproducible. The new run writes to its own directory.
cp46 = sys.argv[1:2] == ["--cp46"]
if cp46:
    del sys.argv[1]
out = root / ("cp46" if cp46 else "cp44")
out.mkdir(exist_ok=True)
runs = list(map(Path, sys.argv[1:]))
if not runs:
    raise SystemExit("Berikan direktori hasil uji utama dan tambahan.")


def read(name):
    with (root / "cp34" / name).open(encoding="utf-8-sig") as data:
        return list(csv.DictReader(data))


def save(name, header, rows):
    with (out / name).open("w", encoding="utf-8-sig" if name.endswith(".csv") else "utf-8") as f:
        writer = csv.writer(f, delimiter="," if name.endswith(".csv") else "\t", lineterminator="\n")
        writer.writerow(header.split("|"))
        writer.writerows(rows)


def events(name, column):
    for run, cases in passed.items():
        path = run / (name + ".tsv")
        if path.exists():
            for row in csv.reader(path.open(), delimiter="\t"):
                if row[column] in cases and latest[row[column]] == run:
                    yield row


passed = {}
for run in runs:
    cases = [case for f in (run / "tests").glob("TEST-*.xml") for case in ET.parse(f).iter("testcase")]
    if cp46:
        # The full Android task also selects one test restricted by its own
        # assumption to the disposable integration workflow. Never count it.
        excluded = [case for case in cases if case.get("classname") == "id.lajur.lab.IsolatedBookTest"
                    and case.get("name") == "authenticatedCatalogRoundTrip"
                    and len(case) == 1 and case[0].tag == "skipped"]
        if excluded:
            print("Dilewati di luar workflow integrasi: IsolatedBookTest.authenticatedCatalogRoundTrip")
            cases = [case for case in cases if case not in excluded]
    assert cases and not any(len(case) for case in cases), run
    passed[run] = {case.get("classname").split(".")[-1] + "." + case.get("name") for case in cases}
ok = set.union(*passed.values())
latest = {name: run for run, cases in passed.items() for name in cases}
history = read("cp34.csv")
routes = list(csv.reader((runs[0] / "routes.tsv").open(), delimiter="\t"))
doors = {r[0]: r[2] for r in routes if r[0].startswith(("feature-", "menu-report-"))}
panels = {r[1] for r in routes if r[0] == "panel"}
tabs = {r[1] for r in routes if r[0] == "tab"}
for keys, kinds in [(doors.keys(), ["Menu", "Laporan"]), (panels, ["Panel"]), (tabs, ["Tab"])]:
    assert set(keys) == {h["ID"] for h in history if h["Jenis"] in kinds}
visits = defaultdict(set)
for panel, test in events("visits", 1):
    visits[panel].add(test)
back = {panel: (parent, test) for test, panel, parent in events("returns", 0)}
assert set(visits) == panels
actions, scopes, frames = defaultdict(list), defaultdict(list), {}
for test, scope, kind, tag, *_ in events("interaction", 0):
    if kind == "render":
        frames[tag.removesuffix(".png") + ".png"] = (scope, test)
    elif kind != "scroll-to":
        event = (test, scope, kind, tag)
        actions[tag].append(event)
        scopes[scope].append(event)


def describe(event):
    return event[2] + " " + event[3]


rows = []
for h in history:
    kind, key, tag, test = (h[k] for k in ("Jenis", "ID", "Kontrol", "Tes"))
    assert test in ok, (key, test)
    scope, frame_test = frames.get(h["Contoh"], ("", ""))
    frame = h["Contoh"] if frame_test else ""
    route = h["Bagian"]
    limit = "Skenario contoh, belum diuji di ponsel"
    status = "Uji terkait lulus"
    result = "Periksa asersi skenario"
    way = "Kembali atau tutup sesuai induk, belum diukur per aksi"
    act = "Lihat keadaan terkait"
    if kind == "Panel":
        regular = sorted(t for t in visits[key] if not t.endswith(".cloudDependentPanelLayouts"))
        status = "Panel dalam skenario" if regular else "Contoh langsung"
        result = "Panel terlihat sebelum gambar"
        route = " → ".join([next((k for k, dest in doors.items() if dest == key), route), key])
        if test not in visits[key]:
            test = (regular or sorted(visits[key]))[0]
        inputs = sorted(scopes[key], key=lambda e: (e[0].endswith("cloudDependentPanelLayouts"), e[3] in ("close", "-"), e[0] != test))
        act = "Tampilkan panel"
        if inputs:
            act = describe(inputs[0])
            result += ", input terekam"
            test = inputs[0][0]
        if key in back:
            way = "Batal → " + back[key][0] + " (" + back[key][1] + ")"
        elif any(e[3] == "close" for e in inputs):
            way = "Tutup diketuk, tujuan tidak dicatat terpisah"
        if not regular:
            limit = "Panel cadangan, tanpa tautan aktif di direktori"
    else:
        hit = next((e for e in actions[tag] if e[0] == test), None)
        if hit:
            route = hit[1] + " → " + h["Bagian"]
            act = describe(hit)
            status = "Input teruji"
            result = "Input dikirim dan skenario lulus"
        elif frame:
            status = "Gambar terkait"
        if scope:
            result += " · gambar di " + scope
        if key in doors:
            assert hit and test.endswith("cloudDirectoryVisitsEveryFeatureAndReport"), key
            result = "Tujuan diperiksa → " + doors[key]
            way = "Tutup → tab" if doors[key] in panels else "Pilih tab lain"
            if cp46 and doors[key] in panels:
                way = "Kembali → hasil pencarian Menu"
            elif key == "feature-Appearance":
                way += " · Kembali → hasil pencarian (cp44DirectoryReturnsToSettingsPositionAndSearch)"
        elif kind == "Tab":
            way = "Pilih tab lain"
        elif key.startswith("cari-"):
            way = "Kembali → hasil Menu, buku tetap"
        elif kind == "Pengaturan":
            way = "Kembali → indeks pengaturan"
            if key.endswith(("/admin", "/plan-billing")):
                limit = "Peran simulasi"
        elif kind == "Widget":
            result = "Tujuan widget diperiksa → " + (scope or "lihat tes")
            way = "Dasbor, keadaan diatur ulang antarcontoh"
        elif kind == "Pintasan":
            result = "Panel terbuka, buku tetap"
            way = "Kembali → Menu" if key.startswith("jump-") else "Tutup panel"
            limit = "Uji pembukaan, kembali belum diukur per pintasan"
        elif kind == "Panduan":
            way = "Tutup atau kembali, keadaan awal diatur ulang antartugas"
            result = "Tujuan tugas terbuka, buku tetap" + (" · " + scope if scope else "")
            limit = "Uji pembukaan tugas dan ketersediaan"
        if kind == "Rincian":
            limit = "Bukti terkait saja, periksa rincian di CP34"
    if key == "X37" and test.startswith("U0RenderTest.hideBalances"):
        assert (latest[test] / "renders" / h["Contoh"]).is_file()
        frame, frame_test = h["Contoh"], test
        status, act = "Gambar terkait", "Sembunyikan saldo, pindah tab"
        result = "Nominal tidak tampil pada pohon semantik saat disamarkan"
        way = "Buka kembali nominal dari Akun"
    rows.append([kind, key, h["Nama"], route, act, result, way, status, test, frame, frame_test, limit])
assert len(rows) == len({tuple(r[:2]) for r in rows}) == 369
save("inventaris.csv", "Jenis|ID|Nama|Masuk|Aksi|Hasil|Jalan kembali|Status|Tes|Gambar terkait|Tes gambar|Batas", rows)
print(Counter(r[7] for r in rows), "gambar", sum(bool(r[9]) for r in rows))
print("Periksa", [(r[1], r[7]) for r in rows if r[0] not in ("Panel", "Rincian") and r[7] != "Input teruji"])

# Static tag candidates include prefixes used in loops. Keep those separate from
# resolved events. Text fields and shared selectors can be tagged by a helper.
def tags(ref):
    path = "apps/android/app/src/lab/kotlin/id/lajur/lab"
    result = subprocess.run(["git", "grep", "-h", "-E", r'testTag\(|Field\(', ref, "--", path],
                            check=True, stdout=subprocess.PIPE, text=True)
    direct = re.findall(r'testTag\(\s*"([a-zA-Z][\w.-]+)"', result.stdout)
    fields = re.findall(r'Field\(.*?,\s*"([a-z][a-z0-9]+-[a-z0-9_-]+)"', result.stdout)
    return set(direct + fields)


then = {r["ID di kode"] for r in read("kontrol.csv")} - {"", "-"}
current = tags("HEAD" if cp46 else "ac6c143b5")
new = current - tags("cb8f4bb95")
delta = current - tags("ef46d0939" if cp46 else "c9698f670")
checkpoint = "CP46" if cp46 else "CP44"
records = []
for tag in sorted((actions.keys() | new | delta) - {"-"}):
    matches = actions.get(tag, [])
    origin = checkpoint if tag in delta else "Sejak CP34" if tag in new else "ID CP34" if tag in then else "ID saat uji"
    evidence = matches[0][0] if matches else "Tanpa input persis"
    if not matches and tag.endswith("-"):
        sample = next((k for k in actions if k.startswith(tag)), None)
        if sample:
            evidence = "Awalan → " + sample
    if cp46 and tag in {"page-", "filter-options-", "discard-review"}:
        # "page-discard" is an action, not a match for the page host prefix.
        evidence = "Penanda kontainer · tidak menerima klik"
    if tag == "restore-blocked":
        check = "LabRenderTest.cp44PaidOffLoanCannotBeRestoredTwice"
        assert check in ok
        evidence = "Pesan tanpa aksi · " + check
    records.append([tag, origin, len(matches), *[" · ".join(sorted({e[i] for e in matches})) for i in (2, 1)],
                    evidence])
save("aksi.tsv", "ID atau awalan|Asal|Input|Jenis|Konteks|Contoh tes", records)
print("ID input", len(set(actions) - {"-"}), "kandidat baru", len(new), checkpoint, sorted(delta))
print("tanpa input persis", sum(not r[2] for r in records))

# The old catalog uses an ellipsis to mark a prefix. Multiple call sites can
# share a tag and an input is never proof of a write or of a complete flow.
linked = []
for i, old in enumerate(read("kontrol.csv"), 2):
    tag = old["ID di kode"]
    matches = []
    if not tag:
        status = "Periksa manual"
    elif "…" in tag:
        prefix = tag.split("…")[0]
        matches = [e for k, values in actions.items() if prefix and k.startswith(prefix) for e in values]
        status = "Awalan" if matches else "Awalan tanpa input"
    else:
        matches = actions.get(tag, [])
        status = "ID sama" if matches else "ID tanpa input"
    linked.append([i, old["Berkas"], old["Baris"], tag, status,
                   matches[0][3] if matches else "—", matches[0][0] if matches else "—"])
assert len(linked) == 1406
save("kontrol.tsv", "Baris CSV CP34|Berkas CP34|Baris kode CP34|ID CP34|Hasil|Contoh ID|Contoh tes", linked)
print("Kontrol CP34", Counter(r[4] for r in linked))
