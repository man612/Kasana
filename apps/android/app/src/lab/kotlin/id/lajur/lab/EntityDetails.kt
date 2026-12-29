package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import id.lajur.mobile.checkedSum
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal fun Ledger.entityNet(rows:List<Entry>)=rows.filter{it.isCashFlow}.fold(0L){sum,row->
    checkedSum(sum,refundIndex.net(row).signed)
}

@Composable
internal fun ProgressAmount(label:String,value:Long,limit:Long?,tone:androidx.compose.ui.graphics.Color){
    val s=style
    Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)){
            Label(label,13,color=s.muted)
            FittedRollingMoney(value,27)
        }
        if(!s.masked && limit!=null && limit>0)ShareRing(value,limit,Modifier.size(68.dp),tone)
    }
}

@Composable
internal fun EntityDetails(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val id = session.selectedEntityId
    when(session.panel) {
        Panel.GoalDetail -> {
            val goal = ledger.catalog.goals.firstOrNull { it.id == id } ?: return
            val saved = ledger.goalValue(goal)
            RevealItem(0) { Card {
                PanelHeading(LajurGlyph.Target,goal.name,s.goalStatus(goal.status),pigment(goal.color))
                ProgressAmount(s("Terkumpul","Saved"),saved,goal.target,pigment(goal.color))
                ValuePair(s.money(goal.target)){Label(s("Target","Target"),13,color=s.muted)}
                ValuePair(s.money((goal.target-saved).coerceAtLeast(0L))){Label(s("Kekurangan","Remaining"),13,true)}
                goal.plannedMonthly?.let{ValuePair(s.money(it)){Label(s("Per bulan","Monthly"),13,color=s.muted)}}
                ValuePair(ledger.goalDateLabel(goal,s)){Label(s("Tanggal target","Target date"),13,color=s.muted)}
            } }
            var page by rememberReading("EntityDetails.goal",goal.id){mutableIntStateOf(0)}
            ChoiceSegments(listOf(s("Akun","Accounts"),s("Simulasi","Simulate"),s("Kelola","Manage")),page,
                tag={if(it==1)"goal-scenario" else "goal-tab-"+it},role=androidx.compose.ui.semantics.Role.Tab){page=it}
            when(page){
                0->{
                    if(goal.shares.isEmpty())Card{
                        Label(s("Belum ada akun untuk tujuan ini","No accounts linked yet"),16,true)
                        Label(s("Pilih akun dan tentukan bagian saldo yang ingin disisihkan.","Pick accounts and set their contribution."),13,color=s.muted)
                        Action(s("Pilih akun","Choose accounts"),Modifier.fillMaxWidth().testTag("goal-allocate"),true,!session.saving){
                            model.update{copy(panel=Panel.GoalEdit,goalIssue=null)}
                        }
                    }else{
                        Label(s("Alokasi akun","Account allocations")+" · "+goal.shares.size,16,true)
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
                    }
                }
                1->if(goal.status==GoalStatus.Archived){
                    Label(s("Pulihkan tujuan di Kelola untuk mencoba simulasi.","Restore the goal in Manage to run a simulation."),14,color=s.muted)
                }else{
                    GoalScenario(ledger,goal,model)
                    HoldingReview(ledger,goal)
                }
                else->GoalActions(goal,session,model)
            }
        }
        Panel.PayeeDetail -> {
            val payee=ledger.catalog.payees.firstOrNull { it.id==id } ?: return
            val entries=remember(ledger,id) { ledger.entries.filter { it.payeeId==payee.id } }
            RevealItem(0) { Card {
                PanelHeading(LajurGlyph.Person,payee.name,tone=pigment(payee.color))
                Label(s("Arus kas bersih", "Net cash flow"),12,color=s.muted)
                FittedRollingMoney(remember(ledger,id) { ledger.entityNet(entries) },28,signed=true)
                Label(entries.size.toString()+s(" transaksi", " transactions"),12,color=s.muted)
                Label(s.payeeMode(payee.categoryMode),13,color=s.muted)
                payee.categoryId?.let { cid -> ledger.categories.firstOrNull { it.id==cid }?.let { c ->
                    Label(s("Kategori bawaan: ", "Default category: ")+c.name,13)
                } }
            } }
            var manage by rememberReading("EntityDetails.payee",id){mutableStateOf(false)}
            ChoiceSegments(listOf(s("Transaksi","Entries"),s("Kelola","Manage")),if(manage)1 else 0,
                tag={if(it==0)"payee-entries" else "payee-manage"},role=androidx.compose.ui.semantics.Role.Tab){manage=it==1}
            if(manage){
                CatalogGroup {
                    CatalogRow(s("Ubah penerima", "Edit payee"),glyph=LajurGlyph.Gear,modifier=Modifier.testTag("edit-payee"),
                        open={model.openMetadata(MetadataKind.Payee,id=payee.id)})
                    SheetRule()
                    CatalogRow(s("Kelola alias", "Manage aliases"),payee.aliases.size.toString(),glyph=LajurGlyph.Link,modifier=Modifier.testTag("payee-aliases"),
                        open={model.openMetadata(MetadataKind.Payee,Panel.MetadataAlias,payee.id)})
                    SheetRule()
                    CatalogRow(s("Gabungkan penerima", "Merge payee"),glyph=LajurGlyph.Group,modifier=Modifier.testTag("merge-payee"),
                        open={model.openMetadata(MetadataKind.Payee,Panel.MetadataMerge,payee.id)})
                }
                CatalogGroup {
                    CatalogRow(s("Hapus penerima", "Delete payee"),glyph=LajurGlyph.Trash,tint=s.red,modifier=Modifier.testTag("delete-payee"),
                        open={model.openMetadata(MetadataKind.Payee,Panel.MetadataDelete,payee.id)})
                }
            }else{
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    Action(s("Catat transaksi","Record entry"),Modifier.weight(1f).fillMaxHeight().testTag("payee-record"),true){
                        model.update{contextEntry(ledger,Panel.PayeeDetail)}
                    }
                    if(entries.isNotEmpty())Action(s("Buka jurnal","Open journal"),Modifier.weight(1f).fillMaxHeight().testTag("payee-journal")){
                        model.update{openJournal(JournalFilter(payeeId=payee.id))}
                    }
                }
                ExistingPayeeTags(ledger,payee,model)
                EntityHistory(entries,ledger,model,Panel.PayeeDetail)
            }
        }
        Panel.TagDetail -> {
            val tag=ledger.catalog.tags.firstOrNull{it.id==id} ?: return
            val entries=remember(ledger,id) { ledger.entries.filter { tag.id in it.tagIds } }
            RevealItem(0) { Card {
                PanelHeading(LajurGlyph.Tag,tag.name,tone=pigment(tag.color))
                Label(s("Arus kas bersih", "Net cash flow"),12,color=s.muted)
                if(tag.description.isNotBlank()) Label(tag.description,14,color=s.muted)
                FittedRollingMoney(remember(ledger,id) { ledger.entityNet(entries) },28,signed=true)
                Label(entries.size.toString()+s(" transaksi"," transactions"),12,color=s.muted)
            } }
            var manage by rememberReading("EntityDetails.tag",id){mutableStateOf(false)}
            ChoiceSegments(listOf(s("Transaksi","Entries"),s("Kelola","Manage")),if(manage)1 else 0,
                tag={if(it==0)"tag-entries" else "tag-manage"},role=androidx.compose.ui.semantics.Role.Tab){manage=it==1}
            if(manage){
                CatalogGroup {
                    CatalogRow(s("Ubah tag", "Edit tag"),glyph=LajurGlyph.Gear,modifier=Modifier.testTag("edit-tag"),
                        open={model.openMetadata(MetadataKind.Tag,id=tag.id)})
                }
                CatalogGroup {
                    if(!coreTag(tag.name)) {
                        CatalogRow(s("Hapus tag","Delete tag"),glyph=LajurGlyph.Trash,tint=s.red,modifier=Modifier.testTag("delete-tag"),
                            open={model.openMetadata(MetadataKind.Tag,Panel.MetadataDelete,tag.id)})
                    } else Label(s("Tag bawaan dilindungi.", "Built-in tag is protected."),12,color=s.muted,
                        modifier=Modifier.padding(LajurSpacing.item))
                }
            }else{
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    Action(s("Catat transaksi","Record entry"),Modifier.weight(1f).fillMaxHeight().testTag("tag-record"),true){
                        model.update{contextEntry(ledger,Panel.TagDetail)}
                    }
                    if(entries.isNotEmpty())Action(s("Buka jurnal","Open journal"),Modifier.weight(1f).fillMaxHeight().testTag("tag-journal")){
                        model.update{openJournal(JournalFilter(tagId=tag.id))}
                    }
                }
                TagAlertPanel(session,ledger,tag,model)
                EntityHistory(entries,ledger,model,Panel.TagDetail)
            }
        }
        else -> Unit
    }
}

@Composable
private fun EntityHistory(rows: List<Entry>, ledger: Ledger, model: LabModel, panel: Panel) {
    val s = style
    if(rows.isEmpty())Label(s("Belum ada transaksi.","No transactions yet."),14,color=s.muted)
    var page by rememberReading("EntityHistory.page",rows) { mutableIntStateOf(0) }

    val size = 12
    val start = page.coerceAtMost((rows.lastIndex/size).coerceAtLeast(0)) * size
    val pageRows=rows.drop(start).take(size)
    if(pageRows.isNotEmpty()) ReceiptStack(pageRows,ledger.asOf) { _,row ->
        EntryLine(row,model,panel,ledger.refundIndex,slip=true)
    }
    if (rows.size > size) {
        Label((start+1).toString()+"–"+minOf(start+size,rows.size)+" / "+rows.size,12,color=s.muted)
        Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
            Action(s("Sebelumnya","Previous"),Modifier.weight(1f).testTag("history-prev"),
                enabled=page>0) { page=(page-1).coerceAtLeast(0) }
            Action(s("Berikutnya","Next"),Modifier.weight(1f).testTag("history-next"),
                enabled=start+size<rows.size) { page=(page+1).coerceAtMost(rows.lastIndex/size) }
        }
    }
}
