package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun TransactionTemplatePanel(session:Session,ledger:Ledger,model:LabModel,title:String,exit:()->Unit) {
    val s=style
    when(session.panel){
        Panel.Templates -> TemplatesList(session,ledger,model)
        Panel.TemplateEditor -> TemplateEditor(session,ledger,model)
        Panel.TemplateField -> TemplateFieldPicker(session,ledger,model)
        Panel.TemplateDiscard -> Confirmation(title,
            s("Perubahan template dibuang. Draf transaksi tetap ada.","Template changes are discarded. The transaction draft stays."),
            s("Lanjut mengisi","Keep editing"),s("Buang perubahan","Discard changes"),"template-discard-confirm",
            !session.saving,false,exit,subject=session.templateEdit?.value?.name) {
            model.update{if(panel==Panel.TemplateDiscard)closeTemplateEdit()else this}
        }
        Panel.TemplateDelete -> Confirmation(title,
            s("Template dihapus. Transaksi dan nilai draf tidak berubah.","Delete the template. Transactions and draft values stay unchanged."),
            s("Batal","Cancel"),s("Hapus template","Delete template"),"template-delete-confirm",
            session.templateEdit!=null&&!session.saving,false,exit,subject=session.templateEdit?.value?.name,proceed={model.update{deleteTemplate()}})
        Panel.TemplateApply -> Confirmation(title,
            s("Template akan mengganti rincian draf dan mengosongkan pembagian kategori, referensi, serta tautan. Belum ada transaksi yang disimpan.",
                "The template replaces draft details and clears splits, reference and link. No transaction has been saved."),
            s("Batal","Cancel"),s("Gunakan template","Apply template"),"template-apply-confirm",
            session.pendingTemplateId!=null&&!session.saving,false,exit,intent=ActionIntent.Primary,
            subject=session.templates.firstOrNull{it.id==session.pendingTemplateId}?.let{template->
                listOfNotNull(template.name,s.kind(template.kind),template.amount?.let{s.money(it)}).joinToString(" · ")
            },symbol=LajurGlyph.Layers) {
            val id=session.pendingTemplateId
            if(id!=null)model.update{chooseTemplate(id,confirmed=true)}
        }
        else -> Unit
    }
}

