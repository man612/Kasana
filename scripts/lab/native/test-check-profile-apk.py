"""Text-level Profile metadata regressions. These are not APK or device tests."""

import runpy
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

checks = runpy.run_path(str(Path(__file__).with_name("check-profile-apk.py")))

VALID = """<manifest xmlns:android="http://schemas.android.com/apk/res/android"
package="id.lajur.lab.profile.sample" android:versionCode="17" android:versionName="0.1.17">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36" />
  <uses-permission android:name="id.lajur.lab.profile.sample.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" />
  <application android:debuggable="false" android:allowBackup="false" android:usesCleartextTraffic="false">
    <profileable android:shell="true" />
  </application>
</manifest>"""


class ProfileChecks(unittest.TestCase):
    def test_update_requires_a_stable_identity_and_strictly_higher_code(self):
        old = dict(package=checks["PACKAGE"]["stable"], version=20261217, certificate="a" * 64)
        new = dict(old, version=20261218)
        check = checks["check_update"]
        check(old, new)
        for change in (dict(version=20261217), dict(version=20261216), dict(version=2100000001),
                       dict(version=True), dict(certificate="b" * 64), dict(certificate=""),
                       dict(package=checks["PACKAGE"]["sample"])):
            with self.subTest(change=change), self.assertRaises(ValueError):
                check(old, dict(new, **change))
        with self.assertRaises(ValueError):
            check(dict(old, package=checks["PACKAGE"]["sample"]), new)

    def test_actual_predecessor_must_match_declared_history(self):
        old = VALID.replace(".profile.sample", ".profile")
        candidate = ET.fromstring(old.replace('versionCode="17"', 'versionCode="18"').replace("0.1.17", "0.1.18"))
        verify = checks["verify_pair"]
        verify(ET.fromstring(old), candidate, 17, "a"*64, "a"*64)
        for xml, code, cert in ((old, 16, "a"), (old, 17, "b"), (VALID, 17, "a"),
                                (old.replace("<manifest ", '<manifest android:versionCodeMajor="1" '), 17, "a")):
            with self.subTest(code=code, cert=cert), self.assertRaises(ValueError):
                verify(ET.fromstring(xml), candidate, code, cert*64, "a"*64)

    def test_update_refuses_split_shared_identity_and_ambiguous_versions(self):
        old = VALID.replace(".profile.sample", ".profile")
        new = old.replace('versionCode="17"', 'versionCode="18"').replace("0.1.17", "0.1.18")
        verify = checks["verify_pair"]
        for attr in ('split="config.en"', 'android:sharedUserId="other"'):
            for previous, proposed in ((old.replace("<manifest ", f"<manifest {attr} "), new),
                                       (old, new.replace("<manifest ", f"<manifest {attr} "))):
                with self.subTest(attr=attr), self.assertRaises(ValueError):
                    verify(ET.fromstring(previous), ET.fromstring(proposed), 17, "a"*64, "a"*64)
        for code in ("+18", "018", " 18", "١٨", "2100000001"):
            with self.subTest(code=code), self.assertRaises(ValueError):
                verify(ET.fromstring(old), ET.fromstring(new.replace('versionCode="18"', f'versionCode="{code}"')),
                       17, "a"*64, "a"*64)

    def test_both_versions_must_be_standalone_offline_and_installable(self):
        old = VALID.replace(".profile.sample", ".profile")
        new = old.replace('versionCode="17"', 'versionCode="18"').replace("0.1.17", "0.1.18")
        verify = checks["verify_pair"]
        verify(ET.fromstring(old), ET.fromstring(new), 17, "a"*64, "a"*64)
        for tag, attr in (
            ("application", 'android:testOnly="true"'),
            ("application", 'android:enabled="false"'),
            ("manifest", 'android:requiredSplitTypes="abi"'),
            ("manifest", 'android:isFeatureSplit="true"'),
            ("manifest", 'android:isSplitRequired="true"'),
            ("manifest", 'configForSplit="feature"'),
        ):
            for side in range(2):
                pair = [old, new]
                pair[side] = pair[side].replace(f"<{tag} ", f"<{tag} {attr} ")
                with self.subTest(side=side, attr=attr), self.assertRaises(ValueError):
                    verify(ET.fromstring(pair[0]), ET.fromstring(pair[1]), 17, "a"*64, "a"*64)
        online = old.replace(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", ".INTERNET")
        with self.assertRaisesRegex(ValueError, "permission"):
            verify(ET.fromstring(online), ET.fromstring(new), 17, "a"*64, "a"*64)

    def test_sample_and_stable_separate_ids(self):
        manifest = checks["verify_manifest"]
        self.assertEqual(manifest(ET.fromstring(VALID), "sample", 17), checks["PACKAGE"]["sample"])
        stable = VALID.replace(".profile.sample", ".profile")
        self.assertEqual(manifest(ET.fromstring(stable), "stable", 17), checks["PACKAGE"]["stable"])
        with self.assertRaisesRegex(ValueError, "package"):
            manifest(ET.fromstring(VALID), "stable", 17)

    def test_omission_of_debuggable_uses_platform_false(self):
        implicit_false = VALID.replace(' android:debuggable="false"', '')
        checks["verify_manifest"](ET.fromstring(implicit_false), "sample", 17)

    def test_reject_manifest_unsafe_flags(self):
        for name in ("debuggable", "allowBackup", "usesCleartextTraffic"):
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, name):
                modified = VALID.replace(f'android:{name}="false"', f'android:{name}="true"')
                checks["verify_manifest"](ET.fromstring(modified), "sample", 17)

    def test_reject_permissions_wrong_channel_sdk_or_version(self):
        for text in (
            VALID.replace(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", ".INTERNET"),
            VALID.replace("<uses-sdk", '<uses-permission-sdk-23 android:name="android.permission.INTERNET" /><uses-sdk'),
            VALID.replace('android:shell="true"', 'android:shell="false"'),
            VALID.replace('android:targetSdkVersion="36"', 'android:targetSdkVersion="35"'),
            VALID.replace('android:minSdkVersion="26"', 'android:minSdkVersion="25"'),
            VALID.replace('android:versionCode="17"', 'android:versionCode="18"'),
        ):
            with self.subTest(text=text), self.assertRaises(ValueError):
                checks["verify_manifest"](ET.fromstring(text), "sample", 17)

    def test_debug_cannot_enable_profile_overlay(self):
        leaked = VALID.replace(".profile.sample", "")
        with self.assertRaisesRegex(ValueError, "escaped"):
            checks["verify_debug_is_not_profileable"](ET.fromstring(leaked))
        clean = leaked.replace('<profileable android:shell="true" />', "")
        checks["verify_debug_is_not_profileable"](ET.fromstring(clean))

    def test_r8_requires_real_mapping_for_lab_class(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory, "mapping.txt")
            path.write_text("# compiler: R8\nid.lajur.lab.Ledger -> a.a:\n")
            self.assertEqual(checks["verify_r8_mapping"](path), 1)
            for text in (
                "id.lajur.lab.Ledger -> a.a:\n",
                "# compiler: R8\nsome.library.Value -> a.a:\n",
                "# compiler: R8\nid.lajur.lab.Ledger -> id.lajur.lab.Ledger:\n",
            ):
                with self.subTest(text=text), self.assertRaisesRegex(ValueError, "optimization"):
                    path.write_text(text)
                    checks["verify_r8_mapping"](path)


if __name__ == "__main__":
    unittest.main()
