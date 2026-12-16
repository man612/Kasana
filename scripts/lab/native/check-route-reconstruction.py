#!/usr/bin/env python3
"""Fail closed: inventory every actual web route; never equate route presence with parity."""
import argparse, json, re, sys
from pathlib import Path

def route_records(source):
    lines = source.splitlines()
    records = []
    ancestors = []
    for i, line in enumerate(lines):
        m = re.match(r"^(\s*)(?:\{\s*)?path:\s*('(?:[^'\\]|\\.)*'|[A-Z_]+)", line)
        if not m:
            continue
        indent = len(m[1])
        raw = m[2]
        path = raw[1:-1] if raw.startswith("'") else raw
        inline = bool(re.match(r'^\s*\{',line))
        while ancestors and ancestors[-1][0] >= indent:
            ancestors.pop()
        if path.startswith("/") or path == "RESET_PASSWORD_PATH" or not ancestors:
            absolute = path
        else:
            absolute = ancestors[-1][1].rstrip("/") + "/" + path
        block = line if inline else "\n".join([line]+[l for l in lines[i+1:next((j for j in range(i+1,len(lines)) if re.match(r'^\s{0,'+str(indent-2)+r'}\}\s*,?\s*$',lines[j])),len(lines))] if len(l)-len(l.lstrip()) == indent])
        n = re.search(r'^\s*name:\s*ROUTES_NAMES\.(\w+)', block, re.M)
        c = re.search(r"\bcomponent:\s*\(\)\s*=>\s*import\('([^']+)'\)", block)
        is_redirect = bool(re.search(r'\bredirect:',block))
        if inline: n = None
        record = dict(line=i+1,path=absolute,record_path=path,name=n[1] if n else None,component=c[1] if c else None,redirect=is_redirect)
        records.append(record)
        if not inline: ancestors.append((indent,absolute))
    return records

def main():
    p = argparse.ArgumentParser()
    p.add_argument('--routes', default='packages/frontend/src/routes/index.ts')
    p.add_argument('--inventory', default='docs/lab/native/route-reconstruction.json')
    p.add_argument('--require-complete', action='store_true')
    p.add_argument('--overlay-inventory', default='docs/lab/native/overlay-source-inventory.json')
    a = p.parse_args()
    rows=route_records(Path(a.routes).read_text())
    inventory=json.loads(Path(a.inventory).read_text())
    canonical=[{k:r[k] for k in ('path','record_path','name','component','redirect')} for r in inventory['routes']]
    current=[{k:r[k] for k in canonical[0]} for r in rows]
    if canonical != current or len(rows)!=96:
        sys.exit('FAIL: inventory does not match exactly 96 current router records')
    statuses={}
    for r in inventory['routes']:
        statuses[r['status']]=statuses.get(r['status'],0)+1
    print(f"96 route records: {statuses}")
    overlay_path = Path(a.overlay_inventory)
    overlay_complete = False
    if overlay_path.exists():
        overlays = json.loads(overlay_path.read_text())
        overlay_complete = all(r['status'] == 'verified' for r in overlays['candidate_files'])
        print(f"{len(overlays['candidate_files'])} candidate source files; action-instance coverage still separate")
    if a.require_complete and (not overlay_complete or any(r['status'] not in ('verified','structural-verified') for r in inventory['routes']) or not inventory['non_route_flows_verified'] or not inventory['physical_device_verified']):
        sys.exit("BLOCKED: no APK candidate; route, dialog/action and device acceptance incomplete")
if __name__ == '__main__': main()
