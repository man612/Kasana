"""Mutations of synthetic in-memory source copies only."""
import unittest

import check
import ui_connections as ui


class Connections(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.sources = {**check.load_sources(), 'SharedEditor': check.SHARED.read_text()}

    def test_registry(self):
        rows, errors = ui.audit(self.sources)
        self.assertFalse(errors, errors)
        self.assertEqual(len(rows), len({r[0] for r in rows}))

    def test_disconnected_slots_and_local_bypass(self):
        sources = self.sources.copy()
        for file, call in (('GarageControls', 'ActionFace('), ('Foundation', 'LajurSlot(UiPart.Label)'),
                           ('GarageAdd', 'LocalLajurUi.current.Form('), ('GarageMotion', 'LocalLajurUi.current.motion.vehicleEffects'),
                           ('SharedEditor', 'durationForDigitEntry(')):
            self.assertIn(call, sources[file])
            sources[file] = sources[file].replace(call, 'Removed') + '\n// ' + call
        sources['LocalExample'] = 'val gap = Arrangement.spacedBy(14.dp)'
        _, errors = ui.audit(sources)
        for missing in ('GarageControls.GarageAction', 'ds.label', 'GarageAdd.GarageVehicleForm',
                        'GarageMotion.garageCue', 'ds.remember-digit-roll', 'LocalExample'):
            self.assertTrue(any(missing in error for error in errors), missing)


if __name__ == "__main__":
    unittest.main()
