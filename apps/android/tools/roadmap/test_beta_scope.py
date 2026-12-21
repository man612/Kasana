import unittest
import json

import beta_scope as beta
import check


class FreeBeta(unittest.TestCase):
    def setUp(self):
        self.routes, _, _ = check.load()
        self.rows = check.table("release-scope.csv")

    def test_scoped_ledger_is_distinct_and_requires_review(self):
        receipts = json.loads(beta.PROOFS.read_text())
        beta.validate(self.rows, self.routes, receipts)
        self.assertRaises(ValueError, beta.coverage, self.routes, {}, [], None, True)
        self.assertRaises(ValueError, beta.validate, self.rows, self.routes, {"R049": {}})
        for rid, key, replacement in [(49, "release_disposition", "NATIVE_REQUIRED"), (29, "id", "R049"),
                                      (94, "path", "/auth/callback"), (2, "evidence_status", "REVIEWED")]:
            rows = self.rows.copy()
            rows[rid - 1] = dict(rows[rid - 1], **{key: replacement})
            self.assertRaises(ValueError, beta.validate, rows, self.routes, {})
        self.assertRaises(ValueError, beta.validate, self.rows[:-1], self.routes, {})

    def test_active_focus_coverage_excludes_deferred_actions(self):
        native = {r["id"] for r in self.rows if r["release_disposition"] == "NATIVE_REQUIRED"}
        self.assertEqual(native, {r["id"] for r in self.routes if r["pair"]})
        self.assertEqual(26, len(check.B_FOCUS))

    def test_shared_action_does_not_grant_deferral(self):
        first = next(check.action_plan(check.inventory("overlay-action-candidates")["files"]))
        record = dict(id="R002", caller="dashboard:4", action=first["id"], tag="UNRESOLVED")
        self.assertEqual((0, 0, 0), beta.coverage(self.routes, {}, [record]))
        self.assertRaises(ValueError, beta.coverage, self.routes, {}, [record, record])
        for tag in ("ACCEPTED", "DEFERRED_BY_SCOPE", "RETAINED", "PLATFORM_EQUIVALENT"):
            self.assertRaises(ValueError, beta.coverage, self.routes, {}, [dict(record, tag=tag)])

    def test_b_pair_missing_reused_bogus_and_wrong_path(self):
        def verify(routes, receipts):
            check.validate(check.table("routes.csv"), check.table("batches.csv"), routes, receipts)

        for case in (None, "NoSuchTest.noSuchCase", self.routes[79]["host_interaction_test"]):
            routes = check.inventory("route-reconstruction")["routes"]
            routes[78]["host_interaction_test"] = case
            self.assertRaisesRegex(ValueError, "focus drift", verify, routes, {})
        routes = check.inventory("route-reconstruction")["routes"]
        routes[78]["status"] = "verified"
        wrong = dict(sha="a" * 40, path=routes[79]["path"],
                     run="https://github.com/man612/Kasana/actions/runs/1",
                     **{k: "wrong route reference" for k in ("behavior", "integration", "failure", "actions", "review")})
        self.assertRaisesRegex(ValueError, "proof path", verify, routes, {"R079": wrong})
