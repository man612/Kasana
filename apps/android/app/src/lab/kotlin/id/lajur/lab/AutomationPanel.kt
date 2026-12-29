package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.graphicsLayer
import java.util.UUID

private fun Style.fieldName(f:AutoField)=when(f){
    AutoField.Note->invoke("Catatan","Note");AutoField.Merchant->invoke("Merchant (catatan)","Merchant (note)")
    AutoField.Payee->invoke("Penerima / pengirim","Payee");AutoField.Amount->invoke("Nominal","Amount")
    AutoField.Direction->invoke("Jenis transaksi","Direction");AutoField.Account->invoke("Akun","Account")
    AutoField.AccountGroup->invoke("Grup akun","Account group");AutoField.Day->invoke("Tanggal dalam bulan","Day of month")
}
private fun Style.opName(op:AutoOp)=when(op){
    AutoOp.Contains->invoke("Memuat","Contains");AutoOp.NotContains->invoke("Tidak memuat","Does not contain")
    AutoOp.Starts->invoke("Diawali","Starts with");AutoOp.Ends->invoke("Diakhiri","Ends with")
    AutoOp.Equals->invoke("Sama dengan","Equals");AutoOp.Empty->invoke("Kosong","Empty")
    AutoOp.In->invoke("Termasuk","In");AutoOp.NotIn->invoke("Tidak termasuk","Not in")
    AutoOp.AtLeast->invoke("Minimal","At least");AutoOp.AtMost->invoke("Maksimal","At most");AutoOp.Between->invoke("Di antara","Between")
}
private fun Style.actionName(a:AutoActionKind)=when(a){
    AutoActionKind.Category->invoke("Atur kategori","Set category");AutoActionKind.Tags->invoke("Tambahkan tag","Add tags")
    AutoActionKind.Payee->invoke("Atur penerima","Set payee");AutoActionKind.Note->invoke("Ubah catatan","Edit note")
}
private fun Style.noteMode(a:AutoNoteMode)=when(a){
    AutoNoteMode.Replace->invoke("Ganti","Replace");AutoNoteMode.Append->invoke("Tambahkan di akhir","Append");AutoNoteMode.Prepend->invoke("Tambahkan di awal","Prepend")
}
@Composable private fun <T> AutoChoice(picker:MutableState<String?>,title:String,value:T,options:List<T>,name:(T)->String,tag:String,change:(T)->Unit){
    val expanded=picker.value==tag
    DetailChoice(title,name(value),Modifier.testTag(tag),expanded=expanded){picker.value=if(expanded)null else tag}
    MotionVisibility(expanded,follow=true){
        CatalogGroup(picker=true, radioGroup=true){
            options.forEachIndexed{i,item->
                if(i>0)SheetRule()
                CatalogRow(name(item),modifier=Modifier.testTag("$tag-$i"),mode=RowMode.Radio(item==value),
                    open={change(item);picker.value=null})
            }
        }
    }
}
@Composable private fun AutoRefs(picker:MutableState<String?>,title:String,ids:Set<String>,options:List<Pair<String,String>>,multiple:Boolean,tag:String,change:(Set<String>)->Unit){
    val s=style
    val expanded=picker.value==tag
    var search by remember{mutableStateOf("")}
    DetailChoice(title,options.filter{it.first in ids}.joinToString(", "){it.second}.ifBlank{s("Pilih","Choose")},Modifier.testTag(tag),expanded=expanded){picker.value=if(expanded)null else tag}
    MotionVisibility(expanded,follow=true){
        Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
            SearchEntry(search,s("Cari","Search"),"$tag-search"){search=it.take(100)}
            val matches=options.filter{it.second.contains(search.trim(),true)}
            var limit by remember(search){mutableIntStateOf(12)}
            if(multiple) Label(s("Pilih hingga 20 · ","Select up to 20 · ")+ids.size+"/20",13,color=s.muted)
            if(matches.isEmpty())Label(s("Tidak ada hasil","No matches"),13,color=s.muted)
            else CatalogGroup(picker=true){
                matches.take(limit).forEachIndexed{i,item->
                    if(i>0)SheetRule()
                    val checked=item.first in ids
                    CatalogRow(item.second,mode=RowMode.choice(checked, multiple = multiple),modifier=Modifier.testTag("$tag-"+item.first),
                        open=if(multiple && !checked && ids.size>=20)null else ({
                            if(!multiple){change(setOf(item.first));picker.value=null}
                            else change(if(checked)ids-item.first else ids+item.first)
                        }))
                }
                if(matches.size>limit)Action(s("Tampilkan lagi","Show more"),Modifier.fillMaxWidth().testTag("$tag-more")){limit+=12}
            }
            if(multiple)Action(s("Selesai · ","Done · ")+ids.size,Modifier.fillMaxWidth().testTag("$tag-done")){
                picker.value=null
            }
        }
    }
}
@Composable private fun ConditionForm(picker:MutableState<String?>,c:AutoCondition,index:Int,ledger:Ledger,change:(AutoCondition)->Unit): Unit = LajurSlot(UiPart.Form) {
    val s=style;val tag="auto-c-$index"
    AutoChoice(picker,s("Bidang","Field"),c.field,AutoField.entries,s::fieldName,"$tag-field"){change(conditionFor(it))}
    AutoChoice(picker,s("Operator","Operator"),c.op,c.field.operators(),s::opName,"$tag-op"){change(c.copy(op=it))}
    when(c.field){
        AutoField.Note,AutoField.Merchant->if(c.op!=AutoOp.Empty)Field(c.text,s("Kata kunci, pisahkan koma","Keywords, comma separated"),"$tag-text"){change(c.copy(text=it.take(1300)))}
        AutoField.Payee,AutoField.Account,AutoField.AccountGroup->{
            val refs=when(c.field){
                AutoField.Payee->ledger.catalog.payees.map{it.id to it.name}
                AutoField.Account->ledger.accounts.map{it.id to it.name}
                else->ledger.catalog.accountGroups.map{it.id to it.name}
            }
            AutoRefs(picker,s("Pilihan","Choices"),c.ids,refs,true,"$tag-refs"){change(c.copy(ids=it))}
        }
        AutoField.Amount,AutoField.Day->{
            if(c.field==AutoField.Amount)Label("IDR",12,color=s.muted)
            if(c.op!=AutoOp.AtMost)Field(c.lower,if(c.op==AutoOp.Equals)s("Nilai","Value")else s("Minimum","Minimum"),"$tag-low",c.field==AutoField.Amount,17){change(c.copy(lower=it))}
            if(c.op in listOf(AutoOp.AtMost,AutoOp.Between))Field(c.upper,s("Maksimum","Maximum"),"$tag-high",c.field==AutoField.Amount,17){change(c.copy(upper=it))}
        }
        AutoField.Direction->AutoChoice(picker,s("Jenis","Direction"),c.direction,listOf(Kind.Expense,Kind.Income),
            {if(it==Kind.Income)s("Pemasukan","Income")else s("Pengeluaran","Expense")},"$tag-direction"){change(c.copy(direction=it))}
    }
}
@Composable private fun ActionForm(picker:MutableState<String?>,a:AutoAction,index:Int,ledger:Ledger,options:List<AutoActionKind>,change:(AutoAction)->Unit): Unit = LajurSlot(UiPart.Form) {
    val s=style;val tag="auto-a-$index"
    AutoChoice(picker,s("Aksi","Action"),a.kind,options,s::actionName,"$tag-kind"){change(AutoAction(it))}
    if(a.kind==AutoActionKind.Note){
        AutoChoice(picker,s("Cara mengubah","Mode"),a.mode,AutoNoteMode.entries,s::noteMode,"$tag-mode"){change(a.copy(mode=it))}
        Field(a.note,s("Catatan baru","New note"),"$tag-note"){change(a.copy(note=it.take(200)))}
    }else{
        val refs=when(a.kind){
            AutoActionKind.Category->ledger.categories.filterNot{it.protected}.map{it.id to it.name}
            AutoActionKind.Tags->ledger.catalog.tags.map{it.id to it.name}
            AutoActionKind.Payee->ledger.catalog.payees.map{it.id to it.name}
            else->emptyList()
        }
        AutoRefs(picker,s("Pilihan","Choices"),a.ids,refs,a.kind==AutoActionKind.Tags,"$tag-refs"){change(a.copy(ids=it))}
    }
}
@Composable internal fun AutomationPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    fun mutate(change:Ledger.()->Ledger,close:Boolean=false)=model.update{
        val current=this.ledger?:return@update this
        runCatching{current.change()}.fold(onSuccess={next->
            (if(close)closeAutomationDetail()else this).copy(ledger=next,undoLedger=null,saved=false,autoError=false,autoResult=null)
        },onFailure={copy(autoError=true)})
    }
    fun edit(change:AutoRule.()->AutoRule)=model.update{
        val r=autoDraft?:return@update this
        copy(autoDraft=r.change(),autoPreview=null,autoError=false)
    }
    when(session.panel){
        Panel.Automations->{
            RevealItem(0){Card{
                PanelHeading(LajurGlyph.Repeat,s("Aturan impor","Import rules"),
                    s("CSV dan OFX · urut dari atas","CSV and OFX · top to bottom"))
                val rules=ledger.catalog.automations
                if(rules.isNotEmpty()) Label(s("Aktif · ","Active · ")+rules.count{it.enabled&&!it.paused}+" / "+rules.size,14,true)
                Label(s("Transaksi manual dan transfer tidak diubah.","Manual transactions and transfers stay unchanged."),12,color=s.muted)
                Action(s("Buat aturan","Create rule"),Modifier.fillMaxWidth().testTag("auto-create"),true,ledger.catalog.automations.size<100){
                    model.update{editAutomation(AutoRule(UUID.randomUUID().toString()))}
                }
            }}
            RulePriority(ledger)
            session.autoResult?.let{(applied,skipped)->Card{
                Label(s("Riwayat diperbarui","History updated"),15,true)
                Label(s("Diterapkan: ","Applied: ")+applied+" · "+s("Dilewati: ","Skipped: ")+skipped,13,color=s.muted)
                if(session.undoLedger!=null && session.autoAppliedBook===ledger)Action(s("Urungkan","Undo"),Modifier.fillMaxWidth().testTag("auto-undo")){model.undoAutomationHistory()}
            }}
            if(ledger.catalog.automations.isEmpty()) {
                EmptyPanel(LajurGlyph.Spark,s("Belum ada aturan","No rules yet"),
                    s("Contoh aturan untuk catatan berisi “kopi” bisa memilih kategori Makan & minum.",
                        "A rule for notes containing “coffee” could assign Food & drinks."))
            }
            var filter by rememberReading("AutomationPanel.filter"){mutableIntStateOf(0)}
            var query by rememberReading("AutomationPanel.query"){mutableStateOf("")}
            if(ledger.catalog.automations.isNotEmpty())InsightFold("auto-filter",s("Cari dan filter status","Search and filter rules")){
                Field(query,s("Nama aturan","Rule name"),"auto-query"){query=it.take(120)}
                for((index,name) in listOf(s("Semua","All"),s("Aktif","Enabled"),s("Nonaktif","Disabled"),s("Perlu diperbaiki","Needs repair")).withIndex())
                    CatalogRow(name,mode=RowMode.Radio(filter==index),modifier=Modifier.testTag("auto-filter-"+index),open={filter=index})
            }
            val visible=ledger.catalog.automations.filter{it.name.contains(query.trim(),true) && when(filter){
                1->it.enabled && !it.paused
                2->!it.enabled && !it.paused
                3->it.paused
                else->true
            }}.mapTo(hashSetOf()){it.id}
            if(visible.size<ledger.catalog.automations.size)Label(s("Aturan terlihat ","Visible rules ")+visible.size+" / "+ledger.catalog.automations.size,14)
            ledger.catalog.automations.forEachIndexed{i,r->if(r.id in visible)RevealItem(i+1){Card{
                CatalogRow(r.name,(if(r.paused)s("Perlu diperbaiki","Needs repair") else if(r.enabled)s("Aktif","Active")else s("Nonaktif","Disabled"))+" · "+r.matchCount+s(" penerapan"," applied"),
                    glyph=LajurGlyph.Repeat,tint=when { r.paused -> s.red; r.enabled -> s.green; else -> s.muted },
                    modifier=Modifier.testTag("auto-rule-"+r.id),open={model.update{editAutomation(r)}})
                Hairline()
                val condition=r.conditions.singleOrNull()
                val action=r.actions.singleOrNull()
                val ruleText=if(condition!=null && condition.field==AutoField.Note && condition.text.isNotBlank() && !s.masked)
                    s.fieldName(condition.field)+" "+s.opName(condition.op).lowercase()+" “"+condition.text+"”"
                else if(r.conditions.size==1)s.fieldName(r.conditions.first().field)
                else if(r.all)s("Semua syarat terpenuhi","All conditions match")else s("Salah satu syarat terpenuhi","Any condition matches")
                val result=if(action?.kind==AutoActionKind.Tags && !s.masked)
                    ledger.catalog.tags.filter{it.id in action.ids}.joinToString(", "){it.name}
                else ""
                Label(s("Jika","If"),12,true,s.muted)
                Label(ruleText,14)
                Label(s("Lakukan","Then"),12,true,s.muted)
                Label(r.actions.joinToString(", "){s.actionName(it.kind)}+if(result.isBlank())"" else " · "+result,14)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact),verticalAlignment=Alignment.CenterVertically){
                    if(ledger.catalog.automations.size>1 && visible.size==ledger.catalog.automations.size) {
                        RuleStep(false,i>0,"auto-up-"+r.id){mutate({moveRule(r.id,-1)})}
                        RuleStep(true,i<ledger.catalog.automations.lastIndex,"auto-down-"+r.id){mutate({moveRule(r.id,1)})}
                    }
                    if(ledger.catalog.automations.size>1) Spacer(Modifier.weight(1f))
                    Label(if(r.paused)s("Periksa aturan","Check rule") else s("Aktif","Enabled"),13,true,
                        modifier=if(ledger.catalog.automations.size>1)Modifier else Modifier.weight(1f))
                    SmallToggle(r.enabled,ledger.validRule(r)&&!session.saving,"auto-toggle-"+r.id,
                        s("Aktifkan ","Enable ")+r.name) { mutate({saveRule(r.copy(enabled=!r.enabled))}) }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
                    Action(s("Cek transaksi lama","Review past entries"),Modifier.weight(1.7f).testTag("auto-history-"+r.id),enabled=ledger.validRule(r)){
                        model.reviewHistory(ledger,Panel.Automations,r.id)
                    }
                    IntentAction(s("Hapus","Delete"),Modifier.weight(1f).testTag("auto-delete-"+r.id),ActionIntent.Destructive,true){
                        model.update{copy(panel=Panel.AutomationDelete,autoId=r.id,autoError=false)}
                    }
                }
            }}}
        }
        Panel.AutomationEditor->{
            val r=session.autoDraft?:return
            val picker=rememberFormPicker()
            FormWithPinnedAction({
                Card{
                    Field(r.name,s("Nama aturan","Rule name"),"auto-name",caption=true){edit{copy(name=it.take(120))}}
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Label(s("Aktif","Enabled"),14,true,modifier=Modifier.weight(1f))
                        SmallToggle(r.enabled,!session.saving,"auto-enabled",s("Aturan aktif","Rule enabled")){edit{copy(enabled=!enabled)}}
                    }
                }
                RuleTools(ledger,r){next->edit{if(this==AutoRule(id) && next.id==id)next else this}}
                PanelHeading(LajurGlyph.Sliders,s("Jika","If")+" · "+r.conditions.size+"/10")
                ChoiceSegments(listOf(s("Semua kondisi","All conditions"),s("Salah satu","Any condition")),
                    if(r.all)0 else 1,tag={if(it==0)"auto-all" else "auto-any"}){i->edit{copy(all=i==0)}}
                r.conditions.forEachIndexed{i,c->key(i,c.field){Card{
                    ConditionForm(picker,c,i,ledger){next->edit{copy(conditions=conditions.mapIndexed{j,old->if(i==j)next else old})}}
                    if(r.conditions.size>1)Action(s("Hapus kondisi","Remove condition"),Modifier.fillMaxWidth()){picker.value=null;edit{copy(conditions=conditions.filterIndexed{j,_->j!=i})}}
                }}}
                Action(s("Tambah kondisi","Add condition"),Modifier.fillMaxWidth().testTag("auto-add-condition"),enabled=r.conditions.size<10){edit{copy(conditions=conditions+AutoCondition())}}
                PanelHeading(LajurGlyph.Repeat,s("Lakukan","Then")+" · "+r.actions.size+"/4")
                r.actions.forEachIndexed{i,a->key(i,a.kind){Card{
                    ActionForm(picker,a,i,ledger,AutoActionKind.entries.filter{it==a.kind||r.actions.none{other->other.kind==it}}){next->edit{copy(actions=actions.mapIndexed{j,old->if(i==j)next else old})}}
                    if(r.actions.size>1)Action(s("Hapus aksi","Remove action"),Modifier.fillMaxWidth()){picker.value=null;edit{copy(actions=actions.filterIndexed{j,_->j!=i})}}
                }}}
                Action(s("Tambah aksi","Add action"),Modifier.fillMaxWidth().testTag("auto-add-action"),enabled=r.actions.size<4){
                    edit{copy(actions=actions+AutoAction(AutoActionKind.entries.first{kind->actions.none{it.kind==kind}}))}
                }
                Action(s("Pratinjau kecocokan","Preview matches"),Modifier.fillMaxWidth().testTag("auto-preview"),
                    enabled=!session.saving&&r.conditions.all{ledger.validCondition(it)}&&r.conditions.count{it.field==AutoField.Direction}<=1){model.previewAutomation(false)}
                session.autoPreview?.let{preview->Card{
                    PanelHeading(LajurGlyph.Scan,s("Hasil pratinjau","Preview results"))
                    Label(preview.matches.size.toString()+s(" ditampilkan dari "," shown from ")+preview.scanned+s(" transaksi yang diperiksa"," scanned transactions"),12,color=s.muted)
                    preview.matches.forEach{e->CatalogRow(e.note.ifBlank{e.category.name},s.day(e.date),e.signed)}
                }}
                Label(s("Kategori impor yang dikunci tidak ditimpa. Nominal, akun, dan saldo tidak berubah.","Locked import categories are not overwritten. Amount, account and balance remain unchanged."),12,color=s.muted)
            }, {
                if(session.autoError)Label(s("Aturan belum valid. Periksa isian.","Invalid rule. Check the fields."),13,color=s.red)
                Action(if(session.saving)s("Memproses…","Working…") else s("Simpan aturan","Save rule"),Modifier.fillMaxWidth().testTag("auto-save"),true,ledger.validRule(r)&&!session.saving){mutate({saveRule(r)},true)}
            })
        }
        Panel.AutomationHistory->{
            val preview=session.autoPreview
            FormWithPinnedAction({
                PanelHeading(LajurGlyph.Clock,ledger.rule(session.autoId)?.name.orEmpty(),
                    preview?.let{session.autoSelected.size.toString()+" / "+it.matches.size+s(" dipilih"," selected")})
                Label(s("Pilih transaksi yang akan diubah. Saldo tidak berubah.","Choose records to update. Balances remain unchanged."),13,color=s.muted)
                if(preview==null)Label(if(session.saving)s("Memeriksa…","Checking…")else s("Belum ada pratinjau","No preview"),13,color=s.muted)
                else {
                    Label(preview.matches.size.toString()+s(" siap · "," pending · ")+preview.settled+s(" sudah sesuai · "," settled · ")+preview.scanned+s(" diperiksa"," checked"),13,color=s.muted)
                    if (preview.hidden > 0) Label(s("Di luar daftar ini · ","Outside this list · ")+preview.hidden,13,color=s.muted)
                    if (preview.scanned == 5000) Label(s("Batas pemeriksaan 5.000 transaksi terbaru.",
                        "Review limited to the latest 5,000 transactions."),13,color=s.muted)
                    if (preview.matches.isEmpty()) Label(s("Tidak ada perubahan untuk diterapkan.",
                        "No changes to apply."),14,true,modifier=Modifier.testTag("history-empty"))
                    else Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        Action(s("Pilih semua","Select all"),Modifier.weight(1f).testTag("history-all")){model.update{copy(autoSelected=preview.matches.map{it.id}.toSet())}}
                        Action(s("Kosongkan","Clear"),Modifier.weight(1f).testTag("history-clear")){model.update{copy(autoSelected=emptySet())}}
                    }
                    CatalogGroup{PanelList(Modifier.fillMaxWidth().heightIn(max=360.dp)){
                        itemsIndexed(preview.matches,key={_,e->e.id}){i,e->
                            if(i>0)SheetRule()
                            val after=preview.review?.proposed?.get(e.id)
                            val detail=if(after==null) "" else s.historyDifference(e,after,ledger)
                            CatalogRow(e.note.ifBlank{e.category.name},s.day(e.date)+" · "+e.account.name+"\n"+detail,e.signed,
                                mode=RowMode.Check(e.id in session.autoSelected),modifier=Modifier.testTag("auto-history-row-"+e.id),
                                open={model.update{copy(autoSelected=if(e.id in autoSelected)autoSelected-e.id else autoSelected+e.id)}})
                        }
                    }}
                }
                if(session.autoError || preview!=null && preview.review?.source!==ledger) {
                    Label(s("Periksa ulang perubahan sebelum menerapkan.","Review changes again before applying."),13,color=s.red)
                    Action(s("Periksa ulang","Refresh preview"),Modifier.fillMaxWidth().testTag("history-retry")) { model.previewAutomation(true) }
                }
            },{
                Action(s("Terapkan ","Apply ")+session.autoSelected.size,Modifier.fillMaxWidth().testTag("auto-history-apply"),true,!session.saving&&session.historyStillCurrent()){model.applyAutomationHistory()}
            })
        }
        Panel.AutomationDelete->Confirmation(s("Hapus aturan?","Delete rule?"),
            s("Transaksi yang telah diubah tetap disimpan.","Previously updated transactions are kept."),
            s("Batal","Cancel"),s("Hapus","Delete"),"auto-confirm",true,session.autoError,{model.update{back()}},
            subject=ledger.rule(session.autoId)?.let{r->
                r.name+" · "+when {
                    r.paused->s("Perlu diperbaiki","Needs repair")
                    r.enabled->s("Aktif","Active")
                    else->s("Nonaktif","Disabled")
                }
            }){
            session.autoId?.let{id->mutate({removeRule(id)},true)}
        }
        Panel.AutomationDiscard->Confirmation(s("Buang perubahan?","Discard changes?"),
            s("Perubahan aturan belum disimpan.","Rule changes are not saved."),
            s("Lanjut edit","Keep editing"),s("Buang","Discard"),"auto-discard",true,false,{model.update{back()}},
            subject=session.autoDraft?.name){model.update{closeAutomationDetail()}}
        else->Unit
    }
}

