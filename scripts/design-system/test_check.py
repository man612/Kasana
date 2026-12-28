"""Negative examples use in-memory copies. Do not modify a checkout."""
import unittest
from check import checks, load_sources, THEME, DOC, REGISTRY_ROW, read_lock


class GuardTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.source = load_sources()

    def test_regressions(self):
        for file, old, new in [
            (THEME, '0xff000000', '0xff010101'),
            ('DisplayPreferences', '0xff7046b0', '0xff000000'),
            ('Session', 'opticalPreview: Boolean = true', 'opticalPreview: Boolean = false'),
            ('MainActivity', 'LocalGlassSource provides null', 'LocalGlassSource provides glass'),
            ('Dock', 'floatingControl(ControlRole.Add,', 'floatingControl(ControlRole.Close,'),
            ('ui/dashboard/DashboardCards', 'Panel.Trend', 'Panel.Directory'),
            ('ui/dashboard/DashboardCards', 'ChoiceChevron()', 'Trend(month, Modifier)'),
            ('BalanceInspector', 'Trend(', 'Placeholder('),
            ('JournalControls', 'LajurIconButton(', 'IconButton('),
            ('designsystem/components/Actions', '.controlFace(background)', '.lensedGlass(source)'),
        ]:
            with self.subTest(file=file):
                self.assertIn(old, self.source[file])
                changed = self.source[file].replace(old, new)
                self.assertTrue(checks({**self.source, file: changed}))

    def test_new_feature_cannot_bypass_roles(self):
        for raw in ['Color(0xffabcd00)', 'Modifier.clickable {}', 'tween(180)', 'spring(.8f, 10f)']:
            with self.subTest(raw=raw):
                self.assertTrue(checks({**self.source, 'Example': raw}))

    def test_baseline_passes(self):
        self.assertEqual(checks(self.source), [])

    def test_doc_and_code_cannot_change_palette_together(self):
        doc = (DOC / "palette.md").read_text().replace("#000000", "#010101")
        changed = {**self.source, THEME: self.source[THEME].replace("0xff000000", "0xff010101")}
        self.assertTrue(any("Locked palette baseline" in msg for msg in checks(changed, palette=doc)))

    def test_named_color_and_alias_bypass(self):
        for raw in ["Color.Red", "Color . White", "import androidx.compose.ui.graphics.Color as Ink\nInk.Red",
                    "import androidx.compose.material3.Button as LocalAction\nLocalAction({})"]:
            with self.subTest(raw=raw):
                self.assertTrue(checks({**self.source, "Example": raw}))
        self.assertEqual(checks({**self.source, "Mechanics": "Color.Transparent; Color.Unspecified"}), [])

    def test_registry_identity_and_story_lock(self):
        registry = (DOC / "components.md").read_text()
        row = REGISTRY_ROW.search(registry).group()
        for candidate in [registry.replace(row + "\n", "", 1),
                          registry + row + "\n",
                          registry.replace("ds.style", "ds.replacement", 1),
                          registry.replace("dark-light,contrast,locale", "dark-light,locale", 1)]:
            with self.subTest(candidate=candidate[:50]):
                self.assertTrue(checks(self.source, registry=candidate))
        bad_profile = registry.replace("inherit / precise", "unknown / precise", 1)
        self.assertTrue(any("unknown material/motion" in msg for msg in checks(self.source, registry=bad_profile)))

    def test_decision_and_symbol_drift(self):
        doc = (DOC / "decisions.md").read_text().replace("| LL-07A |", "| LL-71 |")
        self.assertTrue(any("decision ID" in msg for msg in checks(self.source, decisions=doc)))
        changed = {**self.source, "designsystem/components/IconButton":
                   self.source["designsystem/components/IconButton"].replace("fun LajurIconButton", "fun NewIconButton")}
        self.assertTrue(any("Orphaned contract" in msg for msg in checks(changed)))

    def test_story_baseline_not_count_threshold(self):
        lock = read_lock()
        self.assertEqual(len(lock["families"]), 61)
        actual = REGISTRY_ROW.findall((DOC / "components.md").read_text())
        story_ids = {f"{family}/{story}" for family, *_, suffixes in actual for story in suffixes.split(",")}
        self.assertEqual(len(story_ids), 204)


if __name__ == '__main__':
    unittest.main()
