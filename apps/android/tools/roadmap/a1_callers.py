"""Generate a review sidecar, never a receipt. Run in the source checkout with frozen Vue files."""
import argparse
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


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--checkout", type=Path, default=check.ROOT)
    cli.add_argument("--manifest", type=Path)
    for key in ("source", "tree", "run-id"):
        cli.add_argument("--" + key)
    cli.add_argument("--out", type=Path, required=True)
    args = cli.parse_args()
    rows, _, _ = check.load()
    result = trace(rows, args.checkout)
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
