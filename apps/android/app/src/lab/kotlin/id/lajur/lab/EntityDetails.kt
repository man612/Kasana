package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import id.lajur.mobile.checkedSum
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
            RevealItem(0) { Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                    val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f,1.6f)
                    ShareRing(saved,goal.target,Modifier.size((64*scale).dp),pigment(goal.color))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                        Label(goal.name,17,true)
                        Label(s.goalStatus(goal.status),12,color=s.muted)
                    }
                }
                Column {
                    Label(s("Terkumpul", "Saved"), 12, color = s.muted)
                    FittedRollingMoney(saved, 34)
                }
                ValuePair(s.money(goal.target)){Label(s("Target","Target"),13,color=s.muted)}
                goal.plannedMonthly?.let{ValuePair(s.money(it)){Label(s("Per bulan","Monthly"),13,color=s.muted)}}
                ValuePair(ledger.goalDateLabel(goal,s)){Label(s("Tanggal target","Target date"),13,color=s.muted)}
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
            GoalScenario(ledger,goal,model)
            HoldingReview(ledger,goal)
            RevealItem(2) { Column {
                Label(s("Alokasi akun", "Account allocations"), 17, true)
                Spacer(Modifier.height(8.dp))
                CatalogGroup {
                    goal.shares.forEachIndexed { i, share ->
                        val a=ledger.accounts.single { it.id==share.accountId }
                        if(i>0) SheetRule()
                        CatalogRow(a.name, share.fixedAmount?.let { s.money(it)+" · "+s("nominal tetap","fixed") } ?: (share.percentText+"%"), ledger.goalContribution(goal,share), glyph=LajurGlyph.Wallet,
                            account=a,modifier=Modifier.testTag("goal-account-"+a.id),
                            open={model.update {
                                if (panel == Panel.GoalDetail && selectedEntityId == goal.id && this.ledger === ledger)
                                    copy(panel=Panel.AccountDetail, selectedAccountId=a.id, accountGoalId=goal.id, groupReturnId=null)
                                else this
                            }})
                    }
                }
            } }
            RevealItem(3) { GoalActions(goal,session,model) }
        }
        Panel.PayeeDetail -> {
            val payee=ledger.catalog.payees.firstOrNull { it.id==id } ?: return
            val entries=remember(ledger,id) { ledger.entries.filter { it.payeeId==payee.id } }
            RevealItem(0) { Card {
                Label(payee.name,20,true)
                Label(s("Arus kas bersih", "Net cash flow"),12,color=s.muted)
                RollingMoney(remember(ledger,id) { entries.filter { it.isCashFlow }.fold(0L) { sum,row -> checkedSum(sum,ledger.refundIndex.net(row).signed) } },28,signed=true)
                Label(entries.size.toString()+s(" transaksi", " transactions"),12,color=s.muted)
                Label(s.payeeMode(payee.categoryMode),13,color=s.muted)
                payee.categoryId?.let { cid -> ledger.categories.firstOrNull { it.id==cid }?.let { c ->
                    Label(s("Kategori bawaan: ", "Default category: ")+c.name,13)
                } }
            } }
            RevealItem(1) { Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                CatalogGroup {
                    CatalogRow(s("Catat transaksi", "Record transaction"), glyph = LajurGlyph.Plus,
                        modifier = Modifier.testTag("payee-record"), open = { model.update { contextEntry(ledger, Panel.PayeeDetail) } })
                    SheetRule()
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
            ExistingPayeeTags(ledger,payee,model)
            EntityHistory(entries,ledger,model,Panel.PayeeDetail)
        }
        Panel.TagDetail -> {
            val tag=ledger.catalog.tags.firstOrNull{it.id==id} ?: return
            val entries=remember(ledger,id) { ledger.entries.filter { tag.id in it.tagIds } }
            RevealItem(0) { Card {
                Label(tag.name,20,true,pigment(tag.color))
                if(tag.description.isNotBlank()) Label(tag.description,14,color=s.muted)
                RollingMoney(remember(ledger,id) { entries.filter { it.isCashFlow }.fold(0L) { sum,row -> checkedSum(sum,ledger.refundIndex.net(row).signed) } },28,signed=true)
                Label(entries.size.toString()+s(" transaksi"," transactions"),12,color=s.muted)
            } }
            RevealItem(1) { Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                CatalogGroup {
                    CatalogRow(s("Catat transaksi", "Record transaction"), glyph = LajurGlyph.Plus,
                        modifier = Modifier.testTag("tag-record"), open = { model.update { contextEntry(ledger, Panel.TagDetail) } })
                    SheetRule()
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
            TagAlertPanel(session,ledger,tag,model)
            EntityHistory(entries,ledger,model,Panel.TagDetail)
        }
        else -> Unit
    }
}

@Composable
private fun EntityHistory(rows: List<Entry>, ledger: Ledger, model: LabModel, panel: Panel) {
    val s = style
    var page by remember(rows) { mutableIntStateOf(0) }
    val size = 12
    val start = page * size
    val pageRows=rows.drop(start).take(size)
    if(pageRows.isNotEmpty()) CatalogGroup {
        pageRows.forEachIndexed { index,row ->
            key(row.id) {
                if(index>0) Box(Modifier.padding(start=68.dp,end=LajurSpacing.inset)){ Hairline() }
                Box(Modifier.padding(horizontal=LajurSpacing.inset)) {
                    EntryLine(row,model,panel,ledger.refundIndex)
                }
            }
        }
    }
    if (rows.size > size) {
        Label((start+1).toString()+"–"+minOf(start+size,rows.size)+" / "+rows.size,12,color=s.muted)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Action(s("Sebelumnya","Previous"),Modifier.weight(1f).testTag("history-prev"),
                enabled=page>0) { page=(page-1).coerceAtLeast(0) }
            Action(s("Berikutnya","Next"),Modifier.weight(1f).testTag("history-next"),
                enabled=start+size<rows.size) { page=(page+1).coerceAtMost(rows.lastIndex/size) }
        }
    }
}
