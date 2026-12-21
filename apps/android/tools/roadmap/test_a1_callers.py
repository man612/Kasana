import tempfile
import unittest
from pathlib import Path

import a1_callers as callers
import check


class CallerTests(unittest.TestCase):
    def test_imports_resolve_relative_and_root_but_slots_and_barrels_stay_open(self):
        with tempfile.TemporaryDirectory() as directory:
            path = callers.SRC + "pages/index.vue"
            file = Path(directory) / path
            file.parent.mkdir(parents=True)
            file.write_text("""import Sheet from '../sheet.vue'
import { Slot } from '@/lib'
const Dialog = () => import('@/shared/Dialog.vue')
<component :is="selected" />
<template #header><slot /></template>
""")
            digest, edges, pending = callers.scan(path, Path(directory))
            self.assertEqual(edges, [(1, callers.SRC + "sheet.vue"), (3, callers.SRC + "shared/Dialog.vue")])
            self.assertEqual([row[0] for row in pending], [2, 4, 5])
            file.write_text("changed")
            self.assertNotEqual(digest, callers.scan(path, Path(directory))[0])
            self.assertRaises(ValueError, callers.scan, callers.SRC + "../outside.vue", Path(directory))

    def test_every_a1_caller_has_a_distinct_stage(self):
        routes = {row["id"] for row in check.table("routes.csv") if row["batch"] == "A1"}
        self.assertEqual(routes, callers.STAGES.keys())
        self.assertEqual(len(routes), len({v[0] for v in callers.STAGES.values()}))

    def test_cycles_keep_both_parents_and_source_drift_fails_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            base = Path(directory)
            root = base / callers.SRC
            root.mkdir(parents=True)
            (root / "a.vue").write_text("import B from './b.vue'\nimport C from './c.vue'")
            (root / "b.vue").write_text("import A from './a.vue'\nimport C from './c.vue'")
            (root / "c.vue").write_text("<component :is='unknown' />")
            d = dict(oracle=check.inventory("overlay-action-candidates")["oracle_commit"],
                     sources={}, routes={"TEST": dict(root=callers.SRC + "a.vue", links=[])})
            result = callers.analyze(d, base)
            self.assertEqual(result["summary"]["files"], 3)
            self.assertEqual(result["summary"]["edges"], 4)
            self.assertEqual(result["routes"]["TEST"]["unresolved"], 1)
            self.assertEqual(result["routes"]["TEST"]["paths"][callers.SRC + "c.vue"], [callers.SRC + "a.vue:2"])
            self.assertRaises(ValueError, callers.full_graph, d, base)
            d["sources"][callers.SRC + "a.vue"] = "wrong"
            self.assertRaises(ValueError, callers.analyze, d, base)
