import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path
from unittest.mock import patch

from PIL import Image, ImageDraw

from brief import classify, read_run
from audit import compare, panel_checklist, signature
import emulator
import optics
from coverage_matrix import generate, table, held_samples
from snapshot import literal_tags, summarize
from compare_views import review
from surfaces import surface_checks


class CloudAuditTest(unittest.TestCase):
    def test_page_sheet_floor_and_perforation_are_independent(self):
        with tempfile.TemporaryDirectory() as directory:
            folder = Path(directory)
            blank = Image.new("RGB", (390, 844), "black")
            paper = blank.copy()
            draw = ImageDraw.Draw(paper)
            draw.line((10, 843, 379, 843), fill="white")
            for x in range(30, 360, 10):
                draw.line((x, 416, x, 417), fill="white")
            for radius, name in enumerate(("Classic", "Soft", "Round"), start=20):
                blank.save(folder / f"sheet-corners-{name}-390.png")
                paper.save(folder / f"paper-{name}.png")
                sleeve = blank.copy()
                ImageDraw.Draw(sleeve).rectangle((radius, 64, 389-radius, 330), fill="white")
                sleeve.save(folder / f"sleeve-{name}.png")
            surface_checks(folder, appearance_page=True)
            for point, message in [((10, 843), "floor"), ((30, 417), "perforation"), ((30, 416), "perforation")]:
                broken = paper.copy()
                broken.putpixel(point, (0, 0, 0))
                broken.save(folder / "paper-Classic.png")
                with self.assertRaisesRegex(ValueError, message):
                    surface_checks(folder, appearance_page=True)
            paper.save(folder / "paper-Classic.png")
            paper.save(folder / "sheet-corners-Classic-390.png")
            with self.assertRaisesRegex(ValueError, "Appearance page"):
                surface_checks(folder, appearance_page=True)

    def test_comparison_preserves_additions_removals_and_motion_scope(self):
        with tempfile.TemporaryDirectory() as directory:
            old, new = (Path(directory) / name for name in ("before", "after"))
            for folder in (old, new):
                (folder / "renders").mkdir(parents=True)
                Image.new("RGB", (390, 844), "white").save(folder / "renders/common.png")
            for name in ("missing", "change", "tour-a"):
                Image.new("RGB", (390, 844), "black").save(old / f"renders/{name}.png")
            for name in ("change", "added"):
                Image.new("RGB", (390, 844), "white").save(new / f"renders/{name}.png")
            self.assertEqual({name: state for name, state, _ in review(old, new)}, {
                "common.png": "identical", "change.png": "review",
                "added.png": "added", "missing.png": "missing"})
            self.assertIn(("tour-a.png", "missing", ""), list(review(old, new, True)))

    def test_only_both_interior_menu_edges_count(self):
        frame = Image.new("RGB", (585,1266), "black")
        draw = ImageDraw.Draw(frame)
        draw.line((15,310,15,940), "white")
        draw.line((16,310,16,940), "white")
        with self.assertRaises(RuntimeError):
            optics.perimeter(frame)
        draw.line((568,310,568,940), "white")
        self.assertEqual([620,620], optics.perimeter(frame))

    def test_brief_distinguishes_closing_from_other_input(self):
        areas = {"Editor", "Review", "List", "Idle"}
        events = [["T", "Editor", "replace", "amount"],
                  ["T", "Review", "click", "close"],
                  ["T", "Review", "scroll-to", "confirm"],
                  ["T", "Review", "render", "dialog"],
                  ["T", "List", "click", "close"],
                  ["T", "List", "touch", "item"]]
        self.assertEqual(classify(areas, events),
                         {"Editor": "other", "Review": "close", "List": "other", "Idle": "none"})
        with self.assertRaises(ValueError):
            classify({"Review"}, events)

    def test_brief_rejects_skipped_tests_and_incomplete_panels(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            (root / "tests").mkdir()
            (root / "source.txt").write_text("source")
            (root / "review.txt").write_text("")
            (root / "panels.tsv").write_text("panel\tstatus\nEditor\tscenario\n")
            (root / "coverage.tsv").write_text("scope\tvisits\nEditor\tscenario\n")
            (root / "routes.tsv").write_text("panel\tEditor\npanel\tTags\n")
            xml = root / "tests/TEST-S.xml"
            xml.write_text('<testsuite><testcase name="bad"><skipped/></testcase></testsuite>')
            with self.assertRaisesRegex(ValueError, "failed/skipped"):
                read_run(root)
            xml.write_text('<testsuite><testcase name="ok"/></testsuite>')
            with self.assertRaisesRegex(ValueError, "complete"):
                read_run(root)
            (root / "routes.tsv").write_text("panel\tEditor\n")
            (root / "actions.tsv").write_text("test\tscope\tevent\ttag_or_frame\nS.ok\tEditor\tclick\tclose\n")
            self.assertEqual(read_run(root), ("source", 1, {"Editor": "close"}))

    def test_action_coverage_excludes_failed_and_missing_cases(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            (root / "tests").mkdir()
            (root / "tests/TEST-S.xml").write_text(
                '<testsuite><testcase classname="S" name="ok"/><testcase classname="S" name="bad">'
                '<skipped/></testcase></testsuite>')
            (root / "routes.tsv").write_text("panel\tEditor\npanel\tTags\ntab\tAccounts\n")
            (root / "visits.tsv").write_text("Editor\tS.ok\nTags\tS.bad\n")
            (root / "interaction.tsv").write_text("".join(
                f"S.{test}\tEditor\tclick\tclose\tButton\t-\tpopulated\tauto\t16\n"
                for test in ("ok", "bad", "unknown")))
            generate(root)
            self.assertEqual(2, len(list(table(root / "actions.tsv"))))
            rows = list(table(root / "coverage.tsv"))
            self.assertEqual(["Editor", "scenario", "1"], rows[1][:3])
            self.assertEqual(["Tags", "missing", "0"], rows[2][:3])
            self.assertEqual(["tab-Accounts", "tab", "0"], rows[3][:3])

    def test_motion_samples_need_real_manual_offsets_and_no_input_leaks(self):
        rows = [("S.test", "Editor", kind, tag, "Button", "-", "populated", clock, "999")
                for kind, tag, clock in (("render", "motion-editor-032", "manual"),
                                         ("render", "motion-editor-000", "auto"),
                                         ("replace", "private-value", "auto"))]
        cases, offsets = summarize(rows)
        self.assertNotIn("private-value", str(cases))
        self.assertEqual([("S.test", "motion-editor", "Editor", "32")], offsets)
        self.assertEqual((0, 0, 0, 1, 2), cases[0][2:7])

    def test_static_tag_matches_never_guess_dynamic_callers(self):
        calls = [("test-tag", "testTag", "Here.kt:1", "Chooser", args)
                 for args in ('("save")', '("save")', '("row-"+id)', '("status")')]
        events = [("S.test", "Editor", kind, tag) for kind, tag in (
            ("click", "save"), ("render", "status"), ("touch", "row-private"))]
        rows = literal_tags(calls, events)
        self.assertEqual([("save", 2, 1), ("status", 1, 0)], [(r[0], r[1], r[3]) for r in rows])
        self.assertNotIn("private", str(rows))

    def test_holds_preserve_only_the_recorded_offsets(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "renders").mkdir()
            (root / "renders/motion-wallet-448-hold-512.png").touch()
            self.assertEqual({"motion-wallet-448", "motion-wallet-480", "motion-wallet-512"},
                             held_samples(root))
            (root / "renders/motion-wallet-512-hold-513.png").touch()
            with self.assertRaises(ValueError):
                held_samples(root)

    def test_visual_drift(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "view.png"
            image = Image.new("RGB", (390, 844), "#171717")
            image.save(path)
            expected = signature(path)
            image.putpixel((0, 0), (255, 255, 255))
            image.save(path, compress_level=1)
            self.assertIsNone(compare(expected, signature(path)))
            ImageDraw.Draw(image).rectangle((4, 100, 385, 160), fill="white")
            image.save(path)
            self.assertIsNotNone(compare(expected, signature(path)))
            image.resize((320, 740)).save(path)
            self.assertEqual("dimensions", compare(expected, signature(path)))

    def test_only_passed_visits_cover_a_panel(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            routes = ["panel\tReceipt\tinventory", "panel\tDelete\tinventory", "panel\tEditor\tinventory"]
            (out / "visits.tsv").write_text("Receipt\tT.open\nReceipt\tT.open\nDelete\tT.failed\n"
                                             "Editor\tT.cloudDependentPanelLayouts\n")
            missing = panel_checklist(out, routes, {"T.open", "T.cloudDependentPanelLayouts"})
            self.assertEqual(["Delete"], missing)
            report = (out / "panels.tsv").read_text()
            self.assertIn("Receipt\tscenario\tT.open\t1", report)
            self.assertIn("Editor\tfixture", report)

    @patch("optics.time.sleep")
    @patch("optics.adb")
    @patch("optics.tree")
    def test_close_requires_unique_enabled_sample_target(self, tree, adb, sleep):
        node = {"resource-id": "close", "clickable": "true", "enabled": "true",
                "bounds": "[480,80][552,152]"}
        tree.side_effect = [[node, node], [dict(node, enabled="false")], [node]]
        optics.menu_action({"Close", "Tutup"}, resource="close")
        self.assertEqual(2, sleep.call_count)
        adb.assert_called_once_with("shell", "input", "tap", "516", "116")

    def test_only_visible_dock_ids(self):
        nodes = ET.fromstring('<hierarchy><node text="Journal" bounds="[1,2][3,4]"/>'
                             '<node resource-id="Journal" selected="true" bounds="[40,60][80,80]"/>'
                             '<node resource-id="Accounts" bounds="[0,0][0,0]"/>'
                             '<node text="Jelajahi data contoh" bounds="[5,1][15,9]"/></hierarchy>')
        self.assertEqual((60, 70, True), emulator.target(nodes, "Journal"))
        self.assertEqual((10, 5, False), emulator.target(nodes, "sample"))
        self.assertIsNone(emulator.target(nodes, "Accounts"))

    @patch("emulator.time.sleep")
    @patch("emulator.adb")
    def test_wait_for_new_window_without_reusing_old_dump(self, adb, sleep):
        empty = subprocess.CalledProcessError(255, ["dump"], b"ERROR: null root node")
        current = b'<hierarchy><node package="id.lajur.lab" resource-id="Dashboard" selected="true" bounds="[0,0][90,60]"/></hierarchy>'
        adb.side_effect = [b"", empty, b"", b"dumped", current]
        self.assertEqual((45, 30, True), emulator.wait("Dashboard", selected=True))
        sleep.assert_called_once()
        self.assertEqual(5, adb.call_count)

    @patch("emulator.time.sleep")
    @patch("emulator.adb")
    def test_persistent_dump_failure_is_fatal_and_never_taps(self, adb, sleep):
        error = subprocess.CalledProcessError(255, ["dump"], b"bridge unavailable")
        adb.side_effect = [b"", error] * 4
        with self.assertRaisesRegex(RuntimeError, "Missing Journal"):
            emulator.wait("Journal", selected=True)
        self.assertTrue(all("input" not in call.args for call in adb.call_args_list))

    @patch.dict("os.environ", {}, clear=True)
    @patch("emulator.adb")
    def test_never_contact_a_local_device(self, adb):
        with self.assertRaises(SystemExit):
            emulator.main()
        adb.assert_not_called()


if __name__ == "__main__":
    unittest.main()
