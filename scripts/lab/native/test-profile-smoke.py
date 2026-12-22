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

    def test_tab_label_on_virtual_child_and_selection_on_parent(self):
        root = fromstring('<node selected="true" bounds="[0,0][20,20]"><node content-desc="Home"/></node>')
        self.assertEqual(smoke.resolve(list(root.iter()), smoke.HOME, False, True), ("10", "10"))
        root.set("selected", "false")
        self.assertIsNone(smoke.resolve(list(root.iter()), smoke.HOME, False, True))

    def test_active_heading_or_selected_sibling_never_substitutes_for_tab(self):
        tree = fromstring('<node><node text="Home" selected="true" bounds="[0,0][20,20]"/>'
                          '<node resource-id="Dashboard" selected="false" bounds="[20,0][40,20]"/>'
                          '<node resource-id="Journal" selected="true" bounds="[40,0][60,20]"/></node>')
        nodes = list(tree.iter())
        self.assertIsNone(smoke.resolve(nodes, smoke.HOME, False, True))
        self.assertEqual(smoke.resolve(nodes, smoke.JOURNAL, False, True), ("50", "10"))
        self.assertIsNone(smoke.resolve(nodes, smoke.ACCOUNTS, False, True))

    def test_real_tag_requires_usable_tab_and_enabled_touch(self):
        node = fromstring('<node resource-id="Dashboard" selected="false" clickable="true" enabled="true" bounds="[20,20][40,40]"/>')
        self.assertEqual(smoke.resolve([node], smoke.HOME, True, False), ("30", "30"))
        self.assertIsNone(smoke.resolve([node], smoke.HOME, False, True))
        node.set("enabled", "false")
        self.assertIsNone(smoke.resolve([node], smoke.HOME, True, False))

    def test_incorrect_money_cannot_pass_by_tag_or_substring(self):
        for bad in ("−Rp112.500", "Rp112.500.000", "Rp12.500"):
            node = fromstring(f'<node text="{bad}" resource-id="home-closing" bounds="[0,0][40,40]"/>')
            self.assertIsNone(smoke.resolve([node], smoke.POSITIVE_TOTAL, False, False))

    def test_pid_change_is_not_a_pass(self):
        with patch.object(smoke, "process", return_value="456"):
            with self.assertRaisesRegex(RuntimeError, "restart"):
                smoke.locate(smoke.HOME, "123")

    def test_only_focused_sample_window_is_launch_ready(self):
        window = f"  mCurrentFocus=Window{{1 u0 {smoke.ACTIVITY}}}"
        self.assertTrue(smoke.profile_focused(window))
        self.assertFalse(smoke.profile_focused("mCurrentFocus=Window{1 u0 com.android.systemui/Keyguard}\n"
                                               + f"mFocusedApp=ActivityRecord{{2 u0 {smoke.ACTIVITY}}}"))
        self.assertFalse(smoke.profile_focused("mCurrentFocus=null"))

    def test_refuse_non_emulator(self):
        with patch.object(smoke, "adb", side_effect=["", "1", "0"]):
            with self.assertRaisesRegex(RuntimeError, "disposable API 35 emulator"):
                smoke.wait_boot()


if __name__ == "__main__":
    unittest.main()
