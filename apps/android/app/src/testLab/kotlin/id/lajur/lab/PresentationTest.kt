package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class PresentationTest {
    @Test fun everyPanelHasAnExplicitSurfaceAndBothTitles() {
        assertEquals(178, Panel.entries.size)
        val seen = mutableSetOf<PresentationRole>()
        for (panel in Panel.entries) {
            val surface = panel.presentation(ReportKind.Spending).first
            seen += surface
            assertEquals(panel.name, panel.confirmationSurface() != null, surface == PresentationRole.Confirmation)
            for (english in listOf(true, false))
                assertTrue(panel.name, Style(false, english).title(panel).isNotBlank())
            val active = Session(panel = panel)
            assertEquals(surface.page, active.showPage())
            val policy = active.presentationPolicy()
            assertEquals(surface, policy.role)
            assertEquals(active.showPage(), policy.page)
            assertEquals(panel, policy.panel)
            assertTrue(policy.title(active, Style(false, false)).isNotBlank())
            if (policy.owner == StateOwner.LocalForm) assertTrue(policy.page || panel in editableTasks)
            val gated = active.copy(previewBeta = true)
            if (gated.betaLimit() != null) {
                assertFalse(gated.showPage())
                assertEquals(ExitRisk.NoCommit, gated.presentationPolicy().risk)
                assertEquals(ScrollOwner.Host, gated.presentationPolicy().scroll)
            }
        }
        assertEquals(PresentationRole.entries.toSet(), seen)
    }

    @Test fun allAliasesResolveAndReportsNeverInheritSheetBehavior() {
        assertEquals(31, FeatureRoute.entries.size)
        for (route in FeatureRoute.entries) {
            val next = Session(panel = Panel.Directory).openFeature(route)
            if (route.rootTab() != null) {
                assertEquals(route.rootTab(), next.tab)
                assertNull(next.panel)
            } else {
                assertEquals(route.target, next.panel)
                assertTrue(route.name, next.showPage())
            }
        }
        assertEquals(9, ReportKind.entries.size)
        for (kind in ReportKind.entries) {
            assertTrue(Session(panel = Panel.Report, report = kind).showPage())
            assertEquals(kind.presentation(), Panel.Report.presentation(kind))
        }
    }

    @Test fun policyMatrixUsesTheRuntimeResolver() {
        val s = Style(false, false)
        val rows = mutableListOf<String>()
        fun record(type: String, id: String, session: Session) {
            val panel = session.panel
            val cells = if (panel == null) {
                listOf(type, id, session.tab.name, "Tab", s.featureName(FeatureRoute.valueOf(id)),
                    "Browse", "Session", "Root", "Content", "Reset", "NoCommit", "-")
            } else {
                val policy = session.presentationPolicy()
                listOf(type, id, panel.name, policy.role.name, policy.title(session, s), policy.action.name,
                    policy.owner.name, policy.parent.name, policy.scroll.name, policy.focus.name, policy.risk.name,
                    session.copy(previewBeta=true).betaLimit()?.name ?: "-")
            }
            assertTrue(cells.all { it.isNotBlank() && '\t' !in it && '\n' !in it })
            rows += cells.joinToString("\t")
        }
        Panel.entries.forEach { record("Panel", it.name, Session(panel=it)) }
        FeatureRoute.entries.forEach { record("Menu", it.name, Session(panel=Panel.Directory).openFeature(it)) }
        ReportKind.entries.forEach { record("Laporan", it.name, Session(panel=Panel.Report, report=it)) }
        assertEquals(218, rows.distinct().size)
        System.getenv("LAJUR_AUDIT_DIR")?.let { folder ->
            val header = "Jenis\tID\tTujuan\tPeran\tJudul\tAksi\tState\tInduk\tGulir\tFokus\tRisiko keluar\tBatas beta"
            java.io.File(folder, "policy.tsv").writeText((listOf(header) + rows).joinToString("\n", postfix="\n"))
        }
    }
}
