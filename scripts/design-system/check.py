"""Fast Android design checks. Python 3 standard library, no network or Gradle."""
from pathlib import Path
import hashlib
import json
import re
import sys

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "apps/android/app/src/lab/kotlin/id/lajur/lab"
SHARED = ROOT / "apps/android/shared/src/commonMain/kotlin/id/lajur/mobile/SharedEditor.kt"
DOC = ROOT / "docs/design-system"
THEME = "designsystem/theme/LajurTheme"
FACES = "designsystem/material/ControlFaces"
PRESS = "designsystem/motion/Press"
LOCK = DOC / "contract-lock.json"
# Named pigments are different from transparent/unspecified drawing mechanics.
NAMED_COLOR = re.compile(r"\bColor\s*\.\s*(Black|White|Red|Green|Blue|Yellow|Cyan|Magenta|Gray|LightGray|DarkGray)\b")
REGISTRY_ROW = re.compile(
    r"^\| `(ds\.[a-z0-9-]+)` \| `([\w/]+)\.kt` \| `(\w+)` \| (.+?) \| (.+?) \| (.+?) \| ([a-z0-9,-]+) \|$", re.M
)

def fingerprint(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(",", ":")).encode()).hexdigest()

def read_lock():
    return json.loads(LOCK.read_text())

# Deliberately not an AST or a security boundary: changes to the lock,
# this guard and acceptance references require independent owner review.

# Exact existing art and issuer pigments are independent of the UI theme.
ART = {"BookArtwork", "BookPanels", "CardArtwork", "CategoryArtwork",
       "ImportEntry", "InstitutionPicker", "WalletDeck"}
ALLOWED = {
    r"\bColor\s*\(\s*(?:0[xX]|[0-9])": ART | {THEME, "DisplayPreferences"},
    r"\b(?:clickable|selectable|toggleable|combinedClickable)\s*[(\{]": {PRESS, "Dock", "Overlay"},
    r"\b(?:Button|IconButton|TextButton|OutlinedButton|Switch|Checkbox|FloatingActionButton|Surface|OutlinedTextField)\s*\(": set(),
    r"\bText\s*\(": {"Foundation"},
    r"\b(?:lensedGlass|glassFace|sheetMaterial|glassRim)\s*\(": {FACES, "GlassMaterial"},
    r"\bcaptureGlass\s*\(": {"MainActivity", "GlassMaterial"},
    r"\b(?:RuntimeShader|createBlurEffect)\s*\(": {"GlassMaterial"},
    r"\b(?:tween|spring)(?:<\w+>)?\s*\(\s*[.\d]": {"Motion"},
    r"\brememberReveal\([^,\n]+,\s*\d": set(),
    r"\biconControlFace\s*\(": {FACES, "designsystem/components/IconButton"},
    r"\bfloatingControl\s*\(": {FACES, "Dock", "Overlay"},
}
REQUIRED = {
    "Session": ["val opticalPreview: Boolean = true"],
    "MainActivity": ["shell.allowLocalOptics(remote != null)",
                     "opticalPreview && !opaqueDock && !lightweight && !connected",
                     "LocalFlatControls provides shell.opaqueDock", ".captureGlass(glass)", "LocalGlassSource provides null"],
    "GlassMaterial": ["preview && !opaque", "Build.VERSION.SDK_INT < 33", "isHardwareAccelerated",
                      "createBlurEffect(", "createRuntimeShaderEffect(", "else drawRect(fallback)"],
    "Dock": ["floatingControl(ControlRole.Dock,", "floatingControl(ControlRole.Add,"],
    "Overlay": [".sheetFace(settings, source, opaque)", "floatingControl(ControlRole.Close,", "DesignLab("],
    "designsystem/components/Actions": [".controlFace(background)", ".motionClick("],
    "designsystem/components/IconButton": ["LajurSpacing.touchTarget", ".motionIconClick(", ".iconControlFace("],
    "designlab/DesignLab": ["ComponentCatalog("],
    "designlab/ComponentCatalog": ["BookJournalRow(", "LajurIconButton(", "KindTrack(", "FittedRollingMoney("],
    "WalletDeck": ["LajurIconButton("],
    "JournalControls": ["LajurIconButton("],
    "ui/navigation/WorkspaceToolbar": ["LajurIconButton("],
    "ui/dashboard/DashboardCards": ["EntryLine(", "Panel.Trend", "FittedRollingMoney(month.closing", "ValuePair(s.money(month.opening)"],
    "BalanceInspector": ["Trend(", "detectHorizontalDragGestures("],
    "ui/financial/TransactionRows": ["BookJournalRow("],
    "ui/financial/Money": ["rememberDigitRoll(", "clearAndSetSemantics"],
}


def load_sources():
    return {p.relative_to(SRC).with_suffix("").as_posix(): p.read_text()
            for p in sorted(SRC.rglob("*.kt"))}


def clean(s):
    return re.sub(r'"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|//[^\n]*|/\*[\s\S]*?\*/', ' ', s)


