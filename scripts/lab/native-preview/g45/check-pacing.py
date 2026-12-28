"""Offline checks and comparable Moto G45 Profile CSV regression signals."""
import argparse
import csv
import hashlib
import io
import math
from pathlib import Path
import re
import runpy
import sys

ROOT = Path(__file__).resolve().parents[4]
DATA = ROOT / "docs/lab/native/preview/performance/g45/pacing"
DESIGN = runpy.run_path(str(ROOT / "scripts/design-system/check.py"))
BASE = {
    "menu": ("profile-g45-menu-C.csv", "e4590a336e48d6846b5b2abc1d065e2688c6f5bc74094698b74c33446d4b30f8"),
    "taps": ("profile-g45-taps.csv", "cb58b2558ed3a56600ada6899ad0ce24624be954d436ab9f0968c0ba4d9a793d"),
}
FIELDS = runpy.run_path(str(Path(__file__).resolve().parents[1] / "measure-g45.py"))["FIELDS"]


def require(ok, message):
    if not ok:
        raise ValueError(message)


def read_csv(path, kind, digest=None):
    raw = path.read_text(encoding="utf-8-sig")
    if digest:
        require(hashlib.sha256(raw.encode()).hexdigest() == digest, f"{path.name}: baseline changed")
    reader = csv.DictReader(io.StringIO(raw))
    require(reader.fieldnames == FIELDS + (["tab", "panel"] if kind == "menu" else []),
            f"{path.name}: wrong schema for {kind}")
    result = {}
    for row in reader:
        key = row["scenario"]
        require(key and key not in result and None not in row and None not in row.values(),
                f"{path.name}:{reader.line_num}: incomplete or duplicate {key}")
        for field in FIELDS[1:]:
            if field.endswith("_ms"):
                value = float(row[field])
                require(math.isfinite(value) and value >= 0, f"{key}: invalid {field}")
            else:
                value = int(row[field])
                require(value >= 0, f"{key}: negative {field}")
            row[field] = value
        require(0 < row["intervals"] < row["frames"] and row["intervals_120"] <= row["intervals"]
                and max(row[k] for k in ("late", "over50", "vsync120")) <= row["frames"],
                f"{key}: inconsistent counts or no intervals")
        result[key] = row
    require(result, f"{path.name}: no data")
    return result


def source_checks(sources, baseline):
    # Small, reviewable tripwires. Timing still needs a device.
    clean = {name: DESIGN["clean"](body) for name, body in sources.items()}
    checks = {
        "MainActivity": ("PreferFastFrames(!reduced)", "sharedBackdrop=true", "rememberWalletTextures("),
        "FramePreference": ("LifecycleResumeEffect(", "isPowerSaveMode", "onPauseOrDispose"),
        "DirectoryPanel": ("if(searching)remember(book){book.directoryIndex()}", "if(pair.size==1)"),
        "CardArtwork": ("walletTexture(resource)",),
        "GlassMaterial": ("CompositingStrategy.Offscreen",),
    }
    for name, tokens in checks.items():
        code = re.sub(r"\s+", "", clean.get(name, ""))
        for token in tokens:
            require(token in code, f"{name}: review pacing behavior for {token}")
    # The dock owns its press stream. The scrim closes an existing sheet.
    # All other direct Compose actions need explicit review for press,
    # release, cancellation, semantics and reduced motion.
    direct = re.compile(r"\.\s*(clickable|selectable|toggleable|combinedClickable|triStateToggleable)\s*[(\{]")
    for name, body in clean.items():
        actions = direct.findall(body)
        if name == "Dock" and "selectable" in actions:
            actions.remove("selectable")
        if name == "Overlay" and "clickable" in actions:
            actions.remove("clickable")
        require(not actions, f"{name}: review direct input {actions} for motion and accessibility")
    # Match enum entries by constructor, including values split across lines.
    nav = clean["Navigation"]
    active = set()
    for enum, prefix in (("FeatureRoute", "feature"), ("ReportKind", "report")):
        match = re.search(r"enum\s+class\s+" + enum + r"\b[^{]*\{([^}]*)}", nav)
        require(match, f"Cannot inspect {enum}")
        names = set(re.findall(r"(?:^|,)\s*(\w+)\s*\(", match[1]))
        if prefix == "feature":
            names -= {"Ai", "Administration", "Connected"}  # hidden in free beta
        active.update(f"{prefix}-{name}" for name in names)
    recorded = {key for key in baseline if key.startswith(("feature-", "report-"))}
    require(recorded <= active, f"Missing routes, review coverage: {sorted(recorded-active)}")
    return active - recorded