@Composable
private fun TemplatesList(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    var search by remember{mutableStateOf("")}
    var expanded by remember{mutableStateOf(session.appliedTemplateId)}
    androidx.activity.compose.BackHandler(expanded!=null || search.isNotBlank()){
        if(expanded!=null) expanded=null else search=""
    }
    val rows=remember(session.templates,search){session.templates.filter{it.name.contains(search.trim(),true)}}
    val canSave=session.draft?.hasTemplateInput()==true
    val applied=session.templates.firstOrNull{it.id==session.appliedTemplateId}
    FormWithPinnedAction(body={
        if(session.templates.isEmpty()) EmptyPanel(LajurGlyph.Layers, s("Belum ada template","No templates yet"),
            s("Simpan rincian yang sering dipakai agar tidak perlu mengetik ulang.",
                "Save details you use often so you don't need to retype them."))
        else {
            SearchEntry(search,s("Cari template","Find template"),"template-search"){search=it.take(100);expanded=null}
            if(rows.isEmpty())Label(s("Tidak ada hasil","No matches"),13,color=s.muted)
            rows.forEach{template->
                key(template.id){
                    val opened=expanded==template.id
                    val valid=template.issue(ledger,session.templates)==null
                    val account=ledger.accounts.firstOrNull{it.id==template.accountId}
                    val category=ledger.categories.firstOrNull{it.id==template.categoryId}
                    Card(Modifier.resizeForContent()) {
                        Row(Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("template-detail-${template.id}")
                            .disclosureState(opened,s).motionClick { expanded=if(opened)null else template.id },
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                            if (category!=null) Entity(category)
                            else Badge(LajurGlyph.Layers,symbolColor(LajurGlyph.Layers))
                            ValuePair(template.amount?.let { s.money(it) } ?: s("Bebas","Variable"),
                                Modifier.weight(1f),if(template.kind==Kind.Income)s.green else s.text,14) {
                                Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                                    Label(template.name,15,true)
                                    Label(listOfNotNull(s.kind(template.kind),account?.name)
                                        .joinToString(" · "),12,color=s.muted)
                                }
                            }
                            DisclosureArrow(opened)
                        }
                        if(opened) {
                            Hairline()
                            Row(Modifier.fillMaxWidth().padding(vertical=LajurSpacing.related),
                                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                                if(account!=null) AccountMark(account,34.dp)
                                else LajurIcon(LajurGlyph.Wallet,s.muted)
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                                    Label(account?.name ?: s("Rekening saat ini","Current account"),13,true)
                                    val detail=listOfNotNull(category?.name,template.payment?.let { s.payment(it) })
                                    if(detail.isNotEmpty()) Label(detail.joinToString(" · "),12,color=s.muted)
                                }
                            }
                            val info=listOfNotNull(ledger.catalog.payee(template.payeeId)?.name,
                                ledger.catalog.tags(template.tagIds).joinToString(", "){it.name}.takeIf { it.isNotBlank() })
                            if (info.isNotEmpty()) Label(info.joinToString(" · "),13,color=s.muted)
                            if(template.note.isNotBlank()) Row(Modifier.padding(bottom=8.dp),
                                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                                LajurIcon(LajurGlyph.List,s.muted,Modifier.size(16.dp))
                                Label(template.note,13)
                            }
                            if(!valid)Label(s("Periksa kembali rincian template ini.","Check these template details."),13,color=s.red)
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                                Action(s("Ubah","Edit"),Modifier.weight(1f).fillMaxHeight().testTag("template-edit-${template.id}")) {
                                    model.update{startTemplateEdit(template.id,fromCurrent=false)}
                                }
                                Action(s("Gunakan","Apply"),Modifier.weight(1.28f).fillMaxHeight().testTag("template-use-${template.id}"),
                                    primary=true,enabled=valid) { model.update{chooseTemplate(template.id)} }
                            }
                        }
                    }
                }
            }
        }
    },footer={
        Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
            if(!canSave)Label(s("Isi nominal, kategori, penerima, tag atau catatan untuk menyimpan template.",
                "Enter an amount, category, payee, tag or note to save a template."),12,color=s.muted)
            if(applied!=null)Action(s("Perbarui template aktif","Update active template"),
                Modifier.fillMaxWidth().testTag("template-update-current"),enabled=canSave){
                model.update{startTemplateEdit(applied.id,fromCurrent=true)}
            }
            Action(if(applied==null)s("Simpan dari draf","Save from draft")else s("Simpan sebagai template baru","Save as new template"),
                Modifier.fillMaxWidth().testTag("template-save-current"),primary=rows.isEmpty(),enabled=canSave){
                model.update{startTemplateEdit(null,fromCurrent=true)}
            }
        }
    })
}

