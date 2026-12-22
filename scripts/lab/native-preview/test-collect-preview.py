"""FAST tests of synthetic collector fixtures; never UI acceptance evidence."""
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import random
import shutil
import struct
import sys
import tempfile
import unittest
from unittest import mock
import zipfile
import zlib

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
spec = importlib.util.spec_from_file_location("collector", HERE / "collect-preview.py")
collector = importlib.util.module_from_spec(spec)
spec.loader.exec_module(collector)
sys.path.insert(0, str(ROOT / "apps/android/tools/roadmap"))
import check

SOURCE = "1" * 40
TREE = "2" * 40
RUN = "123"
REQUIRED = (HERE / "required-pngs.txt").read_text()
SCENES = sorted(set(REQUIRED.splitlines()) | {
    "server-cash-home-id-390.png", "server-cash-journal-id-390.png",
    "server-cash-trash-id-390.png", "server-payee-tags-id-390.png",
})


def chunk(kind, payload):
    data = kind + payload
    return struct.pack(">I", len(payload)) + data + struct.pack(">I", zlib.crc32(data))


def png(width, height, seed):
    # Lossless high-entropy pixels prevent the over-budget test passing by compression.
    rng = random.Random(seed)
    raw = b"".join(b"\0" + rng.randbytes(width * 3) for _ in range(height))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 1)) + chunk(b"IEND", b""))


class CollectorBudgetTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.fixture = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.fixture.cleanup)
        cls.images = Path(cls.fixture.name)
        for i in range(10):
            (cls.images / f"large-{i}.png").write_bytes(png(1200, 1400, i))

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.previews = self.root / "apps/android/app/build/previews"
        self.previews.mkdir(parents=True)
        self.out = self.root / "output"
        requirements = self.root / "scripts/lab/native-preview/required-pngs.txt"
        requirements.parent.mkdir(parents=True)
        requirements.write_text(REQUIRED)
        for i, name in enumerate(SCENES):
            width = 320 if name == "dashboard-dark-id-320.png" else 64
            (self.previews / name).write_bytes(png(width, 64, 100 + i))
        for module, task, case in (
            ("app", "testLabDebugUnitTest", "authenticatedCatalogRoundTrip"),
            ("shared", "testAndroidHostTest", "sampleShared"),
        ):
            report = self.root / f"apps/android/{module}/build/test-results/{task}/TEST-fixture.xml"
            report.parent.mkdir(parents=True)
            report.write_text(f'<testsuite tests="1" failures="0" errors="0" skipped="0"><testcase name="{case}"/></testsuite>')

    def collect(self):
        before = Path.cwd()
        try:
            os.chdir(self.root)
            with mock.patch.object(collector, "git", side_effect=lambda *a: TREE if a[-1] == "HEAD^{tree}" else SOURCE), \
                 mock.patch.dict(os.environ, {"LAJUR_ANDROID_EXPECTED_SHA": SOURCE, "GITHUB_RUN_ID": RUN}), \
                 mock.patch.object(sys, "argv", ["collector", str(self.out)]):
                collector.main()
        finally:
            os.chdir(before)

    def add_large(self, n):
        for f in sorted(self.images.glob("*.png"))[:n]:
            shutil.copyfile(f, self.previews / f.name)
        return sum(f.stat().st_size for f in self.previews.glob("*.png"))

    def verify(self):
        archive = self.root / "receipt.zip"
        with zipfile.ZipFile(archive, "w") as z:
            for f in self.out.rglob("*"):
                if f.is_file():
                    z.write(f, f.relative_to(self.out))
        check.verify_zip(archive, SOURCE, [], tree=TREE, run_id=RUN)
        manifest = json.loads((self.out / "manifest.json").read_text())
        self.assertEqual({f.stem for f in self.previews.glob("*.png")},
                         {row["scenario"] for row in manifest["screenshots"]})
        for file in self.previews.glob("*.png"):
            self.assertEqual(hashlib.sha256(file.read_bytes()).digest(),
                             hashlib.sha256((self.out / "png" / file.name).read_bytes()).digest())
        return archive

    def test_below_previous_limit(self):
        total = self.add_large(6)
        self.assertLess(total, 32_000_000)
        self.collect()
        self.verify()

    def test_between_previous_and_authorized_limit(self):
        total = self.add_large(8)
        self.assertTrue(32_000_000 < total < 48_000_000)
        # No need to repack an archive that is within the owner-approved budget.
        with mock.patch.object(collector, "compact_png", side_effect=AssertionError("unneeded repack")):
            self.collect()
        archive = self.verify()
        for kwargs in ({"tree": "3" * 40, "run_id": RUN}, {"tree": TREE, "run_id": "999"}):
            with self.assertRaises(ValueError):
                check.verify_zip(archive, SOURCE, [], **kwargs)

    def test_above_authorized_limit(self):
        self.assertGreater(self.add_large(10), 48_000_000)
        with self.assertRaisesRegex(SystemExit, "preview archive exceeds the allowed budget"):
            self.collect()
        self.assertFalse(self.out.exists())

    def test_crc_corruption_rejected(self):
        file = self.previews / SCENES[0]
        data = bytearray(file.read_bytes())
        data[-1] ^= 1
        file.write_bytes(data)
        with self.assertRaisesRegex(ValueError, "bad PNG CRC"):
            self.collect()

    def test_missing_required_scene_rejected(self):
        (self.previews / REQUIRED.splitlines()[0]).unlink()
        with self.assertRaisesRegex(SystemExit, "missing required screenshots"):
            self.collect()

    def test_tampered_receipt_rejected(self):
        self.collect()
        # Change bytes after the collector has issued content hashes.
        image = self.out / "png" / SCENES[0]
        image.write_bytes(image.read_bytes() + b"tampered")
        with self.assertRaisesRegex(ValueError, SCENES[0]):
            self.verify()

    def test_individual_png_limit_unchanged(self):
        (self.previews / "too-large.png").write_bytes(b"x" * 8_000_001)
        with self.assertRaisesRegex(SystemExit, "unexpected size"):
            self.collect()

    def test_decompression_safety_limit_unchanged(self):
        self.assertEqual(collector.MAX_DECOMPRESSED_STREAM_BYTES, 32_000_000)
        data = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 4000, 3000, 8, 2, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(bytes(36_003_000), 1)) + chunk(b"IEND", b""))
        # Oversized streams are not decompressed/recompressed past the prior cap.
        lib = mock.Mock()
        self.assertEqual(data, collector.compact_png(data, lib, None))
        lib.libdeflate_zlib_compress.assert_not_called()


if __name__ == "__main__":
    unittest.main()
