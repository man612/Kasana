package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class DesignContractTest {
    @Test fun localDefaultsFlowToTheWorkspaceAndPrivacyWins() {
        val shell = Session().shell()
        assertTrue(shell.allowLocalOptics(false, false))
        assertFalse(shell.allowLocalOptics(true, false))
        assertFalse(shell.allowLocalOptics(false, true))
        assertFalse(shell.copy(lightweight = true).allowLocalOptics(false, false))
        assertFalse(shell.copy(opaqueDock = true).allowLocalOptics(false, false))
        assertFalse(shell.copy(opticalPreview = false).allowLocalOptics(false, false))
        assertFalse(Session(tuning = Tuning(solid = true)).shell().allowLocalOptics(false, false))
    }

    @Test fun onlySiblingsCanSampleAndFlatAlwaysWins() {
        for (role in ControlRole.entries) for (ready in listOf(false, true)) {
            assertEquals(SurfaceEffect.Solid, surfaceEffect(role, true, ready))
            val expected = when (role) {
                ControlRole.Text, ControlRole.Choice -> SurfaceEffect.Solid
                ControlRole.InlineIcon -> SurfaceEffect.Rim
                ControlRole.Dock, ControlRole.Add, ControlRole.Close, ControlRole.SheetHeader ->
                    if (ready) SurfaceEffect.Backdrop else SurfaceEffect.Solid
            }
            assertEquals(expected, surfaceEffect(role, false, ready))
        }
    }
}
