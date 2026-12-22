"""Local tests of the smoke gate's selectors and fail-closed checks (no adb)."""
import importlib.util
import subprocess
import unittest
from pathlib import Path
from unittest.mock import patch
from xml.etree.ElementTree import fromstring

spec = importlib.util.spec_from_file_location("profile_smoke", Path(__file__).with_name("profile-smoke.py"))
smoke = importlib.util.module_from_spec(spec)
spec.loader.exec_module(smoke)


class SmokeGateTest(unittest.TestCase):
    def test_exact_localized_text_and_accessibility_description(self):
        for xml in ('<node text="Simpan di HP ini"/>', '<node content-desc="Save on this device"/>'):
            self.assertTrue(smoke.matches(fromstring(xml), smoke.SAVE))
        self.assertFalse(smoke.matches(fromstring('<node text="Save on this device later"/>'), smoke.SAVE))

    def test_nonzero_bounds_only(self):
        self.assertEqual(smoke.center("[10,20][50,60]"), ("30", "40"))
        for bounds in ("[0,0][0,0]", "[5,5][3,3]", "unknown"):
            with self.assertRaises(ValueError):
                smoke.center(bounds)

    def test_crash_fails_even_if_process_exists(self):
        with patch.object(smoke, "crash_buffer", return_value=f"Process: {smoke.PACKAGE}, PID: 123"):
            with self.assertRaisesRegex(RuntimeError, "crash buffer"):
                smoke.process()

    def test_process_death_fails(self):
        with patch.object(smoke, "crash_buffer", return_value=""), patch.object(smoke, "adb", return_value=""):
            with self.assertRaisesRegex(RuntimeError, "not running"):
                smoke.process()

    def test_select_only_active_tab(self):
        nodes = [fromstring('<node content-desc="Home" selected="false" bounds="[0,0][10,10]"/>'),
                 fromstring('<node content-desc="Home" selected="true" bounds="[20,20][40,40]"/>')]
        with patch.object(smoke, "process", return_value="123"), patch.object(smoke, "dump", return_value=nodes):
            self.assertEqual(smoke.locate(smoke.HOME, "123", selected=True), ("30", "30"))

    def test_pid_change_is_not_a_pass(self):
        with patch.object(smoke, "process", return_value="456"):
            with self.assertRaisesRegex(RuntimeError, "restart"):
                smoke.locate(smoke.HOME, "123")

    def test_refuse_non_emulator(self):
        with patch.object(smoke, "adb", side_effect=["", "1", "0"]):
            with self.assertRaisesRegex(RuntimeError, "disposable API 35 emulator"):
                smoke.wait_boot()


if __name__ == "__main__":
    unittest.main()
