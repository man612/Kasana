"""Create a reviewable handoff from one full synthetic audit and its PSI index."""
import argparse
from collections import Counter, defaultdict
import csv
from pathlib import Path
import re

from coverage_matrix import table


def write(folder, name, columns, rows):
    with (folder / name).open("w", encoding="utf-8", newline="") as target:
        out = csv.writer(target, delimiter="\t", lineterminator="\n")
        out.writerow(columns.split())
        out.writerows(rows)


def summarize(events):
    # No test values, object identifiers, text, amounts or raw input in the repo.
    cases = defaultdict(Counter)
    samples = defaultdict(set)
    for test, area, kind, tag, role, flags, states, clock, _ in events:
        cases[(area, test)][kind] += 1
        for label, field in (("state", states), ("control", flags), ("role", role)):
            for value in field.split(","):
                if value != "-":
                    cases[(area, test)][label, value] += 1
        if kind == "render" and clock == "manual":
            match = re.fullmatch(r"(motion-[a-zA-Z-]+|privacy-eye)-(\d{3})", tag)
            if match:
                samples[(test, match[1], area)].add(int(match[2]))
    def values(counts, label):
        return ",".join(sorted(k[1] for k in counts if isinstance(k, tuple) and k[0] == label)) or "-"
    interactions = [
        (area, test, *[counts[kind] for kind in ("click", "touch", "scroll-to", "replace", "render")],
         *[values(counts, k) for k in ("role", "control", "state")])
        for (area, test), counts in sorted(cases.items())]
    timings = [(test, name, area, ",".join(map(str, sorted(offsets))))
               for (test, name, area), offsets in sorted(samples.items())]
    return interactions, timings


def snapshot(run, index, out):
    if (run / "review.txt").read_text().strip():
        raise ValueError("Review failed checks and regenerate the audit")
    panels = list(table(run / "panels.tsv"))[1:]
    coverage = list(table(run / "coverage.tsv"))
    components = list(table(index / "components.tsv"))[1:]
    if (len(components) != 61 or len(panels) != 178 or len(coverage) != 183
            or {p[0] for p in panels} != {r[0] for r in coverage[1:] if not r[0].startswith("tab-")}
            or any(r[1] == "missing" for r in coverage[1:])):
        raise ValueError("Expected all Living Ledger families, panels and tabs")
    cases, timings = summarize(list(table(run / "actions.tsv"))[1:])
    if not cases or not timings:
        raise ValueError("Missing interactions or motion samples")
    out.mkdir(exist_ok=True, parents=True)
    write(out, "components.tsv", "family file symbol stories sites caller_files",
          [(*row[:-1], ",".join(sorted({x.rsplit(":", 1)[0] for x in row[-1].split(",") if x})) or "-")
           for row in components])
    write(out, "cases.tsv", "scope test click touch scroll_to replace render roles control_before session", cases)
    write(out, "motion.tsv", "test series scope captured_offsets_ms", timings)
    for source in (index / "composables.tsv", run / "coverage.tsv", run / "panels.tsv", run / "routes.tsv",
                   run / "idle.tsv"):
        (out / source.name).write_bytes(source.read_bytes())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("run", "index", "out"):
        parser.add_argument(key, type=Path)
    options = parser.parse_args()
    snapshot(options.run, options.index, options.out)
