"""Separate Android free beta evidence. Never writes parity or approves release."""
import argparse
import csv
import hashlib
import json
import re
from collections import Counter
from pathlib import Path

import a1_callers
import check
from check import require

OWNER = "OWNER-ANDROID-BETA-66-20261221"
LEDGER = check.HERE / "release-scope.csv"
PROOFS = check.HERE / "beta-receipts.json"
FIELDS = ("id", "path", "batch", "release_disposition", "reason", "action_boundary",
          "required_proof", "evidence_status", "owner_decision", "post_beta_trigger")
NATIVE = dict(A1=9, A2=6, A3=8, A4=9, A5=8, B1=12, B2=8, B3=5, B4=1)
LIMITS = {
    "R008": ("BOUNDARY_ONLY", "Retired providers", "Owner status and safe disconnect only, preserve all ledger rows", "Separate provider decision"),
    "R049": ("POST_BETA_DISABLED", "Free beta", "No checkout, portal, purchase or paid entitlement. Preserve user bills R029/R030", "P1 stable beta and channel approval"),
    "R071": ("NO_NATIVE_ADMIN_BETA", "Operator only", "No native admin. Require proven authenticated operator path and ordinary user denial", "P3 operator review"),
    "R075": ("POST_BETA_DISABLED", "Connected apps", "No grants. Revoke owned existing access or prove fresh absence", "P3 consent and privacy review"),
    "R094": ("POST_BETA_DISABLED", "Third-party OAuth", "No authorization, redirect or issue. Preserve sign-in, callback and revocation", "P3 consent and security review"),
}
for number in (13, 62, 63, 64, 65, 66):
    LIMITS[f"R{number:03d}"] = ("POST_BETA_NATIVE", "Advanced import",
        "No file or text dispatch, no silent conversion. Keep manual trades, CSV and history", "P2 proven parser and target")
for number in (42, 73, 74):
    LIMITS[f"R{number:03d}"] = ("POST_BETA_DISABLED", "AI", "No inference, keys or endpoint. Keep manual categorization and non-AI rules", "P3 privacy, consent and cost review")
TAGS = {"RETAINED", "PLATFORM_EQUIVALENT", "DEFERRED_BY_SCOPE", "UNRESOLVED"}


def generate(routes):
    result = []
    for row in routes:
        rid, batch = row["id"], row["batch"]
        if batch == "S":
            detail = ("STRUCTURAL", "Navigation", "Preserve safe redirects and Back", "Continuous regression")
            proof = row["acceptance"]
        elif rid in LIMITS:
            detail = LIMITS[rid]
            proof = "UI + direct route + API deny, offline, Back, other user and retained action regression"
        else:
            detail = ("NATIVE_REQUIRED", "Free beta", "All active actions, deny deferred dependencies only", "Full parity remains")
            proof = row["acceptance"] + " CP2-4, failure, permissions, lifecycle and applicable devices"
        disposition, reason, boundary, trigger = detail
        result.append(dict(zip(FIELDS, [rid, row["path"], batch, disposition, reason, boundary,
                                       proof, "OPEN", OWNER, trigger], strict=True)))
    return result


def read_unique(pairs):
    require(len(dict(pairs)) == len(pairs), "duplicate evidence key")
    return dict(pairs)


def validate(rows, routes, receipts, revision=None, manifest=None):
    expected = generate(routes)
    require(len(rows) == len(expected) == 96 and len({r["id"] for r in rows}) == 96, "scope IDs")
    require(Counter(r["batch"] for r in expected if r["release_disposition"] == "NATIVE_REQUIRED") == NATIVE,
            "native counts")
    require(set(LIMITS) <= {r["id"] for r in rows} and len(LIMITS) == 14, "boundary count")
    require(sum(r["batch"] == "S" for r in expected) == 16, "structure count")
    require(isinstance(receipts, dict) and receipts.keys() <= {r["id"] for r in rows}, "unknown receipt")
    if receipts or manifest or (revision and any(revision)):
        require(revision and manifest and all(revision), "explicit reviewed SHA, tree, run and ZIP required")
        source, tree, run = revision
        require(re.fullmatch(r"[1-9][0-9]*", run) and source != tree, "invalid run/tree")
        require(not re.fullmatch(r"(.)\1+", source) and not re.fullmatch(r"(.)\1+", tree), "placeholder")
        check.verify_zip(manifest, source, routes, "A1", tree, run)
        digest = hashlib.sha256(manifest.read_bytes()).hexdigest()
    used = set()
    for row, want, route in zip(rows, expected, routes, strict=True):
        rid = want["id"]
        status = "REVIEWED" if rid in receipts else "OPEN"
        require(row == dict(want, evidence_status=status), "scope drift " + rid)
        if rid not in receipts:
            continue
        proof = receipts[rid]
        require(isinstance(proof, dict), rid)
        for field, value in dict(path=row["path"], disposition=row["release_disposition"],
                                 owner_decision=OWNER, source=source, tree=tree, run=run, digest=digest).items():
            require(proof.get(field) == value, rid + " " + field)
        if row["release_disposition"] == "NATIVE_REQUIRED":
            require(route.get("pair"), rid + " no native focus pair")
        for field in ("author", "reviewer"):
            require(isinstance(proof.get(field), str) and
                    re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9-]{0,38}", proof[field]), rid + " reviewer")
        require(proof["author"].lower() != proof["reviewer"].lower(), rid + " self review")
        require(proof.get("decision") == "APPROVED" and proof.get("independent") is True, rid + " CP4")
        review = proof.get("review")
        require(isinstance(review, str) and re.fullmatch(
            r"https://github\.com/man612/Kasana/(?:pull/[1-9]\d*#(?:pullrequestreview-|discussion_r)|commit/" +
            source + r"#commitcomment-)[1-9]\d*", review), rid + " independent review reference")
        for field in ("review", "primary", "failure", "integration", "actions"):
            ref = proof.get(field)
            require(isinstance(ref, str) and re.fullmatch(r"https://github\.com/man612/Kasana/[^\s]+", ref),
                    rid + " " + field)
            require(ref not in used, rid + " reused proof")
            used.add(ref)
    return Counter("BOUNDARY" if rid in LIMITS else "STRUCTURAL" if r["batch"] == "S" else "NATIVE"
                   for r in rows for rid in [r["id"]] if rid in receipts)


