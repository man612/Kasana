"""No ADB, emulator, or real data. Exercise the reference gate and negative cases."""
from contextlib import redirect_stdout
import io
from pathlib import Path
import runpy
import tempfile
import unittest

tool = runpy.run_path(str(Path(__file__).with_name("check-pacing.py")))
read, compare, check = (tool[k] for k in ("read_csv", "compare", "source_checks"))


class PacingChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.data = tool["DATA"]
        cls.menu = read(cls.data / tool["BASE"]["menu"][0], "menu")
        cls.taps = read(cls.data / tool["BASE"]["taps"][0], "taps")
        cls.sources = tool["DESIGN"]["load_sources"]()

    def test_reference_roundtrip(self):
        for kind, rows in (("menu", self.menu), ("taps", self.taps)):
            self.assertEqual(compare(kind, rows, rows), [])

    def test_pre_optimization_csv_signals_regression(self):
        old = read(self.data.parents[1] / "hasil-20261223-141410.csv", "taps")
        self.assertTrue(any("taps/repeat" in s for s in compare("taps", self.taps, old)))

    def test_regression_in_one_feature_not_hidden_in_total(self):
        key = "feature-Loans"
        slower = dict(self.menu)
        slower[key] = dict(slower[key], intervals_120=0)
        self.assertTrue(any(key in s for s in compare("menu", self.menu, slower)))

    def test_lost_frames_and_slow_first_draw(self):
        key = "1-0-Akun"
        for change in (dict(intervals=1, intervals_120=1), dict(ui_max_ms=180)):
            data = dict(self.taps)
            data[key] = dict(data[key], **change)
            self.assertTrue(any(key in s for s in compare("taps", self.taps, data)))

    def test_small_changes_across_the_group(self):
        for field, delta in (("late", 2), ("over50", 2), ("intervals_120", -3)):
            changed = {k: dict(r, **{field: r[field]+delta}) if k.startswith("report-") else r
                       for k, r in self.menu.items()}
            self.assertTrue(any("menu/report" in s for s in compare("menu", self.menu, changed)))

    def test_missing_or_wrong_destination(self):
        rows = dict(self.menu)
        rows.pop("feature-Loans")
        with self.assertRaisesRegex(ValueError, "missing"):
            compare("menu", self.menu, rows)
        rows = dict(self.menu)
        rows["feature-Loans"] = dict(rows["feature-Loans"], panel="Directory")
        with self.assertRaisesRegex(ValueError, "wrong destination"):
            compare("menu", self.menu, rows)

    def test_new_route_needs_its_own_measurement(self):
        src = dict(self.sources)
        src["Navigation"] = src["Navigation"].replace("Loans(FeatureFamily.", 'Extra(FeatureFamily.Assets,"X","X"), Loans(FeatureFamily.', 1)
        added = check(src, self.menu)
        self.assertIn("feature-Extra", added)
        with self.assertRaisesRegex(ValueError, "close-feature-Extra"):
            compare("menu", self.menu, self.menu, added)

    def test_refresh_disconnected(self):
        src = dict(self.sources)
        src["MainActivity"] = src["MainActivity"].replace("PreferFastFrames(!reduced)", "")
        with self.assertRaisesRegex(ValueError, "PreferFastFrames"):
            check(src, self.menu)

    def test_raw_action_requires_review_even_in_an_existing_screen(self):
        for name, action in (("Overlay", "clickable { exit() }"), ("NewPanel", "selectable(true) { }"),
                             ("NewChip", "toggleable(value) { }")):
            src = dict(self.sources)
            src[name] = src.get(name, "") + "\nModifier." + action
            with self.assertRaisesRegex(ValueError, "review direct input"):
                check(src, self.menu)

    def test_invalid_csv(self):
        lines = (self.data / tool["BASE"]["taps"][0]).read_text().splitlines()
        with tempfile.TemporaryDirectory() as work:
            path = Path(work) / "bad.csv"
            for line in (lines[1], "partial", lines[2].replace(",40,6,", ",40,60,"),
                         lines[2].replace(",106.0", ",nan")):
                path.write_text("\n".join([*lines[:2], line]))
                with self.assertRaises(ValueError):
                    read(path, "taps")


if __name__ == "__main__":
    with redirect_stdout(io.StringIO()):
        unittest.main()
