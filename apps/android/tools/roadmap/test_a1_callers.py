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
