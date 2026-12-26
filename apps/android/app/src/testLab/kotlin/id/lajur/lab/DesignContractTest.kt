package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class DesignContractTest {
    @Test fun directoryMarksKeepTheirMeaning() {
        assertEquals(LajurGlyph.Loan,FeatureRoute.Loans.glyph())
        assertEquals(LajurGlyph.Gear,FeatureRoute.Appearance.glyph())
        assertEquals(LajurGlyph.Transfer,ReportKind.CashFlow.glyph())
        assertEquals(LajurGlyph.Dial,ReportKind.Spending.glyph())
    }

    @Test fun solidFallbackNeverReplacesTheSavedNavigationChoice() {
        for (choice in NavigationStyle.entries) {
            val session=Session(general=GeneralPrefs(navigationStyle=choice))
            val shell=session.shell()
            assertEquals(choice,shell.navigationStyle.effective(true,false))
            assertNull(choice.effective(false,false))
            assertNull(choice.effective(true,true))
            assertNull(choice.effective(shell.allowLocalOptics(connected=true),false))
            assertEquals(choice,session.shell().navigationStyle)
        }
    }

    @Test fun opticsStayIndependentOfBalanceMasking() {
        val shell = Session().shell()
        assertTrue(shell.allowLocalOptics(false))
        assertTrue(Session(walletHidden=true).shell().allowLocalOptics(false))
        assertFalse(shell.allowLocalOptics(true))
        assertFalse(shell.copy(lightweight = true).allowLocalOptics(false))
        assertFalse(shell.copy(opaqueDock = true).allowLocalOptics(false))
        assertFalse(shell.copy(opticalPreview = false).allowLocalOptics(false))
        assertFalse(Session(tuning = Tuning(solid = true)).shell().allowLocalOptics(false))
    }

    @Test fun balanceMaskRedactsFormattedValuesBeforeTheyReachLabels() {
        for (english in listOf(true,false)) {
            val s=Style(true,english,masked=true)
            assertEquals(MASKED_AMOUNT,s.money(Long.MIN_VALUE,true))
            assertEquals(MASKED_AMOUNT,s.grossMoney(Long.MAX_VALUE.toBigInteger().pow(3)))
            assertEquals(MASKED_AMOUNT,s.money(123,true))
        }
    }

    @Test fun onlySiblingsCanSampleAndFlatAlwaysWins() {
        for (role in ControlRole.entries) for (ready in listOf(false, true)) {
            assertEquals(SurfaceEffect.Solid, surfaceEffect(role, true, ready))
            val expected = when (role) {
                ControlRole.Text, ControlRole.Choice -> SurfaceEffect.Solid
                ControlRole.InlineIcon -> if (ready) SurfaceEffect.Backdrop else SurfaceEffect.Rim
                ControlRole.Dock, ControlRole.Add, ControlRole.Close, ControlRole.SheetHeader ->
                    if (ready) SurfaceEffect.Backdrop else SurfaceEffect.Solid
            }
            assertEquals(expected, surfaceEffect(role, false, ready))
        }
    }
}