@Composable
private fun TemplateEditor(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val edit=session.templateEdit?:return
    val value=edit.value
    val issue=value.issue(ledger,session.templates)
    val existing=session.templates.any{it.id==value.id}
    fun change(block:TransactionTemplate.()->TransactionTemplate)=model.update{if(panel==Panel.TemplateEditor)modifyTemplate(block)else this}
    fun field(target:TemplateField)=model.update{if(panel==Panel.TemplateEditor)copy(panel=Panel.TemplateField,templateField=target)else this}
    val unset=s("Pilih nanti","Not pinned")
    val missing=s("Tidak tersedia","Unavailable")
    FormWithPinnedAction(body={
        Card {
            PanelHeading(LajurGlyph.Layers,s("Nama template","Template name"))
            Field(value.name,s("Nama template","Template name"),"template-name",caption=true){next->if(next.length<=100)change{copy(name=next)}}
            val kinds = listOf(Kind.Expense, Kind.Income)
            ChoiceSegments(kinds.map(s::kind), kinds.indexOf(value.kind),
                { "template-kind-${kinds[it].name}" }, inverse=true) { index ->
                change { copy(kind=kinds[index]) }
            }
            DetailChoice(s("Rekening","Account"),value.accountId?.let{id->ledger.manualAccounts().firstOrNull{it.id==id}?.name?:missing}?:s("Rekening saat ini","Current account"),
                Modifier.testTag("template-field-account"),icon=LajurGlyph.Wallet){field(TemplateField.Account)}
            if(value.accountId!=null){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Label(s("Simpan nominal","Pin amount"),14,true,modifier=Modifier.weight(1f))
                    SmallToggle(value.amountDigits!=null,true,"template-amount-toggle",s("Simpan nominal","Pin amount")){
                        change{copy(amountDigits=if(amountDigits==null)"" else null)}
                    }
                }
                if(value.amountDigits!=null)Field(value.amountDigits.orEmpty(),s("Nominal rupiah","Amount in rupiah"),"template-amount",numeric=true){
                    next->change{copy(amountDigits=next)}
                }
            }else Label(s("Nominal bebas karena rekening tidak dipatok.","The amount stays variable when no account is pinned."),12,color=s.muted)
        }
        Label(s("Rincian transaksi","Transaction details"),13,true,s.muted)
        DetailChoice(s("Kategori","Category"),value.categoryId?.let{id->ledger.categories.firstOrNull{it.id==id}?.name?:missing}?:unset,
            Modifier.testTag("template-field-category"),icon=LajurGlyph.Tiles){field(TemplateField.Category)}
        DetailChoice(s("Mitra transaksi","Payee / payer"),value.payeeId?.let{id->ledger.catalog.payee(id)?.name?:missing}?:unset,
            Modifier.testTag("template-field-payee"),icon=LajurGlyph.Person){field(TemplateField.Payee)}
        DetailChoice(s("Tag","Tags"),if(value.tagIds.isEmpty())unset else value.tagIds.size.toString(),
            Modifier.testTag("template-field-tags"),icon=LajurGlyph.Tag){field(TemplateField.Tags)}
        DetailChoice(s("Pembayaran","Payment"),value.payment?.let{s.payment(it)}?:s("Pilihan saat ini","Current selection"),
            Modifier.testTag("template-field-payment"),icon=LajurGlyph.Cards){field(TemplateField.Payment)}
        Label(s("Catatan (opsional)","Note (optional)"),13,true)
        MultilineField(value.note,s("Catatan","Note"),"template-note"){next->if(next.length<=1000)change{copy(note=next)}}
        Label(s("Template tidak menyimpan tanggal, pembagian kategori, referensi, atau tautan.",
            "A template does not retain dates, splits, references or links."),12,color=s.muted)
        if(existing)IntentAction(s("Hapus template","Delete template"),Modifier.fillMaxWidth().testTag("template-delete"),
            ActionIntent.Destructive,true){
            model.update{if(panel==Panel.TemplateEditor)copy(panel=Panel.TemplateDelete)else this}
        }
    },footer={
        Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
            val message=when(issue){
                TemplateIssue.Name -> s("Nama wajib diisi (maksimal 100 karakter).","Enter a name (up to 100 characters).")
                TemplateIssue.Duplicate -> s("Nama template sudah dipakai.","Template name already exists.")
                TemplateIssue.Limit -> s("Maksimal 100 template dalam sesi uji.","Up to 100 templates per lab session.")
                TemplateIssue.Amount -> s("Nominal harus berupa 1–12 digit rupiah dengan rekening tetap.","Enter 1–12 rupiah digits and pin an account.")
                TemplateIssue.Reference -> s("Perbaiki rekening, kategori, penerima atau tag yang tidak tersedia.","Repair unavailable account, category, payee or tags.")
                TemplateIssue.Invalid -> s("Rincian template tidak valid.","Invalid template details.")
                null -> null
            }
            if(message!=null)Label(message,12,color=s.red,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})
            Action(s("Simpan template","Save template"),Modifier.fillMaxWidth().testTag("template-save"),
                primary=true,enabled=issue==null){model.update{storeTemplate()}}
        }
    })
}

