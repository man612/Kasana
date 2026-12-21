"""Generate a review sidecar, never a receipt. Run in the source checkout with frozen Vue files."""
import argparse
from collections import deque
import hashlib
import json
from pathlib import Path
import posixpath
import re

import check

SRC = "packages/frontend/src/"
IMPORT = re.compile(r"""(?:from\s+|import\s*\(\s*|import\s+)['"]([@.][^'"]+)['"]""")
UNRESOLVED = re.compile(r"<component\b|:is=|<slot\b|v-slot[:=]|<template\s+#|import\s*\(\s*[^\s'\"]")
# Record Android checkpoints separately. No inference of parity from a common control.
STAGES = {
    "R002": ("dashboard-scope", "HomePreferences / HomeDisplay", "homeSelectionNeverWidensOnRefreshOrIncludesAnotherAccountsPlans"),
    "R003": ("manual-account-matrix", "CashEditor / AccountFields", "ambiguousOwnershipAndDuplicateAccountStatesNeverEnterTheBalance"),
    "R004": ("opening-correction", "AccountFields / configure", "staleBalanceDoesNotOverwriteANewerAccount"),
    "R037": ("multi-payment", "ServerCash / ServerJournalRecord", "paymentBreakdownIsExactScopedAndReadOnly"),
    "R038": ("linked-lifecycle", "resolveTrash / restore", "trashExpiresAtTheExactBoundaryIncludingTheOtherLeg"),
    "R048": ("replace-category", "DirectoryCashHistory / category replacement", "authenticatedCatalogRoundTrip"),
    "R050": ("tag-unlink", "tagSelection / tags", "authenticatedCatalogRoundTrip"),
    "R052": ("merge-payee", "PayeeTools / merge", "staleAndDuplicateListsCannotDeleteOrApplyModes"),
    "R054": ("payee-history", "DirectoryCashHistory / ServerJournalRecord", "statisticsCannotBeReadUnderDifferentPayee"),
}


def scan(path, base):
    check.require(path.startswith(SRC) and ".." not in Path(path).parts, "outside frontend")
    data = (base / path).read_bytes()
    blob = hashlib.sha1(b"blob " + str(len(data)).encode() + b"\0" + data).hexdigest()
    edges, pending = [], []
    for line, text in enumerate(data.decode().splitlines(), 1):
        if UNRESOLVED.search(text):
            pending.append((line, "dynamic-or-slot"))
        for match in IMPORT.finditer(text):
            target = match[1]
            if not target.endswith(".vue"):
                pending.append((line, "module-or-barrel"))
                continue
            dest = target.replace("@/", SRC, 1) if target.startswith("@/") else posixpath.join(
                posixpath.dirname(path), target)
            edges.append((line, posixpath.normpath(dest)))
    return blob, edges, pending


def trace(rows, base):
    index = check.inventory("overlay-action-candidates")
    files = {file["path"]: file for file in index["files"]}
    result = {"oracle": index["oracle_commit"], "sources": {}, "routes": {}}
    first, union, ids = set(), set(), set()
    fixture = (check.ROOT / "apps/android/app/src/testLab/kotlin/id/lajur/lab/IsolatedBookTest.kt").read_text()
    for row in rows:
        if row["batch"] != "A1":
            continue
        rid = row["id"]
        stage, contract, test = STAGES[rid]
        check.require('stage("' + stage + '")' in fixture, "missing stage " + rid)
        check.require(test in check.A1_CASES or test == "authenticatedCatalogRoundTrip", "test " + rid)
        root = row["component"].replace("@/", SRC)
        links, manual = [], []
        stack = [(root, [])]
        while stack:
            path, chain = stack.pop()
            if path in files:
                file = files[path]
                union.add(path)
                result["sources"][path] = file["sha"]
                for action in check.action_plan([file]):
                    ids.add(action["id"])
                    links.append(dict(route_id=rid, chain=chain, anchor=action["id"], tag=action["tag"],
                                      events=action["events"], models=action["models"], check=action["shared_check"],
                                      control=action["inspect"], result="OPEN: caller review required"))
            if len(chain) == 2:
                continue
            blob, edges, pending = scan(path, base)
            check.require(result["sources"].setdefault(path, blob) == blob, "source drift " + path)
            manual.extend((path, line, kind) for line, kind in pending)
            for line, dest in edges:
                if not chain:
                    first.add(dest)
                stack.append((dest, chain + [path + ":" + str(line)]))
        result["routes"][rid] = dict(root=root, stage=stage, acceptance=row["acceptance"], contract=contract,
            tests=list(dict.fromkeys([row[k].split(".")[-1] for k in ("host_interaction_test", "local_behavior_test")]
                                     + [test, "authenticatedCatalogRoundTrip"])),
            links=links, manual=manual, result="OPEN")
    check.require(result["routes"].keys() == STAGES.keys(), "A1 drift")
    check.require((len(first), len(union), len(ids)) == (62, 37, 367), "reconcile A1 import inventory")
    return result


