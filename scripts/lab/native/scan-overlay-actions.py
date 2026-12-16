#!/usr/bin/env python3
"""Enumerate source anchors for a later action-instance audit, never parity.

The Vue candidate inventory is pinned to Git blob IDs. This conservative
scanner lists template locations for controls and containers; it cannot
resolve slots, dynamic components, runtime conditions, or all callers.
No code expressions or event payloads are emitted.
"""
import argparse
import hashlib
import json
import re
from collections import Counter
from html.parser import HTMLParser
from pathlib import Path

OVERLAY = re.compile(r"dialog|popover|drawer|sheet|dropdown|contextmenu|picker|combobox|tooltip|alertdialog")
EVENT = re.compile(r"^(?:@|v-on:)(?:click|submit|select|confirm|cancel|open|close|update:|change|input|keydown|pointerdown|dismiss|remove|save|delete|apply)(?:[.:\w-]*)$")
CONTROL = {"button", "input", "select", "textarea", "form", "a"}
CONDITIONAL = {"v-if", "v-else-if", "v-else", "v-show", ":open", "v-bind:open", "v-model:open"}

def git_blob_sha(data):
    return hashlib.sha1(b"blob " + str(len(data)).encode() + b"\0" + data).hexdigest()

class TemplateScanner(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=False)
        self.depth = 0
        self.block = None
        self.anchors = []

    def inspect(self, tag, attrs, self_closing=False):
        # HTMLParser normalizes tag names; preserve the source case for audit.
        raw = self.get_starttag_text() or ""
        match = re.match(r"<\s*([^\s/>]+)", raw)
        source_tag = match[1] if match else tag
        if self.block:
            return
        if tag in ("script", "style") and self.depth == 0:
            if not self_closing:
                self.block = tag
            return
        if tag == "template":
            if not self_closing:
                self.depth += 1
            return
        if self.depth == 0:
            return
        normalized = re.sub(r"[^a-z0-9]", "", tag.lower())
        names = {name for name, _ in attrs}
        overlay = bool(OVERLAY.search(normalized))
        events = sorted(name for name in names if EVENT.match(name))
        models = sorted(name for name in names if name == "v-model" or name.startswith("v-model:"))
        state = sorted(names & CONDITIONAL)
        dynamic = tag == "component" and bool(names & {":is", "v-bind:is", "is"})
        kinds = []
        if overlay:
            kinds.append("overlay")
        if events:
            kinds.append("event")
        if models:
            kinds.append("model")
        if tag in CONTROL:
            kinds.append("native-control")
        if dynamic:
            kinds.append("dynamic-component")
        if not kinds:
            return
        line, column = self.getpos()
        self.anchors.append({
            "line": line, "column": column + 1, "tag": source_tag,
            "kinds": kinds, "events": events, "models": models,
            "conditional_or_open_attributes": state,
            "status": "candidate-unverified",
        })

    def handle_starttag(self, tag, attrs):
        self.inspect(tag, attrs)

    def handle_startendtag(self, tag, attrs):
        self.inspect(tag, attrs, self_closing=True)

    def handle_endtag(self, tag):
        if self.block == tag:
            self.block = None
            return
        if not self.block and tag == "template":
            self.depth = max(0, self.depth - 1)

def scan_template(content):
    scanner = TemplateScanner()
    scanner.feed(content)
    scanner.close()
    return scanner.anchors

def scan_root(root, inventory, selected=None):
    entries = inventory["candidate_files"]
    selected = set(selected or [])
    if selected and not selected <= {entry["path"] for entry in entries}:
        raise ValueError("Selection contains a path outside the canonical inventory")
    files = []
    for entry in entries:
        name = entry["path"]
        if selected and name not in selected:
            continue
        path = root / name
        data = path.read_bytes()
        actual = git_blob_sha(data)
        if actual != entry["sha"]:
            raise ValueError(f"Source blob differs from pinned oracle: {name}")
        anchors = scan_template(data.decode("utf-8"))
        for anchor in anchors:
            anchor["id"] = f"{name}:{anchor['line']}:{anchor['column']}"
        files.append({"path": name, "sha": actual, "anchors": anchors,
                      "status": "manual-review-required" if not anchors else "candidate-unverified"})
    counts = Counter(kind for row in files for anchor in row["anchors"] for kind in anchor["kinds"])
    return {
        "oracle_commit": inventory["oracle_commit"],
        "scope": "selected candidate files" if selected else "all pinned candidate files",
        "file_count": len(files),
        "anchor_count": sum(len(row["anchors"]) for row in files),
        "kind_counts": dict(sorted(counts.items())),
        "verified": 0,
        "warning": "Source anchors are not popup instances or behavioral coverage; callers, slots, dynamic state and native evidence still require manual audit.",
        "files": files,
    }

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--inventory", type=Path, default=Path("docs/lab/native/overlay-source-inventory.json"))
    parser.add_argument("--file", action="append", help="Restrict to exact inventoried path (repeatable)")
    parser.add_argument("--output", type=Path)
    parser.add_argument("--compact", action="store_true", help="Compact JSON with identical data")
    args = parser.parse_args()
    report = scan_root(args.root, json.loads(args.inventory.read_text()), args.file)
    payload = json.dumps(report, ensure_ascii=False, **({"separators": (",", ":")} if args.compact else {"indent": 2})) + "\n"
    if args.output:
        args.output.write_text(payload)
        print(f"{report['file_count']} pinned files; {report['anchor_count']} candidate anchors; 0 verified behaviors")
    else:
        print(payload, end="")

if __name__ == "__main__":
    main()
