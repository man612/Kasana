"""Summarize completed panel audits for review. No screenshots, labels or input values."""
import argparse
from collections import Counter, defaultdict
from pathlib import Path
import xml.etree.ElementTree as ET

from coverage_matrix import table


def classify(areas, actions):
    """Only clicks, touches and replacements count. A close is not a reviewed submit."""
    events = defaultdict(set)
    for row in actions:
        area, event, tag = row[1:4]
        if area not in areas:
            raise ValueError(f"Unknown scope {area}")
        if event in {"click", "touch", "replace"}:
            events[area].add(tag)
    return {area: "none" if not events[area] else "close" if events[area] == {"close"} else "other"
            for area in areas}


def read_run(folder):
    source = (folder / "source.txt").read_text().strip()
    cases = [case for path in (folder / "tests").glob("TEST-*.xml")
             for case in ET.parse(path).iter("testcase")]
    bad = [case.get("name") for case in cases if len(case)]
    if bad:
        raise ValueError(f"{source} failed/skipped={len(bad)} {', '.join(bad[:5])}")
    if not cases or (folder / "review.txt").read_text().strip():
        raise ValueError(f"Check XML and review.txt in {folder}")
    panels = list(table(folder / "panels.tsv"))[1:]
    coverage = list(table(folder / "coverage.tsv"))[1:]
    areas = {row[0] for row in coverage}
    expected = {key if kind == "panel" else "tab-" + key
                for kind, key, *_ in table(folder / "routes.tsv") if kind in {"panel", "tab"}}
    if (not panels or areas != expected or len(areas) != len(coverage)
            or {row[0] for row in panels} != {area for area in areas if not area.startswith("tab-")}
            or any(row[1] == "missing" for row in panels + coverage)):
        raise ValueError("Expected a complete --panels audit")
    actions = table(folder / "actions.tsv")
    if next(actions, [])[:4] != ["test", "scope", "event", "tag_or_frame"]:
        raise ValueError("Unexpected actions.tsv header")
    return source, len(cases), classify(areas, actions)


def brief(folder, before=None):
    source, count, current = read_run(folder)
    totals = Counter(current.values())
    print(f"{source} tests={count} areas={len(current)} "
          f"other-input={totals['other']} close-only={totals['close']} no-input={totals['none']}")
    if before:
        old_source, _, old = read_run(before)
        print(f"Compared with {old_source}")
        for area in sorted(old.keys() | current.keys()):
            if old.get(area) != current.get(area):
                print(f"{area}: {old.get(area, 'absent')} -> {current.get(area, 'absent')}")
    else:
        for state in ("close", "none"):
            if totals[state]:
                print(state, " ".join(sorted(k for k, v in current.items() if v == state)))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    parser.add_argument("--before", type=Path)
    options = parser.parse_args()
    try:
        brief(options.run, options.before)
    except (OSError, ValueError, ET.ParseError) as error:
        parser.error(str(error))
