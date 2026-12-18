import io
import runpy
import struct
import unittest
from pathlib import Path
from zipfile import ZipFile

checks = runpy.run_path(str(Path(__file__).with_name("check-native-pages.py")))


def fixture(align=16384, address=0, length=64, last_tag=1):
    data = bytearray(176)
    data[:7] = b"\x7fELF\x02\x01\x01"
    struct.pack_into("<HH", data, 16, 3, 183)
    struct.pack_into("<Q", data, 32, 64)
    struct.pack_into("<HH", data, 54, 56, 2)
    struct.pack_into("<II6Q", data, 64, 1, 4, 0, 0, 0, 64, 64, 16384)
    struct.pack_into("<II6Q", data, 120, last_tag, 4, 0, address, 0, length, length, align)
    return data


class TestPages(unittest.TestCase):
    def test_every_segment(self):
        check = checks["verify_elf"]
        self.assertEqual(check(fixture(), "arm64-v8a"), 2)
        self.assertEqual(check(fixture(65536), "arm64-v8a"), 2)
        self.assertEqual(check(fixture(1, last_tag=4), "arm64-v8a"), 1)
        for data in (fixture(4096), fixture(24576), fixture(address=4096), fixture(length=190),
                     fixture()[:170], b"", bytes(176)):
            with self.assertRaises(ValueError):
                check(data, "arm64-v8a")

    def test_machine_mismatch_in_second_library(self):
        with ZipFile(io.BytesIO(), "w") as archive:
            archive.writestr("lib/arm64-v8a/liba.so", fixture())
            self.assertEqual(checks["check_pages"](archive), 1)
            archive.writestr("lib/x86_64/libb.so", fixture())
            with self.assertRaises(ValueError):
                checks["check_pages"](archive)


if __name__ == "__main__":
    unittest.main()