def checks(sources, *, palette=None, registry=None, decisions=None, lock=None, shared=None):
    issues = []
    lock = read_lock() if lock is None else lock
    if lock.get("schema") != 1:
        return ["Unsupported contract lock schema"]
    if palette is None:
        palette = (DOC / "palette.md").read_text()
    if registry is None:
        registry = (DOC / "components.md").read_text()
    if decisions is None:
        decisions = (DOC / "decisions.md").read_text()
    if shared is None:
        shared = SHARED.read_text()
    rules = [(re.compile(pattern), allowed) for pattern, allowed in ALLOWED.items()]
    for name, raw in sources.items():
        s = clean(raw)
        for rule, allowed in rules:
            if name not in allowed and (m := rule.search(s)):
                issues.append(f"{name}.kt: use a registered role instead of {m[0]}")
        if name not in (THEME, "DisplayPreferences"):
            named = NAMED_COLOR.findall(s)
            allowed_named = lock["legacy_named_colors"].get(name, {})
            for color in sorted(set(named)):
                if named.count(color) > allowed_named.get(color, 0):
                    issues.append(f"{name}.kt: unreviewed named color {color}, use semantic role")
        # Direct alias imports of selected governed APIs bypass a simple call-name guard.
        # Full Kotlin resolution remains outside this fast check.
        if re.search(r"^\s*import\s+[\w.]+\.(?:Color|Button|IconButton|TextButton|OutlinedButton|Switch|Checkbox|FloatingActionButton|Surface|OutlinedTextField|Text|clickable|selectable|toggleable|combinedClickable|tween|spring)\s+as\s+\w+", s, re.M):
            issues.append(f"{name}.kt: alias of governed design API; use registered role")
        if name.startswith("designsystem/") and re.search(r"\b(?:LabModel|DirectorySession|Ledger|Session)\b", s):
            issues.append(f"{name}: keep product state outside primitives")
        if name.startswith("designsystem/components/") and re.search(r"\b(?:floatingControl|lensedGlass|glassFace)\(", s):
            issues.append(f"{name}: content cannot sample its parent")
    if re.search(r"\b(?:Trend|detectHorizontalDragGestures)\s*\(", clean(sources.get("ui/dashboard/DashboardCards", ""))):
        issues.append("DashboardCards: keep the interactive chart in the Trend panel")
    for name, tokens in REQUIRED.items():
        normalized = re.sub(r"\s+", "", clean(sources.get(name, "")))
        for token in tokens:
            if re.sub(r"\s+", "", token) not in normalized:
                issues.append(f"{name}: missing {token}")
    # Bind values to names so exchanging two roles fails even if the palette set is unchanged.
    table = palette
    pairs = re.findall(r"^\| `(\w+)` \| `#(\w{6})` \| `#(\w{6})` \|", table, re.M)
    palette_values = {key: [dark.upper(), light.upper()] for key, dark, light in pairs}
    if len(pairs) != len(palette_values) or fingerprint(palette_values) != lock["palette_sha256"]:
        issues.append("Locked palette baseline changed or duplicate role (LL-00); independent approval needed")
    for name in (THEME, "DisplayPreferences"):
        body = clean(sources.get(name, ""))
        for key, dark, light in pairs:
            if (name == "DisplayPreferences") != key[0].isupper():
                continue
            line = re.search(r"^\s*(?:val\s+)?" + key + r"\s*(?:=|->)(.*)$", body, re.M)
            actual = re.findall(r"Color\(0xff([A-Fa-f0-9]{6})\)", line[1].replace("Color.White", "Color(0xffffffff)") if line else "")
            if [c.upper() for c in actual] != [dark, light]:
                issues.append(f"{name}: changed {key} in dark or light mode")
    if table.count("| `#") != 34:
        issues.append("Expected 17 dark/light role pairs")
    for key, color in (("switchThumb", "f5f5f7"), ("chartAmber", "efa54e")):
        doc_value = re.search(rf"`{key}`(?: memakai)? #{color}\b", table, re.I)
        if f"val {key} = Color(0xff{color})" not in sources.get(THEME, "") or not doc_value:
            issues.append(f"Changed {key}")
    if "val blue = accent.ink(dark)" not in sources.get(THEME, ""):
        issues.append("Accent selection disconnected")
    rows = REGISTRY_ROW.findall(registry)
    ids = {family: symbol for family, _, symbol, *_ in rows}
    if (len(rows) != len(ids) or ids != lock["families"] or
            len(set((f, symbol) for _, f, symbol, *_ in rows)) != len(rows)):
        issues.append("Locked family IDs/symbols changed, missing or duplicate (LL-09)")
    story_map = {}
    for family, name, symbol, behavior, limits, profile, suffixes in rows:
        stories = suffixes.split(",")
        if not all(re.fullmatch(r"[a-z0-9]+(?:-[a-z0-9]+)*", x) for x in stories) or len(stories) != len(set(stories)):
            issues.append(f"{family}: invalid or duplicate story ID")
        story_map[family] = sorted(stories)
        if not re.fullmatch(r"(?:G|T|P|L|S|G\+T|inherit) / (?:precise|tactile|fluid|heavy|none)", profile):
            issues.append(f"{family}: unknown material/motion profile")
        code = shared if name == "SharedEditor" else sources.get(name, "")
        if not re.search(r"\b(?:fun\s+(?:\w+\.)?|class\s+|object\s+)" + re.escape(symbol) + r"\b", clean(code)):
            issues.append(f"Orphaned contract {name}.kt / {symbol}")
    if fingerprint(story_map) != lock["stories_sha256"]:
        issues.append("Locked story IDs changed (LL-08/09); independent review needed")
    decision_ids = re.findall(r"^\| (LL-[0-9]{2}A?) \|", decisions, re.M)
    if len(decision_ids) != len(set(decision_ids)) or set(decision_ids) != set(lock["decisions"]):
        issues.append("Missing or duplicate decision ID")
    return issues


if __name__ == "__main__":
    data = load_sources()
    errors = checks(data)
    if errors:
        sys.exit("\n".join(errors))
    print(f"Android design contract OK ({len(data)} Kotlin files, shared editor, {len(read_lock()['families'])} locked families)")
