"""Check migration inventory coverage, not runtime feature parity (Python 3)."""
from collections import Counter
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[3]
DOC = ROOT / 'docs/FLUTTER-PARITAS.md'


def web_routes(source):
    # Read the current routes DSL. A nested redirect's target is not a route.
    paths = list(re.finditer(r"\bpath\s*:\s*('[^']*'|RESET_PASSWORD_PATH)\s*,", source))
    if not paths or len(paths) != len(re.findall(r'\bpath\s*:', source)):
        raise ValueError('Format router berubah. Periksa deklarasi path.')
    for match in paths:
        name = re.match(r'\s*name:\s*ROUTES_NAMES\.(\w+)', source[match.end():])
        if name:
            yield name[1]
        elif re.match(r'\s*redirect:', source[match.end():]):
            yield match[1].strip("'")
        else:
            raise ValueError(f'Rute belum dikenali di {match[1]}')


def widget_ids(source):
    catalog = source.split('export const catalog = {', 1)[1].split('} as const', 1)[0]
    for line in catalog.strip().splitlines():
        key, _, _ = line.partition(':')
        if not re.fullmatch(r"'[\w-]+'|\w+", key.strip()):
            raise ValueError(f'Format katalog berubah di {line}')
        yield key.strip().strip("'")


def inventory(markdown, header):
    # The repository formatter pads table cells to the longest entry.
    lines = iter(markdown.splitlines())
    for line in lines:
        if line.startswith('|') and line.split('|', 2)[1].strip() == header:
            break
    else:
        raise ValueError(f'Tabel tidak ditemukan untuk {header}')
    if not re.fullmatch(r'\|(?:\s*:?-+:?\s*\|){4}', next(lines, '')):
        raise ValueError(f'Pemisah kolom tidak valid untuk {header}')
    for row in lines:
        if not row.startswith('|'):
            break
        fields = [cell.strip() for cell in row.strip('|').split('|')]
        if len(fields) != 4 or not all(fields):
            raise ValueError(f'Baris belum lengkap di {row}')
        yield from fields[0].split()


def check(name, source, listed):
    actual, saved = Counter(source), Counter(listed)
    if not actual or actual != saved or any(n != 1 for n in saved.values()):
        print(name, 'terlewat', dict(actual - saved), 'berlebih', dict(saved - actual),
              'duplikat', [k for k, n in saved.items() if n > 1])
        return False
    print(f'{name} cocok, {len(actual)} ID unik')
    return True


def main():
    text = DOC.read_text(encoding='utf-8')
    web = ROOT / 'packages/frontend/src/routes/index.ts'
    expo = ROOT / 'apps/mobile/src/widgets.ts'
    routes = check('Rute web', web_routes(web.read_text()), inventory(text, 'Rute web'))
    widgets = check('Widget Expo', widget_ids(expo.read_text()), inventory(text, 'ID Expo'))
    missing = [p for p in re.findall(r'\]\(([^)]+)\)', text)
               if not p.startswith('https://') and not (DOC.parent / p).exists()]
    if missing:
        print('Tautan lokal putus', missing)
    return 0 if routes and widgets and not missing else 1


if __name__ == '__main__':
    sys.exit(main())
