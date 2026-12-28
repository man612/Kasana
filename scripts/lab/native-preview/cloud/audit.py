"""Run real Compose checks on the bundled sample. Never build or install an APK."""
import argparse
import base64
import json
import os
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET

from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
ANDROID = ROOT / "apps/android"
TESTS = """
LabRenderTest.cloudDirectory*
LabRenderTest.switchBillProjectionAccountTermAndIncomeWithoutPosting
LabRenderTest.trackerBreakdownOpensOnlyMatchingTransactions
LabRenderTest.trackerRulesAllowIndependentSelectionWithoutPosting
LabRenderTest.budgetDetailAssignmentAndCreationPreserveCash
LabRenderTest.actualDockRetargetsBeforeFirstTravelSettles
LabRenderTest.dockTouchPressDoesNotChangeSelectionUntilRelease
LabRenderTest.sheetRetargetsHeightAndCaptureIncludesUnderlyingApp
LabRenderTest.systemBackCancelsTheReviewBeforeClosingItsParent
LabRenderTest.keyboardTabsWrapRestoreFocusAndShareBackHistory
LabRenderTest.periodReportsSwitchAxesAndNavigateHistoryWithoutPosting
LabRenderTest.pocketDoesNotMoveTheListWithReducedMotion
LabRenderTest.navigationPreviewSwitchesWithoutLeavingTheSheetOrChangingTheBook
LabRenderTest.walletKeepsClosingAndSignedChangeForEmptyAndNegativeMonths
LabRenderTest.cloudDependentPanelLayouts
LabRenderTest.filterPlansAndPreviewBillsWithoutRecordingThem
LabRenderTest.localizedWorkspacesKeepToolsAndEditorInReach
LabRenderTest.actualDestinationsAndTheme
LabRenderTest.dailyReceipts*
LabRenderTest.journalSlip*
LabRenderTest.compactDashboard*
LabRenderTest.largeLabelsReflow*
U0RenderTest.hideBalances*
PreviewNarrowTest.narrowLocalizedShell*
PresentationTest
DesignContractTest
ThemeContrastTest
MotionSequenceTest
FramePreferenceTest
RevealMotionTest
GlassBlendTest
MotionContinuityTest
MotionPacingTest
""".split()


def signature(path):
    with Image.open(path) as image:
        if image.format != "PNG" or not (300 <= image.width <= 900 and 500 <= image.height <= 2000):
            raise ValueError(f"Unexpected render: {path.name}")
        # RGB means in a coarse grid detect changes of layout and palette.
        # Avoid dependence on compression, metadata or individual antialiased pixels.
        tiles = image.convert("RGB").resize((16, 32), Image.Resampling.BOX)
        return [*image.size, base64.b64encode(tiles.tobytes()).decode("ascii")]


def compare(expected, actual):
    if expected[:2] != actual[:2]:
        return "dimensions"
    old, new = (base64.b64decode(row[2], validate=True) for row in (expected, actual))
    if len(old) != 1536 or len(new) != 1536:
        raise ValueError("Invalid 16 x 32 signature")
    delta = [abs(x - y) for x, y in zip(old, new)]
    changed = sum(max(delta[i:i+3]) >= 24 for i in range(0, len(delta), 3))
    mean = sum(delta) / len(delta)
    if changed >= 5 or mean > 2.5:
        return f"{changed} tiles, mean difference {mean:.2f}"


def panel_checklist(folder, routes, passed):
    """Only count pre-draw events from completed, passing test cases."""
    panels = {row.split("\t")[1] for row in routes if row.startswith("panel\t")}
    visits = {panel: set() for panel in panels}
    for row in (folder / "visits.tsv").read_text().splitlines():
        panel, test = row.split("\t")
        if test in passed:
            visits[panel].add(test)
    rows = ["panel\tstatus\texample_test\tpassing_cases"]
    missing = []
    for panel, tests in sorted(visits.items()):
        regular = sorted(t for t in tests if not t.endswith(".cloudDependentPanelLayouts"))
        status = "scenario" if regular else "fixture" if tests else "missing"
        example = (regular or sorted(tests) or ["-"])[0]
        rows.append(f"{panel}\t{status}\t{example}\t{len(tests)}")
        if not tests:
            missing.append(panel)
    (folder / "panels.tsv").write_text("\n".join(rows) + "\n")
    print(f"Pre-draw coverage: {len(panels)-len(missing)}/{len(panels)} panels")
    return missing


