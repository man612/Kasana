"""Audit Lajur's registered UI owners without rendering, signing or starting an app."""
import argparse
import csv
import re
from pathlib import Path

import check

# Rendering families expose slots. Non-rendering families keep their type-specific
# boundary so a new adapter cannot silently replace input, navigation or effects.
BOUNDARY = {
    "Style": ("theme", "valcanvas=", "valblue=accent.ink("),
    "LajurSpacing": ("UiSpacing", "UiSpacing.related", "UiSpacing.touchTarget"),
    "lajurType": ("typography", "typeSize(size)"),
    "IntentAction": ("Action", "TextAction("),
    "Card": ("Card", "LocalLajurUi.current.Card("),
    "ScrollableFormWithPinnedAction": ("Form", "LocalLajurUi.current.Form("),
    "floatingControl": ("backdrop", "LocalLajurUi.current.allowBackdrop"),
    "sheetFace": ("backdrop", "LocalLajurUi.current.allowBackdrop"),
    "lensedGlass": ("backdrop", "LocalLajurUi.current.allowBackdrop"),
    "rememberDigitRoll": ("digit timing", "LocalLajurUi.current.motion", "durationForDigitEntry("),
    "edgeResponse": ("edge motion", "LocalLajurUi.current.motion.edgeResponse"),
    **{sym: ("press motion", ".pressLight(") for sym in
       ("motionClick", "motionIconClick", "motionSelect", "motionCheckbox")},
}
# Additional call chains that used to diverge from the registered components.
VARIANTS = {
    "designsystem/components/Actions": {"TextAction": "ActionFace(", "ActionFace": "LocalLajurUi.current.Action("},
    "designsystem/components/Fields": {"LedgerTextInput": "LocalLajurUi.current.typography("},
    "designsystem/motion/ChoiceMotion": {"ChoiceSegments": "LocalLajurUi.current.Segments("},
    "designsystem/motion/MotionEnvironment": {"MotionEnvironment": "LocalLajurUi.current.motion.durationScale"},
    "designsystem/motion/Press": {"pressLight": "LocalLajurUi.current.motion"},
    "Foundation": {"Label": "LocalLajurUi.current.typography("},
    "Garage": {"GarageLabel": "LocalLajurUi.current.typography("},
    "GarageAdd": {"GarageVehicleForm": "LocalLajurUi.current.Form("},
    "GarageControls": {"GarageAction": "ActionFace(", "GarageFormCard": "LocalLajurUi.current.Card(",
                       "GarageLine": "LedgerTextInput(", "GarageSearch": "LedgerTextInput("},
    "GarageIdentity": {"GarageInput": "LedgerTextInput("},
    "GarageEditor": {"GarageEditor": "LedgerTextInput("},
    "GarageSurface": {"GaragePillTabs": "LocalLajurUi.current.Segments("},
    "GarageMotion": {"garageCue": "LocalLajurUi.current.motion.vehicleEffects"},
    "Workspace": {"BareAction": "ActionFace("},
}


def declarations(source, name):
    # Limit each match to its declaration (including nested composables).
    items = re.split(r'(?m)(?=^(?:(?:@\w+(?:\([^\n]*?\))?|internal|public|private|inline|suspend)\s+)*(?:fun|class|object|val|var)\s+)', source)
    pattern = re.compile(r'\b(?:fun\s+(?:\w+\.)?|class\s+|object\s+)' + re.escape(name) + r'\b')
    return [re.sub(r'\s+', '', item) for item in items if pattern.search(item.split('{', 1)[0])]


def audit(sources):
    cleaned = {file: check.clean(text) for file, text in sources.items()}
    rows, errors = [], []
    for key, path, symbol, *_ in check.REGISTRY_ROW.findall((check.DOC / 'components.md').read_text()):
        bodies = declarations(cleaned.get(path, ''), symbol)
        boundary = BOUNDARY.get(symbol)
        if boundary:
            role, *tokens = boundary
            valid = bodies and all(all(token in body for token in tokens) for body in bodies)
        else:
            matches = [re.search(r'=LajurSlot\(UiPart\.(\w+)\)', b) for b in bodies]
            valid = matches and all(matches)
            role = 'UiPart.' + matches[0][1] if valid else 'missing'
        if not valid:
            errors.append(f'{key} • {symbol} missing {role}')
        rows.append((key, symbol, path+'.kt', role, 'OK' if valid else 'CHECK'))
    if len(rows) != 61:
        errors.append('Verify registry size against the approved contract.')
    for path, functions in VARIANTS.items():
        for name, token in functions.items():
            bodies = declarations(cleaned.get(path, ''), name)
            if not bodies or any(token not in b for b in bodies):
                errors.append(f'{path}.{name} missing {token}')
    for path, text in cleaned.items():
        if re.search(r'\bArrangement\.spacedBy\(\s*[1-9]\d*(?:\.\d+)?\.dp\b', text):
            errors.append(path + ' • use shared gap tokens for fixed spacing')
    return rows, errors


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--csv', type=Path)
    args = parser.parse_args()
    rows, errors = audit({**check.load_sources(), 'SharedEditor': check.SHARED.read_text()})
    if args.csv:
        with args.csv.open('w', newline='', encoding='utf-8-sig') as out:
            writer = csv.writer(out)
            writer.writerow(['ID', 'Simbol', 'Pemilik', 'Jalur', 'Cek kode'])
            writer.writerows(rows)
    if errors:
        raise SystemExit('\n'.join(errors))
    print(f'{len(rows)} registered families, {sum(map(len, VARIANTS.values()))} additional bindings verified (static)')
