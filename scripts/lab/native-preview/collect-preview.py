"""Package actual Compose test screenshots; never retain an Android installer."""
import hashlib
import html
import json
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
import sys
import xml.etree.ElementTree as ET
import zlib


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def test_counts(directory, scope):
    counts = dict(tests=0, failures=0, errors=0, skipped=0)
    names = []
    for report in sorted(directory.glob("TEST-*.xml")):
        suite = ET.parse(report).getroot()
        if suite.tag != "testsuite":
            raise SystemExit(f"{scope}: expected JUnit testsuite")
        for key in counts:
            counts[key] += int(suite.get(key, 0))
        names.extend(case.get("name") for case in suite.findall("testcase") if case.get("name"))
    if counts["failures"] or counts["errors"] or counts["tests"] <= counts["skipped"]:
        raise SystemExit(f"{scope}: missing passing tests or failed assertions: {counts}")
    return {**counts, "cases": names}


def dimensions(data):
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not PNG")
    offset, size, saw_data = 8, None, False
    while offset + 12 <= len(data):
        length = struct.unpack_from(">I", data, offset)[0]
        end = offset + 12 + length
        if end > len(data):
            break
        chunk = data[offset + 4 : end - 4]
        kind, payload = chunk[:4], chunk[4:]
        if zlib.crc32(chunk) != struct.unpack_from(">I", data, end - 4)[0]:
            raise ValueError("bad PNG CRC")
        if offset == 8:
            if kind != b"IHDR" or length != 13:
                raise ValueError("missing PNG header")
            size = struct.unpack_from(">II", payload)
        if kind == b"IDAT" and length:
            saw_data = True
        if kind == b"IEND" and not length and end == len(data) and size and saw_data:
            return size
        offset = end
    raise ValueError("truncated PNG")


def main():
    out = Path(sys.argv[1])
    if out.exists():
        raise SystemExit("preview output already exists")
    source = git("rev-parse", "HEAD")
    if source != os.environ["LAJUR_ANDROID_EXPECTED_SHA"]:
        raise SystemExit("tested revision did not match CI source")
    android = Path("apps/android")
    if any(p.suffix.lower() in {".apk", ".apks", ".aab"} for p in android.rglob("*") if p.is_file()):
        raise SystemExit("installer found in host-only preview checkout")
    counts = {
        "app": test_counts(android / "app/build/test-results/testLabDebugUnitTest", "app"),
        "shared": test_counts(android / "shared/build/test-results/testAndroidHostTest", "shared"),
    }
    required = {
        filename for filename in Path("scripts/lab/native-preview/required-pngs.txt").read_text().splitlines()
        if filename and not filename.startswith("#")
    }
    if len(required) < 7:
        raise SystemExit("required preview matrix is too small")
    records, figures, digests = [], [], set()
    for file in sorted((android / "app/build/previews").glob("*.png")):
        if file.is_symlink() or not re.fullmatch(r"[A-Za-z0-9_-]+[.]png", file.name):
            raise SystemExit("invalid screenshot source")
        data = file.read_bytes()
        if not 1024 <= len(data) <= 8_000_000:
            raise SystemExit(f"unexpected size: {file.name}")
        width, height = dimensions(data)
        if file.name == "dashboard-dark-id-320.png" and width != 320:
            raise SystemExit(f"narrow Android preview width must be 320 px, got {width}")
        if min(width, height) < 64:
            raise SystemExit(f"unexpected dimensions: {file.name}")
        digest = hashlib.sha256(data).hexdigest()
        if file.name in required and digest in digests:
            raise SystemExit(f"duplicate required screenshot pixels: {file.name}")
        if file.name in required:
            digests.add(digest)
        records.append((file, {"file": f"png/{file.name}", "scenario": file.stem, "width_px": width,
                               "height_px": height, "bytes": len(data), "sha256": digest}))
    missing = required - {file.name for file, _ in records}
    if missing:
        raise SystemExit(f"missing required screenshots: {sorted(missing)}")
    # A motion endpoint can be identical to the settled screen captured by
    # another test. Keep every scenario and hash. Share the physical PNG only
    # for byte-identical optional frames, never omit a required or static file.
    stored = {}
    by_digest = {}
    for file, row in sorted(records, key=lambda item: item[0].name.startswith("motion-")):
        prior = by_digest.get(row["sha256"])
        if (prior and file.name.startswith("motion-") and file.name not in required
                and prior.read_bytes() == file.read_bytes()):
            row["file"] = f"png/{prior.name}"
        else:
            by_digest[row["sha256"]] = file
            stored[file] = row["bytes"]
    if sum(stored.values()) > 32_000_000:
        raise SystemExit("preview archive exceeds the allowed budget")
    (out / "png").mkdir(parents=True)
    for file in stored:
        shutil.copyfile(file, out / "png" / file.name)
    for file, row in records:
        figures.append(f'<figure><img src="{row["file"]}" alt="{file.stem}"><figcaption>{file.stem} · '
                       f'{row["width_px"]} × {row["height_px"]} px</figcaption></figure>')
    manifest = {"source_sha": source, "tree_sha": git("rev-parse", "HEAD^{tree}"),
                "run_id": os.environ.get("GITHUB_RUN_ID"), "run_attempt": os.environ.get("GITHUB_RUN_ATTEMPT"),
                "renderer": "Android Compose activity on Robolectric host", "dataset": "synthetic",
                "physical": "NOT_RUN", "installer": "NOT_BUILT", "tests": counts,
                "screenshots": [row for _, row in records]}
    (out / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    (out / "index.html").write_text(
        '<!doctype html><html lang="id"><meta charset="utf-8"><meta name="viewport" content="width=device-width">'
        '<title>Lajur. Preview Compose</title><style>body{font:1rem system-ui;padding:1rem}'
        'main{display:grid;gap:1rem;grid-template-columns:repeat(auto-fit,minmax(min(100%,14rem),1fr))}'
        'figure{margin:0}img{width:100%;height:auto}</style><h1>Lajur. Preview Compose</h1>'
        '<p>Tangkapan UI Android Compose dari pengujian host dengan data fiktif. Bukan pengujian HP atau APK.</p>'
        f'<p>Sumber: <code>{html.escape(source)}</code></p><main>' + "".join(figures) + '</main></html>\n',
        encoding="utf-8",
    )
    hashes = "".join(f"{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.relative_to(out)}\n"
                     for p in sorted(out.rglob("*")) if p.is_file())
    (out / "sha256sums.txt").write_text(hashes, encoding="utf-8")
    print(f"actual_compose_png_count={len(stored)} scenarios={len(records)} source={source} installer=NOT_BUILT")


if __name__ == "__main__":
    main()