private data class TemplateOption(val id:String?,val label:String)
@Composable
private fun TemplateFieldPicker(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val target=session.templateField?:return
    val current=session.templateEdit?.value?:return
    var query by remember(target){mutableStateOf("")}
    var limit by remember(target,query){mutableIntStateOf(40)}
    val options=when(target){
        TemplateField.Account -> listOf(TemplateOption(null,s("Rekening saat ini","Current account")))+ledger.manualAccounts().map{TemplateOption(it.id,it.name)}
        TemplateField.Category -> listOf(TemplateOption(null,s("Tidak dipatok","Not pinned")))+ledger.orderedCategories().filterNot{it.protected}.map{TemplateOption(it.id,ledger.categoryPath(it.id))}
        TemplateField.Payee -> listOf(TemplateOption(null,s("Tidak dipatok","Not pinned")))+ledger.catalog.payees.map{TemplateOption(it.id,it.name)}
        TemplateField.Tags -> ledger.catalog.tags.map{TemplateOption(it.id,it.name)}
        TemplateField.Payment -> listOf(TemplateOption(null,s("Pilihan saat ini","Current selection")))+payments.map{TemplateOption(it,s.payment(it))}
    }
    val matches=options.filter{it.label.contains(query.trim(),true)}
    val selection=when(target){
        TemplateField.Account -> setOf(current.accountId)
        TemplateField.Category -> setOf(current.categoryId)
        TemplateField.Payee -> setOf(current.payeeId)
        TemplateField.Tags -> current.tagIds
        TemplateField.Payment -> setOf(current.payment)
    }
    FormWithPinnedAction(body={
        SearchEntry(query,when(target){
            TemplateField.Account->s("Cari rekening","Find account")
            TemplateField.Category->s("Cari kategori","Find category")
            TemplateField.Payment->s("Cari pembayaran","Find payment method")
            TemplateField.Payee->s("Cari penerima","Find payee")
            TemplateField.Tags->s("Cari tag","Find tag")
        },"template-field-search"){query=it.take(100)}
        if(target==TemplateField.Tags) Label(s("Bisa pilih beberapa tag. Ketuk Selesai untuk kembali.","Choose one or more tags, then tap Done to return."),13,color=s.muted)
        if(matches.isEmpty())Label(s("Tidak ada hasil","No matches"),13,color=s.muted)
        matches.take(limit).forEach{opt->
            val selected=opt.id in selection
            CatalogRow(opt.label, mode=RowMode.choice(selected, multiple = target == TemplateField.Tags),
                modifier=Modifier.testTag("template-option-${opt.id?:"none"}"),open={
                    model.update{
                        if(panel!=Panel.TemplateField||templateField!=target)return@update this
                        val next=modifyTemplate{
                            when(target){
                                TemplateField.Account -> copy(accountId=opt.id,amountDigits=amountDigits.takeIf{opt.id!=null})
                                TemplateField.Category -> copy(categoryId=opt.id)
                                TemplateField.Payee -> copy(payeeId=opt.id)
                                TemplateField.Tags -> {
                                    val id=requireNotNull(opt.id)
                                    copy(tagIds=if(id in tagIds)tagIds-id else tagIds+id)
                                }
                                TemplateField.Payment -> copy(payment=opt.id)
                            }
                        }
                        if(target==TemplateField.Tags)next else next.copy(panel=Panel.TemplateEditor,templateField=null)
                    }
                })
            SheetRule()
        }
        if(matches.size>limit)Action(s("Muat lagi","Show more"),Modifier.fillMaxWidth()){limit+=40}
    },footer={
        if(target==TemplateField.Tags){
            val stale=current.tagIds-ledger.catalog.tags.map{it.id}.toSet()
            if(stale.isNotEmpty())Action(s("Lepas tag yang tidak tersedia","Remove unavailable tags"),
                Modifier.fillMaxWidth().testTag("template-remove-stale-tags")){
                model.update{if(panel==Panel.TemplateField&&templateField==TemplateField.Tags)modifyTemplate{copy(tagIds=tagIds-stale)}else this}
            }
            Action(s("Selesai","Done")+" · "+selection.size,Modifier.fillMaxWidth().testTag("template-tags-done"),primary=true){
                model.update{if(panel==Panel.TemplateField)back()else this}
            }
        }
    })
}
