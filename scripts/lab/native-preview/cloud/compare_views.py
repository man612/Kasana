"""Compare two synthetic host runs without writing images or changing references."""
import argparse
from collections import Counter
import csv
import filecmp
from pathlib import Path
import sys

from audit import compare, signature

SEQUENCES = ("motion-", "tour-", "wallet-frame-", "slip-frame-")


def review(before, after, include_frames=False):
    def views(folder):
        files = {p.name: p for p in (folder / "renders").glob("*.png")
                 if include_frames or not p.name.startswith(SEQUENCES)}
        if not files:
            raise ValueError(f"No matching renders in {folder}")
        return files

    old, new = views(before), views(after)
    for name in sorted(old.keys() | new.keys()):
        if name not in old:
            yield name, "added", ""
        elif name not in new:
            yield name, "missing", ""
        elif filecmp.cmp(old[name], new[name], shallow=False):
            yield name, "identical", ""
        else:
            try:
                change = compare(signature(old[name]), signature(new[name]))
            except (OSError, ValueError) as error:
                yield name, "inspect", str(error)
                continue
            yield name, "review" if change else "within", change or ""


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    parser.add_argument("--frames", action="store_true", help="also include frame sequences")
    args = parser.parse_args()
    rows = list(review(args.before, args.after, args.frames))
    counts = Counter(row[1] for row in rows)
    out = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
    out.writerow(("render", "status", "difference"))
    out.writerows(rows)
    print(dict(counts), file=sys.stderr)
    if counts["missing"] or counts["inspect"] or counts["review"] or counts["added"]:
        sys.exit(1)
