"""16 KiB load segment checks for Android 64-bit libraries. Also run zipalign."""
import re
import struct
import sys
from zipfile import ZipFile

PAGE = 16384
MACHINES = {"arm64-v8a": 183, "x86_64": 62, "riscv64": 243}


def verify_elf(data, abi):
    # ELF64 little endian. Read the program headers, not section alignment.
    if len(data) < 64 or data[:7] != b"\x7fELF\x02\x01\x01":
        raise ValueError("expected an Android ELF64 library")
    kind, machine = struct.unpack_from("<HH", data, 16)
    offset, = struct.unpack_from("<Q", data, 32)
    size, count = struct.unpack_from("<HH", data, 54)
    if kind != 3 or machine != MACHINES[abi] or size != 56 or offset < 64 or offset + size * count > len(data):
        raise ValueError("invalid ELF machine or program headers")
    loads = 0
    for pos in range(offset, offset + size * count, size):
        tag, _, start, address, _, length, memory, align = struct.unpack_from("<II6Q", data, pos)
        if tag != 1:
            continue
        if length > memory or start + length > len(data):
            raise ValueError("invalid PT_LOAD range")
        if align < PAGE or align & (align - 1) or (start - address) % align:
            raise ValueError("incompatible PT_LOAD alignment")
        loads += 1
    if not loads:
        raise ValueError("no loadable segments")
    return loads


def check_pages(archive):
    checked = set()
    for entry in archive.infolist():
        name = entry.filename
        match = re.fullmatch(r"lib/([^/]+)/[^/]+[.]so", name)
        if not match or match[1] in {"x86", "armeabi-v7a"}:
            continue
        if match[1] not in MACHINES or name in checked or entry.file_size > 96 * 1024 * 1024:
            raise ValueError("unknown ABI, duplicate or oversized native library")
        verify_elf(archive.read(entry), match[1])
        checked.add(name)
    return len(checked)


if __name__ == "__main__":
    with ZipFile(sys.argv[1]) as apk:
        print(f"elf64_16k_libraries_checked={check_pages(apk)}")
