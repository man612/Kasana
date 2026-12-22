"""Fast Android design checks. Python 3 standard library, no network or Gradle."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "apps/android/app/src/lab/kotlin/id/lajur/lab"
SHARED = ROOT / "apps/android/shared/src/commonMain/kotlin/id/lajur/mobile/SharedEditor.kt"
DOC = ROOT / "docs/design-system"
THEME = "designsystem/theme/LajurTheme"
FACES = "designsystem/material/ControlFaces"
PRESS = "designsystem/motion/Press"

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
    "MainActivity": ["shell.allowLocalOptics(privateMoney, remote != null)",
                     "opticalPreview && !opaqueDock && !lightweight && !privateMoney && !connected",
                     ".captureGlass(glass)", "LocalGlassSource provides null"],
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
    "ui/dashboard/DashboardCards": ["EntryLine(", "Trend("],
    "ui/financial/TransactionRows": ["BookJournalRow("],
    "ui/financial/Money": ["rememberDigitRoll(", "clearAndSetSemantics"],
}


def load_sources():
    return {p.relative_to(SRC).with_suffix("").as_posix(): p.read_text()
            for p in sorted(SRC.rglob("*.kt"))}


def clean(s):
    return re.sub(r'"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|//[^\n]*|/\*[\s\S]*?\*/', ' ', s)


def checks(sources):
    issues = []
    rules = [(re.compile(pattern), allowed) for pattern, allowed in ALLOWED.items()]
    for name, raw in sources.items():
        s = clean(raw)
        for rule, allowed in rules:
            if name not in allowed and (m := rule.search(s)):
                issues.append(f"{name}.kt: use a registered role instead of {m[0]}")
        if name.startswith("designsystem/") and re.search(r"\b(?:LabModel|DirectorySession|Ledger|Session)\b", s):
            issues.append(f"{name}: keep product state outside primitives")
        if name.startswith("designsystem/components/") and re.search(r"\b(?:floatingControl|lensedGlass|glassFace)\(", s):
            issues.append(f"{name}: content cannot sample its parent")
    for name, tokens in REQUIRED.items():
        normalized = re.sub(r"\s+", "", clean(sources.get(name, "")))
        for token in tokens:
            if re.sub(r"\s+", "", token) not in normalized:
                issues.append(f"{name}: missing {token}")
    # Bind values to names so exchanging two roles fails even if the palette set is unchanged.
    table = (DOC / "palette.md").read_text()
    for name in (THEME, "DisplayPreferences"):
        body = clean(sources[name])
        for key, dark, light in re.findall(r"^\| `(\w+)` \| `#(\w{6})` \| `#(\w{6})` \|", table, re.M):
            if (name == "DisplayPreferences") != key[0].isupper():
                continue
            line = re.search(r"^\s*(?:val\s+)?" + key + r"\s*(?:=|->)(.*)$", body, re.M)
            actual = re.findall(r"Color\(0xff([A-Fa-f0-9]{6})\)", line[1].replace("Color.White", "Color(0xffffffff)") if line else "")
            if [c.upper() for c in actual] != [dark, light]:
                issues.append(f"{name}: changed {key} in dark or light mode")
    if table.count("| `#") != 34:
        issues.append("Expected 17 dark/light role pairs")
    for key, color in (("switchThumb", "f5f5f7"), ("chartAmber", "efa54e")):
        if f"val {key} = Color(0xff{color})" not in sources[THEME]:
            issues.append(f"Changed {key}")
    if "val blue = accent.ink(dark)" not in sources[THEME]:
        issues.append("Accent selection disconnected")
    rows = re.findall(r"^\| `([\w/]+)\.kt` \| `(\w+)` \| (.+?) \| (.+?) \|$", (DOC / "components.md").read_text(), re.M)
    if len(rows) < 45 or len(set((f, symbol) for f, symbol, *_ in rows)) != len(rows):
        issues.append("Missing or duplicate behavior rows")
    for name, symbol, _, _ in rows:
        code = SHARED.read_text() if name == "SharedEditor" else sources.get(name, "")
        if not re.search(r"\b(?:fun\s+(?:\w+\.)?|class\s+|object\s+)" + symbol + r"\b", clean(code)):
            issues.append(f"Orphaned contract {name}.kt / {symbol}")
    return issues


if __name__ == "__main__":
    data = load_sources()
    errors = checks(data)
    if errors:
        sys.exit("\n".join(errors))
    print(f"Android design contract OK ({len(data)} Kotlin files and shared editor)")
