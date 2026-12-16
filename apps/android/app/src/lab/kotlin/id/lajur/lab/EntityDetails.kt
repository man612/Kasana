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
                goal.plannedMonthly?.let{Label(s("Rencana per bulan: ","Monthly plan: ")+s.money(it),13)}
                Label(s.goalStatus(goal.status),12,color=s.muted)
                Label(s("Tanggal target: ", "Target date: ") + ledger.goalDateLabel(goal,s), 12, color = s.muted)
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
                        CatalogRow(a.name, share.fixedAmount?.let { s.money(it)+" · "+s("nominal tetap","fixed") } ?: (share.percentText+"%"), ledger.goalContribution(goal,share), glyph=LajurGlyph.Wallet,
                            open={model.update { copy(panel=Panel.AccountDetail, selectedAccountId=a.id) }})
                    }
                }
            } }
            RevealItem(3) { GoalActions(goal,session,model) }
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
            val entries=ledger.entries.filter { e -> e.isCashFlow && e.date>=tracker.start && e.date<=tracker.end &&
                e.categoryAllocations().any { it.first.id in tracker.categoryIds } }
            RevealItem(1) { Label(s("Transaksi terkait", "Related transactions"),17,true) }
            entries.forEachIndexed { i,e -> RevealItem(i+2) { Column { EntryLine(e, model, Panel.TrackerDetail); Hairline() } } }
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
            RevealItem(1) { Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                CatalogGroup {
                    CatalogRow(s("Ubah penerima", "Edit payee"),glyph=LajurGlyph.Gear,modifier=Modifier.testTag("edit-payee"),
                        open={model.openMetadata(MetadataKind.Payee,id=payee.id)})
                    SheetRule()
                    CatalogRow(s("Kelola alias", "Manage aliases"),payee.aliases.size.toString(),glyph=LajurGlyph.Link,modifier=Modifier.testTag("payee-aliases"),
                        open={model.openMetadata(MetadataKind.Payee,Panel.MetadataAlias,payee.id)})
                    SheetRule()
                    CatalogRow(s("Gabungkan penerima", "Merge payee"),glyph=LajurGlyph.Group,modifier=Modifier.testTag("merge-payee"),
                        open={model.openMetadata(MetadataKind.Payee,Panel.MetadataMerge,payee.id)})
                    SheetRule()
                    CatalogRow(s("Hapus penerima", "Delete payee"),glyph=LajurGlyph.Trash,modifier=Modifier.testTag("delete-payee"),
                        open={model.openMetadata(MetadataKind.Payee,Panel.MetadataDelete,payee.id)})
                }
                Action(s("Buka di jurnal", "Open in journal"),Modifier.fillMaxWidth(),true) {
                    model.update { copy(panel=null, tab=Tab.Journal, filter="", filters=JournalFilter(payeeId=payee.id)) }
                }
            } }
            entries.forEachIndexed { i,e -> RevealItem(i+2) { Column { EntryLine(e,model,Panel.PayeeDetail); Hairline() } } }
        }
        Panel.TagDetail -> {
            val tag=ledger.catalog.tags.firstOrNull{it.id==id} ?: return
            val entries=ledger.entries.filter { tag.id in it.tagIds }
            RevealItem(0) { Card {
                Label(tag.name,20,true,pigment(tag.color))
                if(tag.description.isNotBlank()) Label(tag.description,14,color=s.muted)
                RollingMoney(entries.sumOf { it.signed },28,signed=true)
                Label(entries.size.toString()+s(" transaksi"," transactions"),12,color=s.muted)
            } }
            RevealItem(1) { Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                CatalogGroup {
                    CatalogRow(s("Ubah tag", "Edit tag"),glyph=LajurGlyph.Gear,modifier=Modifier.testTag("edit-tag"),
                        open={model.openMetadata(MetadataKind.Tag,id=tag.id)})
                    if(!coreTag(tag.name)) {
                        SheetRule()
                        CatalogRow(s("Hapus tag","Delete tag"),glyph=LajurGlyph.Trash,modifier=Modifier.testTag("delete-tag"),
                            open={model.openMetadata(MetadataKind.Tag,Panel.MetadataDelete,tag.id)})
                    } else Label(s("Tag bawaan dilindungi.", "Built-in tag is protected."),12,color=s.muted,
                        modifier=Modifier.padding(12.dp))
                }
                Action(s("Buka di jurnal","Open in journal"),Modifier.fillMaxWidth(),true) {
                    model.update { copy(panel=null,tab=Tab.Journal,filter="",filters=JournalFilter(tagId=tag.id)) }
                }
            } }
            entries.forEachIndexed { i,e -> RevealItem(i+2) { Column { EntryLine(e,model,Panel.TagDetail); Hairline() } } }
        }
        else -> Unit
    }
}