def expected_callers(routes, base):
    graph = a1_callers.full_graph(a1_callers.trace(routes, base), base)
    # Each incoming edge is a separate caller. Do not classify a shared file as deferred.
    for rid, route in graph["routes"].items():
        for path, control in route["controls"].items():
            for name, line in control["callers"] or [(path, 0)]:
                for anchor in control["anchors"]:
                    yield (rid, name + ":" + str(line), anchor)
        for path in route["paths"]:
            for line, kind in graph["nodes"][path]["manual"]:
                yield (rid, path, f"manual:{line}:{kind}")


def coverage(routes, receipts, records, base=None, complete=False):
    known = {row["id"] for row in routes}
    index = check.inventory("overlay-action-candidates")["files"]
    anchors = {a["id"] for file in index for a in file["anchors"]}
    manual = {"file:" + f["path"] for f in index if not f["anchors"]}
    require(isinstance(records, list), "expected per-caller records")
    catalogue = anchors | manual
    seen, resolved, covered = set(), set(), set()
    for record in records:
        require(isinstance(record, dict), "caller")
        rid, caller, anchor, tag = (record.get(k) for k in ("id", "caller", "action", "tag"))
        key = rid, caller, anchor
        require(rid in known and tag in TAGS and isinstance(caller, str) and caller.strip() and
                isinstance(anchor, str) and key not in seen, "invalid or duplicate caller")
        require(anchor in catalogue or re.fullmatch(r"manual:[1-9]\d*:(dynamic-or-slot|module-or-barrel)", anchor), "unknown anchor")
        seen.add(key)
        if tag == "UNRESOLVED":
            continue
        require(rid in receipts and record.get("review") == receipts[rid]["review"] and
                record.get("proof") == receipts[rid]["actions"], "unreviewed action")
        if tag == "DEFERRED_BY_SCOPE":
            require(record.get("dependency") in LIMITS and record.get("safe_denial") == receipts[rid]["failure"],
                    "missing boundary evidence")
        require(isinstance(record.get("outcome"), str) and len(record["outcome"].strip()) >= 12, "caller outcome")
        resolved.add(key)
        covered.add(anchor)
    if complete:
        require({key[0] for key in resolved} >= known - {r["id"] for r in routes if r["batch"] == "S"},
                "missing route action review")
        require(len(receipts) == 96 and seen == resolved, "missing reviews or unresolved callers")
        require(anchors | manual <= covered, "global X1 coverage")
        require(set(expected_callers(routes, base)) <= resolved, "missing A1 caller or dynamic inspection")
        require(all(p.get("manual_slot_barrel_review") is True for p in receipts.values()), "manual caller review")
    return len(resolved), len(covered & anchors), len(covered & manual)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--require-complete", action="store_true")
    parser.add_argument("--manifest", type=Path)
    parser.add_argument("--queue", type=Path, help="Create a review sidecar for A1 without changing receipts")
    for key in ("source", "tree", "run-id"):
        parser.add_argument("--" + key)
    parser.add_argument("--checkout", type=Path, default=check.ROOT)
    args = parser.parse_args()
    routes, _, _ = check.load()
    with LEDGER.open(encoding="utf8", newline="") as f:
        reader = csv.DictReader(f)
        require(reader.fieldnames == list(FIELDS), "scope header")
        rows = list(reader)
    receipts = json.loads(PROOFS.read_text(), object_pairs_hook=read_unique)
    accepted = validate(rows, routes, receipts, (args.source, args.tree, args.run_id), args.manifest)
    print("FULL_NATIVE_PARITY", str(sum(bool(r["proof"]) for r in routes)) + "/80")
    print("BETA_SCOPE native %d/66, boundary %d/14, structure baseline 16/16, beta regression %d/16" %
          (accepted["NATIVE"], accepted["BOUNDARY"], accepted["STRUCTURAL"]))
    records = json.loads((check.HERE / "beta-callers.json").read_text(), object_pairs_hook=read_unique)
    print("X1 reviewed callers %d, anchors %d/1364, manual files %d/18" %
          coverage(routes, receipts, records, args.checkout, args.require_complete))
    if args.queue:
        keyed = {(x["id"], x["caller"], x["action"]): x for x in records}
        with args.queue.open("x", encoding="utf8") as output:
            for rid, caller, action in sorted(set(expected_callers(routes, args.checkout))):
                item = keyed.get((rid, caller, action), dict(id=rid, caller=caller, action=action, tag="UNRESOLVED"))
                print(json.dumps(item, ensure_ascii=False), file=output)
    print("Separate verification of review authenticity, CP5/6 and owner admission required.")


if __name__ == "__main__":
    main()
