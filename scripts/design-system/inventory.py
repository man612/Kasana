"""Rebuild the source index after a Kotlin compile. No credentials, network or device."""
import argparse
import collections
import csv
import os
from pathlib import Path
import re
import subprocess
import check

ROOT = check.ROOT
HERE = Path(__file__).resolve().parent
VARIANTS = {
    "ChoiceSegments": "ds.motion-select", "ChoiceMotion": "ds.motion-select",
    "JournalSegments": "ds.motion-select", "ChoiceCheck": "ds.motion-checkbox",
    "motionOption": "radio-or-check", "motionToggle": "switch",
    "Action": "ds.intent-action", "CountAction": "ds.intent-action",
    "BareAction": "ds.motion-click", "CatalogRow": "catalog-row",
    "FormWithPinnedAction": "pinned-form", "ScrollableFormWithPinnedAction": "pinned-form",
    "LedgerTextInput": "input", "MultilineField": "input", "Field": "input",
    "TextEntry": "input", "SmallToggle": "switch", "CardInspector": "secure-dialog",
    "SheetGlassBand": "ds.sheet-face", "ReceiptPages": "receipt", "SlipFoot": "receipt",
    "receiptPaper": "receipt", "AccountPortfolio": "sleeve", "SectionTabs": "ds.motion-select",
    "ChoiceGroup": "options", "AccountTwoChoice": "ds.motion-select",
    "ImportSelection": "ds.motion-select", "VehicleTabs": "ds.motion-select",
    "ComparisonGap": "ds.motion-select", "Workspace": "local", "ServerCashPanel": "connected",
}


def compiler():
    lib = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / "caches/modules-2/files-2.1"
    catalog = (ROOT / "apps/android/gradle/libs.versions.toml").read_text()
    version = re.search(r'^kotlin = "([^"]+)"', catalog, re.M)[1]
    paths = []
    for name, v in (("kotlin-compiler-embeddable", version), ("kotlin-stdlib", version),
                    ("kotlinx-coroutines-core-jvm", "1.8.0")):
        group = "org.jetbrains.kotlinx" if name.startswith("kotlinx") else "org.jetbrains.kotlin"
        jar = next((lib / group / name / v).glob(f"*/{name}-{v}.jar"), None)
        if jar is None:
            raise SystemExit(f"Missing {name} {v}. Compile Android first and use the same GRADLE_USER_HOME.")
        paths.append(str(jar))
    return os.pathsep.join(paths)


def write(folder, name, header, rows):
    with (folder / name).open("w", newline="", encoding="utf-8") as file:
        table = csv.writer(file, delimiter="\t", lineterminator="\n")
        table.writerow(header.split())
        table.writerows(rows)


def index(folder):
    folder.mkdir(parents=True, exist_ok=True)
    sources = sorted(check.SRC.rglob("*.kt")) + [check.SHARED]
    result = subprocess.run(["java", "-Xmx1g", "-cp", compiler(), str(HERE / "LedgerCalls.java"),
                             *[str(p.relative_to(ROOT)) for p in sources]], cwd=ROOT,
                            capture_output=True, text=True)
    if result.returncode:
        raise SystemExit(result.stderr)
    symbols = {v: k for k, v in check.read_lock()["families"].items()}
    ids = VARIANTS | symbols
    families = collections.defaultdict(list)
    calls, destinations, composables = [], [], []
    for row in result.stdout.splitlines():
        path, line, kind, name, owner, detail = row.split("\t")
        file = path.split("/id/lajur/")[-1]
        site = f"{file}:{line}"
        if kind == "compose":
            composables.append((site, owner, name))
        elif kind in ("Panel", "Tab", "FeatureRoute", "ReportKind"):
            destinations.append((kind, name, site, owner))
        elif kind == "LajurSpacing":
            families["ds.lajur-spacing"].append(site)
        elif kind == "call" and (name in ids or name == "testTag"):
            role = ids.get(name, "test-tag")
            calls.append((role, name, site, owner, detail))
            families[role].append(site)
    rows = check.REGISTRY_ROW.findall((check.DOC / "components.md").read_text())
    write(folder, "components.tsv", "family declaration symbol stories sites callers",
          ((k, path+".kt", symbol, suffix, len(families[k]), ",".join(families[k]))
           for k, path, symbol, _, _, _, suffix in rows))
    write(folder, "calls.tsv", "family_or_variant symbol site owner selector", calls)
    write(folder, "routes-source.tsv", "route_type key site owner", sorted(destinations))
    write(folder, "composables.tsv", "site enclosing symbol", composables)
    print(f"{len(sources)} sources, {len(rows)} families, {len(composables)} composables, "
          f"{len(calls)} calls and tags, {len(destinations)} route references")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    index(parser.parse_args().folder)