@Composable private fun RuleStep(down:Boolean,enabled:Boolean,tag:String,click:()->Unit): Unit = LajurSlot(UiPart.Row) {
    val s=style
    val label=if(down)s("Turunkan prioritas","Lower priority") else s("Naikkan prioritas","Raise priority")
    Box(Modifier.size(48.dp).testTag(tag).semantics { contentDescription=label;role=Role.Button }
        .motionClick(enabled=enabled,onClick=click),contentAlignment=Alignment.Center) {
        Box(Modifier.graphicsLayer { rotationZ=if(down)90f else -90f;alpha=if(enabled)1f else .32f }) { ChoiceChevron(standalone = true) }
    }
}

internal fun Style.historyDifference(before: Entry, after: Entry, ledger: Ledger): String = buildList<String> {
    fun addChange(label:String, old:String, new:String) {
        add(label+" · "+old.ifBlank { "—" }+" → "+new.ifBlank { "—" })
    }
    fun payee(row:Entry)=ledger.catalog.payee(row.payeeId)?.name.orEmpty()
    if (before.category != after.category)
        addChange(invoke("Kategori","Category"),ledger.categoryPath(before.category.id),ledger.categoryPath(after.category.id))
    if (before.payeeId != after.payeeId) addChange(invoke("Penerima","Payee"),payee(before),payee(after))
    if (before.tagIds != after.tagIds) {
        val added = after.tagIds - before.tagIds
        add(invoke("Tambah tag","Add tags")+" · "+ledger.catalog.tags.filter { it.id in added }.joinToString { it.name })
    }
    // The title is already the original note. Display the complete result,
    // including a truncated suffix if the note reached the record limit.
    if (before.note != after.note) add(invoke("Catatan baru","New note")+" · "+after.note)
}.joinToString("\n")
