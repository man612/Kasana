"""Copy selected skills into the project. Never execute downloaded instructions or replace local edits."""

import argparse
import json
import shutil
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
LOCAL = HERE / "skills"
LOCK = json.loads((HERE / "skills.lock.json").read_text(encoding="utf8"))


def copy(source, target):
    if target.exists() or target.is_symlink():
        print("Preserved", target)
        return
    if (
        not (source / "SKILL.md").is_file()
        or source.is_symlink()
        or any(p.is_symlink() for p in source.rglob("*"))
    ):
        raise ValueError(f"Invalid skill tree {source}")
    shutil.copytree(source, target)
    print("Installed", target)


def install(args):
    args.dest.mkdir(parents=True, exist_ok=True)
    for folder in sorted(LOCAL.iterdir()):
        if folder.is_dir():
            copy(folder, args.dest / folder.name)
    requested = list(LOCK) if args.all else args.external
    # Fetch each pinned revision once, using a temporary checkout outside tracked files.
    with tempfile.TemporaryDirectory(dir=args.dest) as tmp:
        for name in requested:
            target = args.dest / name
            meta = LOCK[name]
            root = Path(tmp) / meta["revision"]
            if target.exists():
                print("Preserved", target)
                continue

            def git(*command, root=root):
                return subprocess.check_output(
                    ["git", "-C", str(root), *command], text=True
                ).strip()

            if not root.exists():
                root.mkdir()
                git("init", "-q")
                git(
                    "fetch",
                    "-q",
                    "--depth=1",
                    "https://github.com/" + meta["repo"] + ".git",
                    meta["revision"],
                )
                if git("rev-parse", "FETCH_HEAD") != meta["revision"]:
                    raise ValueError("Wrong revision for " + name)
            git("checkout", "-q", "FETCH_HEAD", "--", meta["path"])
            copy(root / meta["path"], target)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--dest", type=Path, default=HERE.parents[2] / ".agents" / "skills"
    )
    parser.add_argument("--external", nargs="+", choices=sorted(LOCK), default=[])
    parser.add_argument(
        "--all", action="store_true", help="Add all pinned third-party skills"
    )
    install(parser.parse_args())
