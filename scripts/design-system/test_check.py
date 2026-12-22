"""Negative examples use in-memory copies. Do not modify a checkout."""
import unittest
from check import checks, load_sources, THEME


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


if __name__ == '__main__':
    unittest.main()
