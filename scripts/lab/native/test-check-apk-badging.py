"""Text-grammar unit checks, not APK or device tests."""

from pathlib import Path
import runpy
import unittest

check = runpy.run_path(str(Path(__file__).with_name("check-apk-badging.py")))["check_badging"]

VALID = """package: name='id.lajur.lab' versionCode='1' versionName='0.1.1' compileSdkVersion='35'
minSdkVersion:'26'
targetSdkVersion:'35'
uses-permission: name='id.lajur.lab.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
application-debuggable
"""


class BadgingTest(unittest.TestCase):
    def test_modern_and_legacy_minimum_sdk_label(self):
        self.assertEqual(check(VALID), ("1", "0.1.1"))
        self.assertEqual(check(VALID.replace("minSdkVersion:", "sdkVersion:")), ("1", "0.1.1"))

    def test_wrong_or_duplicate_minimum_sdk_rejected(self):
        for text in (
            VALID.replace("minSdkVersion:'26'", "minSdkVersion:'27'"),
            VALID.replace("minSdkVersion:'26'", ""),
            VALID + "sdkVersion:'26'\n",
            VALID + "minSdkVersion:'21'\n",
        ):
            with self.subTest(text=text), self.assertRaisesRegex(ValueError, "minSdkVersion=26"):
                check(text)

    def test_wrong_target_sdk_rejected(self):
        with self.assertRaisesRegex(ValueError, "targetSdkVersion=35"):
            check(VALID.replace("targetSdkVersion:'35'", "targetSdkVersion:'34'"))

    def test_production_non_debug_or_bad_version_rejected(self):
        for text in (
            VALID.replace("name='id.lajur.lab'", "name='id.lajur'"),
            VALID.replace("application-debuggable", ""),
            VALID.replace("versionCode='1'", "versionCode='0'"),
            VALID.replace("versionCode='1'", "versionCode='2100000001'"),
        ):
            with self.subTest(text=text), self.assertRaises(ValueError):
                check(text)

    def test_network_permissions_and_malformed_permission_rejected(self):
        for line in (
            "uses-permission: name='android.permission.INTERNET'",
            "uses-permission-sdk-23: name='android.permission.INTERNET'",
            "uses-permission: invalid data",
        ):
            with self.subTest(line=line), self.assertRaisesRegex(ValueError, "permission"):
                check(VALID + line + "\n")


if __name__ == "__main__":
    unittest.main()
