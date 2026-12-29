package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.UUID

@Composable
internal fun TransactionGroupPanel(session:Session,ledger:Ledger,model:LabModel) {
    val s=style
    val group=ledger.catalog.groups.firstOrNull{it.id==session.selectedGroupId}
    val available=!session.saving
    fun navigate(panel:Panel,id:String?=group?.id) = model.update {copy(panel=panel,selectedGroupId=id,groupIssue=null)}
    when(session.panel) {
        Panel.Groups -> {
            var query by rememberReading("TransactionGroupPanel.query"){mutableStateOf("")}
            var order by rememberReading("TransactionGroupPanel.order"){mutableIntStateOf(0)}
            var ordering by rememberReading("TransactionGroupPanel.ordering"){mutableStateOf(false)}
            androidx.activity.compose.BackHandler(ordering){ordering=false}
            val sortOptions=listOf(s("Terbaru","Newest"),s("Terlama","Oldest"),s("Nama A–Z","Name A–Z"),
                s("Nama Z–A","Name Z–A"),s("Nominal terbesar","Highest amount"),s("Nominal terkecil","Lowest amount"))
            val sorted=remember(ledger,query,order) {
                ledger.sortedTransactionGroups(order,query)
            }
            RevealItem(0) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)){SearchEntry(query,s("Cari grup","Find group"),"group-search"){query=it.take(100)}}
                Action(s("Buat","Create"),Modifier.testTag("group-create"),true){navigate(Panel.GroupCreate,null)}
            } }
            RevealItem(1) { CatalogGroup {
                CatalogRow(s("Urutkan","Sort"),sortOptions[order],glyph=LajurGlyph.Sliders,modifier=Modifier.testTag("group-sort"),mode=RowMode.Disclosure(ordering),open={ordering=!ordering})
                MotionVisibility(ordering,follow=true){CatalogGroup(picker=true, radioGroup=true){sortOptions.forEachIndexed{i,label->
                    SheetRule();CatalogRow(label,mode=RowMode.Radio(i==order),open={order=i;ordering=false})
                }}}
            } }
            if(sorted.isEmpty()) RevealItem(2){EmptyPanel(LajurGlyph.Layers,s("Tidak ada grup transaksi","No transaction groups"),
        if(query.isNotBlank())s("Coba kata lain atau periksa pilihan tampilan.","Try another search or check the selected view.")
        else s("Satukan transaksi yang berkaitan agar mudah ditinjau.","Bring related transactions together for review."))}
            sorted.forEachIndexed{i,g->
                val rows=remember(ledger,g){ledger.groupRows(g)}
                RevealItem(i+2) {
                    CatalogGroup {CatalogRow(g.name,listOf(rows.size.toString()+" "+s("transaksi","transactions"),g.note).filter{it.isNotBlank()}.joinToString(" · "),
                        rows.groupTotal(),g.color?.let(::pigment),glyph=g.symbol.glyph,modifier=Modifier.testTag("group-row-"+g.id),
                        open={navigate(Panel.GroupDetail,g.id)})}
                }
            }
        }
        Panel.GroupDetail -> {
            if(group==null) return
            val rows=remember(ledger,group){ledger.groupRows(group)}
            RevealItem(0){Card{
                PanelHeading(group.symbol.glyph,group.name,rows.size.toString()+s(" dari 50 anggota"," of 50 members"),group.color?.let{pigment(it)} ?: symbolColor(group.symbol.glyph))
                if(group.note.isNotBlank()) Label(group.note,13,color=s.muted)
                Spacer(Modifier.height(LajurSpacing.caption))
                Label(s("Total bersih","Net total"),12,color=s.muted)
                FittedRollingMoney(rows.groupTotal(),30)
                val incoming=rows.filter{it.signed>0}.groupTotal()
                val outgoing=-rows.filter{it.signed<0}.groupTotal()
                AdaptiveMoneyPair(s("Masuk","Income"),s.money(incoming),s("Keluar","Expense"),s.money(outgoing),s.green,s.red){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                        Column(Modifier.weight(1f)){Label(s("Masuk","Income"),12,color=s.muted);FittedRollingMoney(incoming,18,s.green)}
                        Column(Modifier.weight(1f)){Label(s("Keluar","Expense"),12,color=s.muted);FittedRollingMoney(outgoing,18,s.red)}
                    }
                }
            }}
            var manage by rememberReading("TransactionGroupPanel.manage",group.id){mutableStateOf(false)}
            ChoiceSegments(listOf(s("Transaksi","Entries"),s("Kelola","Manage")),if(manage)1 else 0,
                tag={if(it==0)"group-entries" else "group-manage"},role=androidx.compose.ui.semantics.Role.Tab){manage=it==1}
            if(manage){
                Action(s("Ubah grup","Edit group"),Modifier.fillMaxWidth().testTag("group-edit"),true){navigate(Panel.GroupEdit)}
                Label(s("Pilih transaksi untuk dikeluarkan. Catatan asli tetap tersimpan.",
                    "Choose an entry to remove. Original records are kept."),14,color=s.muted)
            }else if(group.transactionIds.size<50){
                Action(s("Tambah transaksi ke grup","Add entries to group"),Modifier.fillMaxWidth().testTag("group-add"),true){navigate(Panel.GroupAdd)}
            }
            CatalogGroup{
                rows.forEachIndexed{i,row->
                    if(i>0)SheetRule()
                    CatalogRow(row.note.ifBlank{row.category.name},s.day(row.date)+" · "+row.account.name+
                        if(row.isPlanned) " · "+s("Terencana","Planned") else "",row.signed,
                        modifier=Modifier.testTag((if(manage)"group-remove-"else "group-member-")+row.id),open={
                            if(manage)model.update{copy(panel=Panel.GroupRemove,selectedGroupMemberId=row.id,groupIssue=null)}
                            else model.update{copy(panel=Panel.Receipt,receipt=row,receiptOrigin=Panel.GroupDetail)}
                        })
                }
            }
            if(manage)IntentAction(s("Bubarkan grup","Dissolve group"),Modifier.fillMaxWidth().testTag("group-delete"),
                ActionIntent.Destructive,true){navigate(Panel.GroupDelete)}
        }
        Panel.GroupCreate,Panel.GroupEdit,Panel.GroupAdd -> {
            val creating=session.panel==Panel.GroupCreate
            val adding=session.panel==Panel.GroupAdd
            val editing=session.panel==Panel.GroupEdit
            if(!creating && group==null) return
            val id=remember {group?.id ?: UUID.randomUUID().toString()}
            var name by rememberReading("TransactionGroupPanel.name"){mutableStateOf(group?.name.orEmpty())}
            var note by rememberReading("TransactionGroupPanel.note"){mutableStateOf(group?.note.orEmpty())}
            var symbol by rememberReading("TransactionGroupPanel.symbol"){mutableStateOf(group?.symbol?:GroupSymbol.Layers)}
            var color by rememberReading("TransactionGroupPanel.color"){mutableStateOf(group?.color ?: "#4384ce")}
            var selected by rememberReading("TransactionGroupPanel.selected"){mutableStateOf(emptySet<String>())}
            TrackPageChoices(name,note,symbol,color,selected)
            var query by rememberReading("TransactionGroupPanel.query.2"){mutableStateOf("")}
            var shown by remember(query){mutableIntStateOf(12)}
            val alreadyGrouped=remember(ledger){ledger.catalog.groups.flatMap{it.transactionIds}.toSet()}
            // Selection is pair-atomic, and only eligible live/planned IDs are shown.
            val candidates=remember(ledger,query){
                (ledger.entries+ledger.planned).filter{row->row.id !in alreadyGrouped &&
                    listOf(row.note,row.account.name,row.category.name,s.day(row.date)).any{it.contains(query.trim(),true)}}
            }
            val members=(group?.transactionIds?.size ?: 0)+selected.size
            FormWithPinnedAction(body={
            if(!adding) RevealItem(0){Card{
                Label(s("Nama grup","Group name"),13,true,s.muted)
                Field(name,s("Nama grup","Group name"),"group-name",caption=true){if(available)name=it.take(100)}
                Label(s("Catatan","Note"),13,true,s.muted)
                Field(note,s("Opsional","Optional"),"group-note"){if(available)note=it.take(500)}
                Palette(color,available){color=it}
                InsightFold("group-symbol",s("Ikon grup","Group icon")+" · "+s(symbol.idText,symbol.enText)){
                    for(icon in GroupSymbol.entries)CatalogRow(s(icon.idText,icon.enText),glyph=icon.glyph,mode=RowMode.Radio(symbol==icon),
                        modifier=Modifier.testTag("group-symbol-"+icon.name),open=if(available)({symbol=icon})else null)
                }
            }}
            if(!editing) {
                RevealItem(1){Card{
                    Label(if(adding && group!=null) s("Tambahkan ke ","Add to ")+group.name
                        else s("Pilih 2–50 transaksi","Select 2–50 transactions"),15,true)
                    SearchEntry(query,s("Cari transaksi","Find transactions"),"group-member-search"){query=it.take(100)}
                    Label(s("Kedua sisi transfer ikut dipilih.","Transfer legs are selected together."),12,color=s.muted)
                    if(members>=50)Label(s("Batas 50 transaksi tercapai. Lepas satu untuk menggantinya.","50 records selected. Clear one to replace it."),13,color=s.muted)
                }}
                candidates.take(shown).forEachIndexed{i,row->RevealItem(i+2){
                    val ids=remember(ledger,row){ledger.expandGroupMembers(setOf(row.id))}
                    val active=ids.all{it in selected}
                    val enabled=available&&(active || (ids.none{it in alreadyGrouped} && members+ids.count{it !in selected}<=50))
                    Row(Modifier.fillMaxWidth().heightIn(min=58.dp).testTag("group-pick-"+row.id)
                        .motionCheckbox(active,enabled){selected=if(active) selected-ids else selected+ids}
                        .clip(RoundedCornerShape(16.dp)).choiceFill(if(active)s.blue.copy(.16f) else s.field).padding(LajurSpacing.control),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
                        SelectionGlyph(active,Modifier.size(28.dp),multiple=true)
                        ValuePair(s.money(row.signed,true),Modifier.weight(1f)) {
                            Column {
                                Label(row.note.ifBlank{row.category.name},13,true)
                                Label(row.account.name+" · "+s.day(row.date)+if(row.isPlanned) " · "+s("Terencana","Planned") else "",12,color=s.muted)
                            }
                        }
                    }
                }}
                if(candidates.size>shown) Action(s("Tampilkan lainnya","Show more"),Modifier.fillMaxWidth().testTag("group-more")){shown+=12}
                if(candidates.isEmpty()) Label(s("Tidak ada transaksi yang cocok","No matching transactions"),13,color=s.muted)
            }
            },footer={
            session.groupIssue?.let{issue->Label(when(issue){
                GroupIssue.Invalid->s("Periksa data yang diisi.","Check the entered data.")
                GroupIssue.AlreadyGrouped->s("Transaksi sudah menjadi anggota grup lain.","A transaction already belongs to another group.")
                GroupIssue.Size->s("Grup harus berisi 2–50 transaksi.","Groups require 2–50 transactions.")
                GroupIssue.Dissolve->s("Grup harus dibubarkan dengan konfirmasi.","Dissolving requires confirmation.")
            },13,color=s.red)}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                if(!editing) Label("$members/50 "+s("anggota","members"),12,true,s.muted,
                    modifier=Modifier.weight(1f).testTag("group-count"))
                Action(if(adding)s("Masukkan ke grup","Add to group")else s("Simpan grup","Save group"),Modifier.weight(if(editing)1f else 1.5f).testTag("group-save"),true,
                    available&&(adding&&selected.isNotEmpty()||editing&&name.isNotBlank()||creating&&name.isNotBlank()&&selected.size>=2)){
                when {
                    creating->model.applyGroup(GroupChange.Create(id,name,note,color,selected,symbol))
                    adding->model.applyGroup(GroupChange.Add(id,selected))
                    else->model.applyGroup(GroupChange.Edit(id,name,note,color,symbol))
                }
            }
            }
            })
        }
        else -> Unit
    }
}