def group(kind, key):
    if kind == "menu":
        return key.split("-")[0]
    part = key.split("-")[1]
    return ("first" if part == "0" else "repeat") if part.isdigit() else "scroll"


def rates(rows):
    def total(field):
        return sum(row[field] for row in rows)
    return (100 * total("intervals_120") / total("intervals"),
            100 * total("late") / total("frames"),
            100 * total("over50") / total("frames"))


def compare(kind, ref, data, added=()):
    expected = set(ref) | set(added) | {"close-" + key for key in added}
    require(expected == data.keys(), f"{kind}: missing {sorted(expected-data.keys())}, "
            f"unexpected {sorted(data.keys()-expected)}")
    require([k for k in data if k in ref] == list(ref), f"{kind}: scenario order changed")
    issues = []
    for key, old in ref.items():
        new = data[key]
        if kind == "menu":
            require((new["tab"], new["panel"]) == (old["tab"], old["panel"]), f"{key}: wrong destination")
        before, after = rates([old]), rates([new])
        if (before[0]-after[0] >= 15 or after[1]-before[1] >= 10 or after[2]-before[2] >= 10
                or new["ui_max_ms"]-old["ui_max_ms"] >= 25
                or new["intervals"] < 0.7 * old["intervals"]):
            issues.append(f"{key}: inspect cadence, deadlines, long frames, UI peak and coverage")
    for label in sorted({group(kind, k) for k in ref}):
        keys = [k for k in ref if group(kind, k) == label]
        before, after = [rates([table[k] for k in keys]) for table in (ref, data)]
        print(f"{kind}/{label}: near 120 {after[0]:.1f}%, late {after[1]:.1f}%, >50ms {after[2]:.1f}%")
        if before[0]-after[0] >= 3 or after[1]-before[1] >= 2 or after[2]-before[2] >= 2:
            issues.append(f"{kind}/{label}: regression against {BASE[kind][0]}")
    for key in sorted(added):
        require(data["close-"+key]["panel"] == "null" and data["close-"+key]["tab"] == "Dashboard",
                f"{key}: missing return to Dashboard")
        print(f"New route {key}: inspect first measurement and return separately")
        for action in (key, "close-"+key):
            if rates([data[action]])[1] > 1:
                issues.append(f"{action}: new route exceeds 1% late frames")
    return issues


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for kind in BASE:
        parser.add_argument("--" + kind, type=Path, action="append", default=[])
    args = parser.parse_args()
    refs = {k: read_csv(DATA / name, k, digest) for k, (name, digest) in BASE.items()}
    added = source_checks(DESIGN["load_sources"](), refs["menu"])
    print("G45 references OK. New routes requiring evidence:", sorted(added))
    if added:
        print("::warning::New beta menu entries need a Profile capture covering open and return.")
    issues = []
    checked = 0
    for kind in BASE:
        for path in getattr(args, kind) + sorted((DATA / "candidates").glob(f"*-{kind}.csv")):
            print(path.name)
            checked += 1
            issues.extend(compare(kind, refs[kind], read_csv(path, kind), added if kind == "menu" else ()))
    if not checked:
        print("Offline checks only. No new device measurement.")
    if issues:
        sys.exit("\n".join(issues))


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, csv.Error) as error:
        sys.exit(str(error))
