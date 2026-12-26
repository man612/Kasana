import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path
from unittest.mock import patch

from PIL import Image, ImageDraw

from audit import compare, panel_checklist, signature
import emulator
from compare_views import review


class CloudAuditTest(unittest.TestCase):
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
