"""Regression probes for the motion scanner, including multi-line and aliased calls."""
import unittest
from pathlib import Path
from motion import GAP, OLD, OK, scan

class MotionGuardTest(unittest.TestCase):
    def check(self, body, expected):
        rows = list(scan(Path("NewPanel.kt"), body))
        self.assertEqual(expected, [r[3] for r in rows], rows)

    def test_public_roles(self):
        self.check('Action("ok") { }\nModifier.motionClick { }', [OK, OK])
        self.check('animateFloatAsState(x, tween(Motion.ChoiceDuration))',[OK, OK])

    def test_drift(self):
        self.check('import androidx.compose.animation.core.tween as custom\ncustom(\n  240\n)',[OLD])
        self.check('tween(Motion.ChoiceDuration, delayMillis = 20)',[OLD])
        self.check('spring<Float>(stiffness=230f)',[OLD])
        self.check('fadeIn()', [OLD])
        self.check('animateFloatAsState(x)',[GAP])
        self.check('Modifier.pointerInput(Unit) {}',[GAP])
        self.check('import androidx.compose.foundation.clickable as hit\nModifier.hit { }',[GAP])
        self.check('Slider(value,{})',[GAP])
        self.check('rememberInfiniteTransition()',[OLD])
        self.check('withFrameNanos { it }',[OLD])
        self.check('class Rogue : MotionDurationScale',[OLD])
        self.check('delay(120)',[OLD])

    def test_comments_and_strings(self):
        self.check('/* tween(20) */\nval x = "clickable()" // delay(1)',[])

if __name__ == "__main__":
    unittest.main()