def analyze(d, base):
    """A shortest path for navigation, all incoming edges for review. Cycles terminate."""
    index = check.inventory('overlay-action-candidates')
    check.require(index['oracle_commit'] == d['oracle'], 'oracle drift')
    files = {x['path']: x for x in index['files']}
    graph = dict(oracle=d['oracle'], nodes={}, routes={}, result='OPEN', scope='static .vue imports only, no route acceptance')
    todo = deque((v['root'] for v in d['routes'].values()))
    nodes = graph['nodes']
    while todo:
        p = todo.popleft()
        if p in nodes:
            continue
        blob, edges, manual = scan(p, base)
        check.require(blob == d['sources'].get(p, blob), 'source drift ' + p)
        entry = files.get(p)
        if entry:
            check.require(entry['sha'] == blob, 'candidate drift ' + p)
        todo.extend((dest for _, dest in edges))
        nodes[p] = dict(blob=blob, edges=edges, manual=manual, actions=list(check.action_plan([entry])) if entry else [])
    for rid, v in d['routes'].items():
        root = v['root']
        paths = {root: []}
        parents = {root: [('route', rid)]}
        queue = deque([root])
        while queue:
            p = queue.popleft()
            for line, target in nodes[p]['edges']:
                parents.setdefault(target, []).append((p, line))
                if target not in paths:
                    paths[target] = paths[p] + [p + ':' + str(line)]
                    queue.append(target)
        controls = {
            path: dict(callers=parents[path], shortest_path=chain, result="OPEN",
                       anchors=[x["id"] for x in nodes[path]["actions"]])
            for path, chain in paths.items() if nodes[path]["actions"]
        }
        unique = {x for c in controls.values() for x in c['anchors']}
        previous = set((x['anchor'] for x in v['links']))
        check.require(previous <= unique, 'lost caller ' + rid)
        graph["routes"][rid] = dict(
            root=root, controls=controls, paths=paths, anchors=len(unique), extra=len(unique - previous),
            unresolved=sum(len(nodes[p]["manual"]) for p in paths), results="OPEN")
    all_ids = {x['id'] for n in nodes.values() for x in n['actions']}
    before = {l['anchor'] for v in d['routes'].values() for l in v['links']}
    graph["summary"] = dict(
        files=len(nodes), component_candidates=sum(bool(n["actions"]) for n in nodes.values()),
        edges=sum(len(v["edges"]) for v in nodes.values()), unique_anchors=len(all_ids),
        additional_anchors=len(all_ids - before), manual_flags=sum(len(n["manual"]) for n in nodes.values()))
    pins = json.dumps({p: n['blob'] for p, n in nodes.items()}, sort_keys=True, separators=(',', ':'))
    graph['summary']['source_digest'] = hashlib.sha256(pins.encode()).hexdigest()
    return graph


def full_graph(d, base):
    graph = analyze(d, base)
    summary = graph["summary"]
    check.require(summary["source_digest"] == "0d50746f75771f016c93a05e5293fedb0f661bfd0065d519bf377b36d489da2f",
                  "reconcile A1 Vue graph against the frozen source")
    check.require((summary["files"], summary["edges"], summary["component_candidates"],
                   summary["unique_anchors"], summary["additional_anchors"]) == (233, 637, 85, 705, 338),
                  "reconcile A1 control reachability")
    return graph


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--checkout", type=Path, default=check.ROOT)
    cli.add_argument("--manifest", type=Path)
    cli.add_argument("--all-imports", action="store_true", help="Include full literal Vue graph, including cycles")
    for key in ("source", "tree", "run-id"):
        cli.add_argument("--" + key)
    cli.add_argument("--out", type=Path, required=True)
    args = cli.parse_args()
    rows, _, _ = check.load()
    result = trace(rows, args.checkout)
    if args.all_imports:
        result["graph"] = full_graph(result, args.checkout)
    refs = [args.manifest, args.source, args.tree, args.run_id]
    if any(refs):
        check.require(all(refs), "need manifest, source, tree and run ID together")
        check.verify_zip(args.manifest, args.source, rows, "A1", args.tree, args.run_id)
        result.update(source=args.source, tree=args.tree, run=args.run_id,
                      sha256=hashlib.sha256(args.manifest.read_bytes()).hexdigest())
        for route in result["routes"].values():
            route["result"] = "Host cases passed. Caller parity and independent review remain open."
    args.out.write_text(json.dumps(result, sort_keys=True, ensure_ascii=False) + "\n", encoding="utf8")


if __name__ == "__main__":
    main()