def verify(folder, panels=False):
    cases = [case for path in (folder / "tests").glob("TEST-*.xml")
             for case in ET.parse(path).findall("testcase")]
    failures = [case.get("name") for case in cases if len(case)]
    names = [case.get("classname").split(".")[-1] + "." + case.get("name") for case in cases]
    for selector in TESTS:
        prefix = selector if "." in selector else selector + "."
        if not any(name.startswith(prefix.rstrip("*")) for name in names):
            failures.append("missing " + selector)
    print(f"{len(cases)} tests, {len(failures)} missing, skipped or failed")
    routes = (folder / "routes.tsv").read_text().splitlines()
    for group in ("tab", "feature-", "menu-report-", "panel"):
        count = sum(row.startswith(group) for row in routes)
        print(group.rstrip("-"), count)
        if not count:
            failures.append("missing route group " + group)
    if panels:
        passed = {name for name, case in zip(names, cases) if not len(case)}
        failures += ["unvisited " + name for name in panel_checklist(folder, routes, passed)]
    from surfaces import surface_checks
    surface_checks(folder / "renders", appearance_page=True)
    reference = json.loads((HERE / "visual.json").read_text())
    if not reference:
        raise ValueError("Empty visual reference")
    drift = []
    for name, expected in reference.items():
        path = folder / "renders" / (name + ".png")
        issue = compare(expected, signature(path)) if path.is_file() else "missing"
        if issue:
            drift.append(f"{name}: {issue}")
    print(f"{len(reference)} synthetic views, {len(drift)} require review")
    (folder / "review.txt").write_text("\n".join(failures + drift))
    if failures or drift:
        raise SystemExit("\n".join(failures + drift))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--online", action="store_true", help="allow Gradle dependency downloads on a cold runner")
    parser.add_argument("--panels", action="store_true", help="exercise all three render suites and require every panel")
    args = parser.parse_args()
    parent = ANDROID / "app/build/cloud-audit"
    parent.mkdir(parents=True, exist_ok=True)
    folder = Path(tempfile.mkdtemp(dir=parent))
    sha = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    dirty = subprocess.check_output(["git", "status", "--porcelain"], cwd=ROOT)
    source = sha + (" + working changes" if dirty else "")
    (folder / "source.txt").write_text(source + "\n")
    print(f"Cloud audit {source}\nRun: {folder}", flush=True)
    for script in ("design-system/check.py", "design-system/test_check.py",
                   "design-system/interaction.py", "design-system/test_interaction.py",
                   "lab/native-preview/g45/check-pacing.py"):
        subprocess.run(["python3", "-B", "scripts/" + script], cwd=ROOT, check=True)
    command = ["./gradlew", "--console=plain", "--max-workers=2", "--no-build-cache"]
    if not args.online:
        command.append("--offline")
    command += ["-I", str(HERE.parent / "preview-only.gradle"), "-I", str(HERE / "isolated.gradle"),
                ":app:testLabDebugUnitTest"]
    selectors = TESTS
    if args.panels:
        selectors = list(dict.fromkeys(test.split(".")[0] for test in TESTS))
    for test in selectors:
        command += ["--tests", "id.lajur.lab." + test]
    subprocess.run(command, cwd=ANDROID, check=True, env=dict(
        os.environ, LAJUR_AUDIT_DIR=str(folder), LAJUR_PANEL_AUDIT="1" if args.panels else "0"))
    from coverage_matrix import generate
    generate(folder)
    verify(folder, args.panels)


if __name__ == "__main__":
    main()
