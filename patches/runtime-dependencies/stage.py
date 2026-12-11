"""Stage six reproducible npm inputs from pinned, public registry archives; no network."""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile

DEV = "patches/dev-jest-packages"
RUNTIME = "packages/backend/vendor-public"
NAMES = {
    DEV: {
        "jest-config-30.5.0.tgz",
        "jest-reporters-30.5.0.tgz",
        "jest-runtime-30.5.0.tgz",
        "test-exclude-7.0.2.tgz",
    },
    RUNTIME: {
        "exceljs-4.4.0-lajur.public.6.tgz",
        "sequelize-typescript-2.1.6+lajur.public.1.tgz",
    },
}


def sri(path):
    return "sha512-" + base64.b64encode(hashlib.sha512(path.read_bytes()).digest()).decode("ascii")


def stage(root, public_inputs):
    lock = json.loads((root / "package-lock.json").read_bytes())
    entries = [pkg for pkg in lock["packages"].values()
               if pkg.get("resolved", "").startswith("file:")]
    approved = {f"{rel}/{name}" for rel, names in NAMES.items() for name in names}
    integrity = {pkg["resolved"][5:]: pkg["integrity"] for pkg in entries}
    if len(entries) != len(approved) or integrity.keys() != approved:
        raise ValueError("Local npm inputs differ from the approved six-file contract")
    for rel in NAMES:
        target = root / rel
        if target.resolve() != target:
            raise ValueError(f"Linked staging path: {rel}")
        if target.exists() and not target.is_dir():
            raise ValueError(f"Not a staging directory: {rel}")
        if target.exists() and {file.name for file in target.iterdir()} - NAMES[rel]:
            raise ValueError(f"Unexpected files in staging directory: {rel}")

    with tempfile.TemporaryDirectory(dir=root) as temp:
        scratch = Path(temp)
        dev_out, runtime_out = scratch / "dev", scratch / "runtime"
        runtime_out.mkdir()
        subprocess.run(["node", str(root / "patches/dev-jest/rebuild.mjs"),
                        str(public_inputs), str(dev_out)], check=True)
        subprocess.run([sys.executable, "-B", str(Path(__file__).with_name("rebuild.py")),
                        str(public_inputs), str(runtime_out), "--native-reader"], check=True)
        for rel, output in ((DEV, dev_out), (RUNTIME, runtime_out)):
            if {file.name for file in output.iterdir()} != NAMES[rel]:
                raise ValueError(f"Unexpected rebuilt files for {rel}")
            for filename in NAMES[rel]:
                value = integrity[f"{rel}/{filename}"]
                rebuilt, target = output / filename, root / rel / filename
                if rebuilt.is_symlink() or not rebuilt.is_file() or sri(rebuilt) != value:
                    raise ValueError(f"Rebuilt input differs from lock SRI: {filename}")
                if target.is_symlink() or (target.exists() and (not target.is_file() or sri(target) != value)):
                    raise ValueError(f"Existing staged input differs: {filename}")
        for rel, output in ((DEV, dev_out), (RUNTIME, runtime_out)):
            destination = root / rel
            destination.mkdir(parents=True, exist_ok=True)
            for filename in NAMES[rel]:
                dest = destination / filename
                if not dest.exists():
                    os.link(output / filename, dest)
    return len(approved)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("public_inputs", type=Path)
    parser.add_argument("--root", type=Path, default=Path.cwd())
    args = parser.parse_args()
    print(f"Verified and staged {stage(args.root.resolve(), args.public_inputs.resolve())} public-origin inputs.")
