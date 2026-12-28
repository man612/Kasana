import unittest

import check
import interaction


class InteractionTest(unittest.TestCase):
    def test_reject_divergent_controls(self):
        for code in ("Modifier.motionSelect(tag.id in tags) {}", "Box(Modifier.motionSelect(on,role=Role.Checkbox))",
                     "Action(label, primary = !browsing)", "Action(text, primary = selected == kind)",
                     "BasicTextField(value, edit)", "Animatable(Rect.Zero, Rect.VectorConverter)",
                     "drawChoice(s,flat,bounds)", "import androidx.compose.foundation.text.BasicTextField as OldField"):
            with self.subTest(code=code):
                self.assertTrue(interaction.deviations("Panel", code))

    def test_accept_specialized_controls_and_comments(self):
        for code in ("// BasicTextField(value, edit)", 'Label("drawChoice(s)")', "Modifier.motionCheckbox(id in ids)",
                     "Modifier.motionSelect(chosen, role=Role.Tab)", "Action(title, primary=true)",
                     "val primary = if(a==b) c else d"):
            self.assertEqual([], interaction.deviations("Panel", code))

    def test_geometry_binding_and_timing(self):
        files = check.load_sources()
        doc = (check.DOC / "motion.md").read_text()
        self.assertEqual([], interaction.validate(files, doc))
        broken = dict(files)
        broken["VehiclePanel"] = ""
        broken["Overlay"] = ""
        broken["TrackerPanels"] = ""
        issues = interaction.validate(broken, doc.replace("680", "520"))
        for token in ("VehiclePanel", "Overlay", "TrackerPanels", "SheetEnter"):
            self.assertTrue(any(token in i for i in issues))


if __name__ == "__main__":
    unittest.main()
