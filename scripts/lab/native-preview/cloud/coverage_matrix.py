"""Join synthetic Compose events with successful JUnit cases, never inferred actions."""
from collections import Counter, defaultdict
from pathlib import Path
import argparse
import csv
import re
import xml.etree.ElementTree as ET


def table(path):
    with path.open(encoding="utf-8", newline="") as file:
        yield from csv.reader(file, delimiter="\t")


def passing_cases(folder):
    successful = set()
    unsuccessful = set()
    for report in sorted((folder / "tests").glob("TEST-*.xml")):
        for case in ET.parse(report).iter("testcase"):
            name = case.get("classname").rsplit(".", 1)[-1] + "." + case.get("name")
            (unsuccessful if len(case) else successful).add(name)
    successful -= unsuccessful
    if not successful:
        raise ValueError("No passing XML")
    return successful


def held_samples(folder):
    held = set()
    for image in (folder / "renders").glob("motion-*-hold-*.png"):
        match = re.fullmatch(r"(motion-.+)-(\d{3})-hold-(\d{3})", image.stem)
        if not match:
            raise ValueError(f"Unexpected retained frame {image.name}")
        first, last = map(int, match.groups()[1:])
        if last <= first or (last-first) % 32:
            raise ValueError(f"Unexpected hold duration {image.name}")
        held.update(f"{match[1]}-{ms:03d}" for ms in range(first, last+1, 32))
    return held


def generate(folder):
    successful = passing_cases(folder)
    held = held_samples(folder)
    scope = {row[1] if row[0] == "panel" else "tab-" + row[1]
             for row in table(folder / "routes.tsv") if row[0] in {"panel", "tab"}}
    observed = defaultdict(set)
    for panel, test in table(folder / "visits.tsv"):
        if test in successful:
            observed[panel].add(test)
    idle = folder / "panel-idle"
    if idle.is_dir():
        with (folder / "idle.tsv").open("w", newline="") as file:
            out = csv.writer(file, delimiter="\t", lineterminator="\n")
            out.writerow(["panel", "passing_test", "capture"])
            for area in sorted(scope):
                if area.startswith("tab-"):
                    continue
                marker = idle / (area + ".tsv")
                test, source = next(table(marker)) if marker.is_file() else ("-", "-")
                if test not in observed[area] or not (idle / (area + ".png")).is_file():
                    test, source = "-", "unobserved"
                out.writerow([area, test, source])
    counts = defaultdict(Counter)
    flags = defaultdict(set)
    phase = defaultdict(set)
    actions = defaultdict(set)
    with (folder / "actions.tsv").open("w", newline="") as file:
        out = csv.writer(file, delimiter="\t", lineterminator="\n")
        out.writerow("test scope event tag_or_frame role control_before session clock clock_ms".split())
        for row in table(folder / "interaction.tsv"):
            test, area, kind, tag, role, control, states, clock, time = row
            if test not in successful:
                continue
            if area not in scope or kind not in {"click", "touch", "scroll-to", "replace", "render"}:
                raise ValueError(f"Unknown interaction scope or event {area}/{kind}")
            if kind == "render" and tag not in held and not (folder / "renders" / (tag + ".png")).is_file():
                raise ValueError(f"Missing Compose capture {tag}")
            out.writerow(row)
            counts[area][kind] += 1
            flags[area].update(states.split(","))
            phase[area].add(clock)
            if kind != "render" and tag != "-":
                actions[area].add(tag)
    with (folder / "coverage.tsv").open("w", newline="") as file:
        out = csv.writer(file, delimiter="\t", lineterminator="\n")
        out.writerow("scope visits click touch scroll_to replace render states clocks distinct_tags".split())
        for area in sorted(scope):
            tests = observed[area]
            visit = ("tab" if area.startswith("tab-") else
                     "scenario" if any(not t.endswith(".cloudDependentPanelLayouts") for t in tests)
                     else "fixture" if tests else "missing")
            out.writerow([area, visit, *[counts[area][kind] for kind in
                         ("click", "touch", "scroll-to", "replace", "render")],
                         ",".join(sorted(flags[area])) or "-", ",".join(sorted(phase[area])) or "-",
                         len(actions[area])])
    print("Recorded scope with input dispatch:",
          sum(any(counts[k][event] for event in ("click", "touch", "replace")) for k in scope),
          "/", len(scope), "(excludes scrolling and rendering)")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    generate(parser.parse_args().folder)
