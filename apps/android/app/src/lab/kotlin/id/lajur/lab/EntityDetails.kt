package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

// Real fixture-backed detail pages. Web oracle also has create/edit, rules,
// aliases and server-backed progress history; those remain open parity gates.
@Composable
internal fun EntityDetails(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val id = session.selectedEntityId
    when(session.panel) {
        Panel.GoalDetail -> {
            val goal = ledger.catalog.goals.firstOrNull { it.id == id } ?: return
            val saved = ledger.goalValue(goal)
            RevealItem(0) { Card {
                Label(goal.name, 20, true)
                Label(s("Terkumpul", "Saved"), 12, color = s.muted)
                RollingMoney(saved, 30)
                Meter(saved, goal.target, pigment(goal.color))
                Label(s("Target ", "Target ") + s.money(goal.target), 13)
                Label(s("Tanggal target: ", "Target date: ") + s.day(goal.due) + " " + goal.due.year, 12, color = s.muted)
            } }
            RevealItem(1) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Card(Modifier.weight(1f).fillMaxHeight()) {
                        Label(s("Kekurangan", "Remaining"), 12, color = s.muted)
                        RollingMoney((goal.target-saved).coerceAtLeast(0), 18)
                    }
                    Card(Modifier.weight(1f).fillMaxHeight()) {
                        Label(s("Akun terkait", "Linked accounts"), 12, color = s.muted)
                        Label(goal.shares.size.toString(), 20, true)
                    }
                }
            }
            RevealItem(2) { Column {
                Label(s("Alokasi akun", "Account allocations"), 17, true)
                Spacer(Modifier.height(8.dp))
                CatalogGroup {
                    goal.shares.forEachIndexed { i, share ->
                        val a=ledger.accounts.single { it.id==share.accountId }
                        if(i>0) SheetRule()
                        CatalogRow(a.name, "${share.percent}%", ledger.balances[a], glyph=LajurGlyph.Wallet,
                            open={model.update { copy(panel=Panel.AccountDetail, selectedAccountId=a.id) }})
                    }
                }
            } }
        }
        Panel.TrackerDetail -> {
            val tracker=ledger.catalog.trackers.firstOrNull { it.id==id } ?: return
            val used=-ledger.netForCategories(tracker.categoryIds, tracker.start, tracker.end)
            RevealItem(0) { Card {
                Label(tracker.name,20,true)
                Label(s("Pengeluaran", "Spent"),12,color=s.muted)
                RollingMoney(used,30)
                Meter(used, tracker.limit, if(used>tracker.limit)s.red else pigment(tracker.color))
                Label(s("Batas ", "Limit ")+s.money(tracker.limit),13)
                Label(s.day(tracker.start)+" – "+s.day(tracker.end)+" "+tracker.end.year,12,color=s.muted)
            } }
            val entries=ledger.entries.filter { e -> e.transfer==null && e.date>=tracker.start && e.date<=tracker.end &&
                e.categoryAllocations().any { it.first.id in tracker.categoryIds } }
            RevealItem(1) { Label(s("Transaksi terkait", "Related transactions"),17,true) }
            entries.forEachIndexed { i,e -> RevealItem(i+2) { EntryLine(e, model, Panel.TrackerDetail); Hairline() } }
            if(entries.isEmpty()) Label(s("Belum ada transaksi dalam periode ini", "No transactions in this period"),color=s.muted)
        }
        Panel.PayeeDetail -> {
            val payee=ledger.catalog.payees.firstOrNull { it.id==id } ?: return
            val entries=ledger.entries.filter { it.payeeId==payee.id }
            RevealItem(0) { Card {
                Label(payee.name,20,true)
                Label(s("Total transaksi", "Total transactions"),12,color=s.muted)
                RollingMoney(entries.sumOf { it.signed },28,signed=true)
                Label(entries.size.toString()+s(" transaksi", " transactions"),12,color=s.muted)
                payee.categoryId?.let { cid -> ledger.categories.firstOrNull { it.id==cid }?.let { c ->
                    Label(s("Kategori bawaan: ", "Default category: ")+c.name,13)
                } }
            } }
            RevealItem(1) { Action(s("Buka di jurnal", "Open in journal"),Modifier.fillMaxWidth(),true) {
                model.update { copy(panel=null, tab=Tab.Journal, filter="", filters=JournalFilter(payeeId=payee.id)) }
            } }
            entries.forEachIndexed { i,e -> RevealItem(i+2) { EntryLine(e,model,Panel.PayeeDetail); Hairline() } }
        }
        else -> Unit
    }
}
