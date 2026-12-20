import unittest

import check


class RoadmapTests(unittest.TestCase):
    def setUp(self):
        self.rows = check.table("routes.csv")
        self.batches = check.table("batches.csv")
        self.router = check.inventory("route-reconstruction")
        self.routes = self.router["routes"]
        self.proofs = check.json.loads((check.HERE / "receipts.json").read_text())

    def validate(self):
        check.validate(self.rows, self.batches, self.routes, self.proofs)

    def test_all_routes_once(self):
        self.validate()
        for batch in self.batches:
            for name in batch["android"].split():
                self.assertTrue((check.ROOT / "apps/android/app/src/lab/kotlin/id/lajur/lab" /
                                 (name + ".kt")).is_file(), name)
            for name in batch["services"].split():
                if name != "-":
                    self.assertTrue((check.ROOT / "packages/backend/src/services" / name).is_dir(), name)

    def test_missing_route(self):
        self.rows.pop()
        self.assertRaises(ValueError, self.validate)

    def test_duplicate_path(self):
        self.rows[2]["path"] = self.rows[1]["path"]
        self.assertRaises(ValueError, self.validate)

    def test_swapped_ids(self):
        self.rows[1]["id"], self.rows[2]["id"] = self.rows[2]["id"], self.rows[1]["id"]
        self.assertRaises(ValueError, self.validate)

    def test_no_promotion_without_receipt(self):
        self.routes[1]["status"] = "verified"
        self.proofs.pop("R002", None)
        self.assertRaises(ValueError, self.validate)

    def test_test_reuse(self):
        self.routes[1]["host_interaction_test"] = self.routes[2]["host_interaction_test"]
        self.assertRaises(ValueError, self.validate)

    def test_a1_requires_failure_evidence_in_addition_to_happy_path(self):
        self.assertRaises(ValueError, check.verify_a1, {"authenticatedCatalogRoundTrip"})
        for case in check.A1_CASES:
            self.assertRaises(ValueError, check.verify_a1, check.A1_CASES - {case})
        check.verify_a1(check.A1_CASES | {"extra"})

    def test_a1_required_cases_exist_in_android_tests(self):
        import re
        path = check.ROOT / "apps/android/app/src/testLab/kotlin/id/lajur/lab"
        names = set()
        for file in path.glob("*Test.kt"):
            names.update(re.findall(r"\bfun\s+(\w+)\s*\(", file.read_text(encoding="utf8")))
        check.verify_a1(names)

    def test_baseline_server_scope(self):
        self.rows[53]["isolated_scope"] = "Detail"
        self.assertRaises(ValueError, self.validate)

    def test_empty_actions(self):
        actions = check.inventory("overlay-action-candidates")
        actions["files"] = []
        self.assertRaises(ValueError, check.validate_actions, self.router,
                          check.inventory("overlay-source-inventory"), actions)

    def test_missing_anchor(self):
        actions = check.inventory("overlay-action-candidates")
        next(f for f in actions["files"] if f["anchors"])["anchors"].pop()
        self.assertRaises(ValueError, check.validate_actions, self.router,
                          check.inventory("overlay-source-inventory"), actions)
