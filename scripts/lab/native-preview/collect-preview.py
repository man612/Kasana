"""Package actual Compose test screenshots; never retain an Android installer."""
import ctypes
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


# Owner-approved aggregate budget for synthetic PNG evidence, not a per-stream limit.
AGGREGATE_PNG_BUDGET_BYTES = 48_000_000
MAX_DECOMPRESSED_STREAM_BYTES = 32_000_000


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


def compact_png(data, lib, encoder):
    """Repack only a single IDAT from the host encoder. Never change scanlines."""
    offset = 8
    while data[offset + 4:offset + 8] != b"IDAT":
        offset += struct.unpack_from(">I", data, offset)[0] + 12
    length = struct.unpack_from(">I", data, offset)[0]
    end = offset + 12 + length
    if data[end + 4:end + 8] != b"IEND" or not length:
        return data
    stream = zlib.decompressobj()
    original = stream.decompress(data[offset + 8:end - 4], MAX_DECOMPRESSED_STREAM_BYTES)
    if not stream.eof or stream.unused_data:
        return data
    out = ctypes.create_string_buffer(length)
    size = lib.libdeflate_zlib_compress(encoder, original, len(original), out, length)
    if not 0 < size < length:
        return data
    chunk = b"IDAT" + out.raw[:size]
    if zlib.decompress(chunk[4:]) != original:
        raise ValueError("changed PNG scanlines")
    result = data[:offset] + struct.pack(">I", size) + chunk + struct.pack(">I", zlib.crc32(chunk)) + data[end:]
    if dimensions(result) != dimensions(data):
        raise ValueError("changed PNG dimensions")
    return result if len(result) >= 1024 else data


def pack_to_budget(stored, records, budget):
    # Ubuntu runner system library only. No downloads or changes to the test
    # output. Keep every logical scene and bind aliases to the same packed bytes.
    total = sum(stored.values())
    packed = {}
    if total <= budget:
        return packed
    expected = {Path(row["file"]).name: row["sha256"] for _, row in records}
    lib = ctypes.CDLL("libdeflate.so.0")
    ptr, size = ctypes.c_void_p, ctypes.c_size_t
    lib.libdeflate_alloc_compressor.argtypes = [ctypes.c_int]
    lib.libdeflate_alloc_compressor.restype = ptr
    lib.libdeflate_zlib_compress.argtypes = [ptr, ptr, size, ptr, size]
    lib.libdeflate_zlib_compress.restype = size
    lib.libdeflate_free_compressor.argtypes = [ptr]
    lib.libdeflate_free_compressor.restype = None
    encoder = lib.libdeflate_alloc_compressor(12)
    if not encoder:
        raise MemoryError("unable to allocate preview compressor")
    try:
        for file in sorted(stored, key=stored.get, reverse=True):
            original = file.read_bytes()
            if hashlib.sha256(original).hexdigest() != expected[file.name]:
                raise ValueError("preview source changed during collection")
            candidate = compact_png(original, lib, encoder)
            if len(candidate) >= len(original):
                continue
            packed[file.name] = candidate
            stored[file] = len(candidate)
            if sum(stored.values()) <= budget:
                break
    finally:
        lib.libdeflate_free_compressor(encoder)
    for _, row in records:
        candidate = packed.get(Path(row["file"]).name)
        if candidate is not None:
            row["source_png_sha256"] = row["sha256"]
            row["sha256"] = hashlib.sha256(candidate).hexdigest()
            row["bytes"] = len(candidate)
    print(f"lossless_preview_bytes={total}->{sum(stored.values())} repacked={len(packed)}")
    return packed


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
    packed = pack_to_budget(stored, records, AGGREGATE_PNG_BUDGET_BYTES)
    if sum(stored.values()) > AGGREGATE_PNG_BUDGET_BYTES:
        raise SystemExit("preview archive exceeds the allowed budget")
    (out / "png").mkdir(parents=True)
    for file in stored:
        dest = out / "png" / file.name
        if file.name in packed:
            dest.write_bytes(packed[file.name])
        else:
            shutil.copyfile(file, dest)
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
