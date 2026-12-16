#!/usr/bin/env python3
import importlib.util
import tempfile
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location("scanner", Path(__file__).with_name("scan-overlay-actions.py"))
scanner = importlib.util.module_from_spec(spec)
spec.loader.exec_module(scanner)

class TemplateScanTests(unittest.TestCase):
    def test_requires_template_and_keeps_dynamic_state_candidates(self):
        text = """<script setup>const example = '<Dialog @click="secret"></Dialog>'</script>
<template>
  <!-- <Popover @click="ignore" /> -->
  <ResponsiveDialog v-model:open="isOpen" v-if="allowed">
    <template #footer><Button @click="doThing">OK</Button></template>
    <component :is="which" @update:open="change" />
    <input v-model="value" />
  </ResponsiveDialog>
</template>
<style>.dialog {}</style>"""
        rows = scanner.scan_template(text)
        self.assertEqual([r["tag"] for r in rows], ["ResponsiveDialog", "Button", "component", "input"])
        self.assertIn("overlay", rows[0]["kinds"])
        self.assertEqual(rows[0]["models"], ["v-model:open"])
        self.assertEqual(rows[0]["conditional_or_open_attributes"], ["v-if", "v-model:open"])
        self.assertEqual(rows[1]["events"], ["@click"])
        self.assertIn("dynamic-component", rows[2]["kinds"])
        self.assertNotIn("secret", str(rows))
        self.assertEqual(rows[0]["line"], 4)

    def test_pinned_blob_and_selection_fail_closed(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            data = b"<template><Dialog /></template>"
            (root / "test.vue").write_bytes(data)
            inventory = {"oracle_commit": "sample", "candidate_files": [{"path": "test.vue", "sha": scanner.git_blob_sha(data)}]}
            result = scanner.scan_root(root, inventory)
            self.assertEqual(result["anchor_count"], 1)
            self.assertEqual(result["verified"], 0)
            self.assertEqual(result["files"][0]["anchors"][0]["id"], "test.vue:1:11")
            with self.assertRaises(ValueError):
                scanner.scan_root(root, inventory, ["unknown.vue"])
            (root / "test.vue").write_bytes(data + b" ")
            with self.assertRaises(ValueError):
                scanner.scan_root(root, inventory)

if __name__ == "__main__":
    unittest.main()
