package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

private fun Style.ventureKind(k:VentureEventKind)=when(k){
    VentureEventKind.Initial->invoke("Investasi awal","Initial investment")
    VentureEventKind.CapitalCall->invoke("Tambahan modal","Capital call")
    VentureEventKind.Distribution->invoke("Pembagian hasil","Distribution")
    VentureEventKind.NavUpdate->invoke("Penilaian usaha","NAV update")
    VentureEventKind.Exit->invoke("Pelepasan investasi","Exit")
    VentureEventKind.Writedown->invoke("Penurunan nilai","Writedown")
    VentureEventKind.FeePayment->invoke("Pembayaran biaya","Fee payment")
    VentureEventKind.CapitalRefund->invoke("Pengembalian modal","Capital refund")
}
private fun Style.ventureStatus(k:VentureStatus)=when(k){
    VentureStatus.Unfunded->invoke("Belum didanai","Unfunded")
    VentureStatus.Outstanding->invoke("Berjalan","Outstanding")
    VentureStatus.PartialExit->invoke("Keluar sebagian","Partial exit")
    VentureStatus.FullyExited->invoke("Selesai","Fully exited")
    VentureStatus.WrittenOff->invoke("Dihapus nilai","Written off")
}
private fun bpsText(value:Int)=BigDecimal.valueOf(value.toLong(),2).stripTrailingZeros().toPlainString()
private fun bps(value:String):Int?=runCatching{
    require(value.matches(Regex("[0-9]{1,3}([.,][0-9]{1,2})?")))
    BigDecimal(value.replace(',','.')).movePointRight(2).intValueExact().also{require(it in 0..10000)}
}.getOrNull()
private data class VentureTermsText(val entry:String,val manage:String,val carry:String,val hurdle:String){
    constructor(t:VentureTerms):this(bpsText(t.entryBps),bpsText(t.managementBps),bpsText(t.carryBps),bpsText(t.hurdleBps))
    fun parsed():VentureTerms?{
        return VentureTerms(bps(entry)?:return null,bps(manage)?:return null,bps(carry)?:return null,bps(hurdle)?:return null)
    }
}
@Composable private fun VentureTermFields(t:VentureTermsText,change:(VentureTermsText)->Unit){
    val s=style
    PanelHeading(LajurGlyph.Loan,s("Ketentuan investasi (%)","Investment terms (%)"))
    Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
        Column(Modifier.weight(1f)){Label(s("Biaya masuk","Entry fee"),12,color=s.muted);Field(t.entry,"0","venture-entry-percent"){change(t.copy(entry=it.take(6)))}}
        Column(Modifier.weight(1f)){Label(s("Pengelolaan","Management"),12,color=s.muted);Field(t.manage,"0","venture-management-percent"){change(t.copy(manage=it.take(6)))}}
    }
    Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
        Column(Modifier.weight(1f)){Label(s("Bagi hasil","Carry"),12,color=s.muted);Field(t.carry,"20","venture-carry-percent"){change(t.copy(carry=it.take(6)))}}
        Column(Modifier.weight(1f)){Label(s("Ambang hasil","Hurdle"),12,color=s.muted);Field(t.hurdle,"0","venture-hurdle-percent"){change(t.copy(hurdle=it.take(6)))}}
    }
}
@Composable private fun VentureMoney(label:String,value:Long?,size:Int=19){
    val s=style
    Label(label,12,color=s.muted)
    if(value==null)Label("—",size,true)else FittedRollingMoney(value,size)
}
@Composable internal fun VenturePanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val deal=ledger.ventureDeal(session.ventureDealId)
    val platform=ledger.venturePlatform(session.venturePlatformId)
    when(session.panel){
        Panel.Venture->{
            val deals=ledger.catalog.ventureDeals
            val metrics=remember(deals,ledger.asOf){deals.map{it.metrics(ledger.asOf)}}
            RevealItem(0){Card{
                if(deals.isEmpty()) {
                    PanelHeading(LajurGlyph.Layers,s("Investasi usaha","Venture investments"),
                        s("Tambahkan usaha, lalu catat modal awal dan pembagian hasil.","Add a company, then record capital and distributions."))
                } else {
                PanelHeading(LajurGlyph.Chart,s("Pendanaan saya","My ventures"),deals.size.toString()+s(" usaha"," deals"))
                VentureMoney(s("Nilai tercatat","Recorded NAV"),if(metrics.all{it.nav!=null||it.status==VentureStatus.Unfunded})metrics.sumOf{it.nav?:0L}else null,27)
                val netCapital=metrics.sumOf{it.paidNet}
                val distributions=metrics.sumOf{it.distributions}
                AdaptiveMoneyPair(s("Modal dan biaya","Net capital & fees"),s.money(netCapital),
                    s("Hasil diterima","Net distributions"),s.money(distributions)){
                    Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                        Column(Modifier.weight(1f)){VentureMoney(s("Modal dan biaya","Net capital & fees"),netCapital)}
                        Column(Modifier.weight(1f)){VentureMoney(s("Hasil diterima","Net distributions"),distributions)}
                    }
                }
                }
                Action(s("Tambah investasi usaha","Add venture deal"),Modifier.fillMaxWidth().testTag("venture-create"),true,deals.size<100){model.update{copy(panel=Panel.VentureDealEditor,ventureDealId=null,ventureError=false)}}
            }}
            var query by rememberReading("VenturePanel.query"){mutableStateOf("")}
            if(deals.isNotEmpty()){
                Label(s("Usaha saya","My ventures"),16,true)
                if(deals.size>3||query.isNotBlank())SearchEntry(query,s("Cari usaha","Search ventures"),"venture-search"){query=it.take(100)}
                val matches=remember(deals,query){deals.filter{it.name.contains(query.trim(),true)}}
                var shown by remember(query){mutableIntStateOf(8)}
                if(matches.isEmpty())Label(s("Tidak ada usaha yang cocok.","No matching ventures."),14,color=s.muted)
                else CatalogGroup{
                    matches.take(shown).forEachIndexed{i,d->
                        if(i>0)SheetRule()
                        val m=remember(d,ledger.asOf){d.metrics(ledger.asOf)}
                        val state=if(m.nav==null&&m.status!=VentureStatus.Unfunded)s("Perbarui nilai usaha","Update valuation")else s.ventureStatus(m.status)
                        CatalogRow(d.name,state+" · "+(ledger.venturePlatform(d.platformId)?.name?:s("Tanpa platform","Independent")),m.nav,
                            modifier=Modifier.testTag("venture-"+d.id),glyph=LajurGlyph.Chart,
                            open={model.update{copy(panel=Panel.VentureDealDetail,ventureDealId=d.id,ventureError=false)}})
                    }
                }
                if(shown<matches.size)BareAction(s("Lihat usaha lainnya","Show more ventures"),Modifier.fillMaxWidth()){shown+=8}
            }
            CatalogGroup{
                CatalogRow(s("Kelola platform","Manage platforms"),ledger.catalog.venturePlatforms.size.toString()+s(" platform"," platforms"),
                    glyph=LajurGlyph.Globe,modifier=Modifier.testTag("venture-platforms"),open={model.update{copy(panel=Panel.VenturePlatforms,venturePlatformId=null,ventureError=false)}})
            }
            if(deals.isNotEmpty())InsightFold("venture-exits",s("Rencana pencairan","Expected exits")){
                val schedule=remember(ledger){ledger.ventureExits()}
                if(schedule.isEmpty())Label(s("Belum ada rencana pencairan.","No expected exits."),14)
                for(item in schedule){
                    val day=requireNotNull(item.expectedExit)
                    CatalogRow(item.name,day.toString()+if(day<ledger.asOf)s(" · lewat"," · overdue")else "",
                        modifier=Modifier.testTag("venture-date-"+item.id),
                        open={model.update{copy(panel=Panel.VentureDealDetail,ventureDealId=item.id,ventureError=false)}})
                }
            }
            VentureYieldPanel(ledger.asOf,deals.filter{it.name.contains(query,true)},"venture-yield")
            Label(s("Nilai usaha diisi sendiri dan terpisah dari saldo rekening.","Manual IDR investment book outside ledger accounts. No trading or automated market valuation."),12,color=s.muted)
        }
        Panel.VenturePlatforms->{
            Action(s("Tambah platform","Add platform"),Modifier.fillMaxWidth().testTag("venture-platform-create"),true,ledger.catalog.venturePlatforms.size<100){model.update{copy(panel=Panel.VenturePlatformEditor,venturePlatformId=null,ventureError=false)}}
            if(ledger.catalog.venturePlatforms.isEmpty())EmptyPanel(LajurGlyph.Globe,s("Belum ada platform","No platforms yet"),
                s("Simpan ketentuan yang bisa dipakai saat membuat usaha.","Save terms to reuse when creating a deal."))
            PanelList(Modifier.fillMaxWidth().heightIn(max=550.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                items(ledger.catalog.venturePlatforms,key={it.id}){p->Card{
                    val usage=ledger.catalog.ventureDeals.count{it.platformId==p.id}
                    PanelHeading(LajurGlyph.Globe,p.name,usage.toString()+s(" usaha"," deals"))
                    if(p.website.isNotBlank())Label(p.website,12,color=s.muted)
                    InsightFold("platform-review-"+p.id,s("Ringkasan pendanaan","Funding summary")){
                        val summary=remember(ledger,p.id){ledger.platformReview(p.id)}
                        Label(s("Didanai · ","Funded · ")+summary.funded,14,true)
                        Label(s("Modal dan biaya ","Capital and fees ")+s.grossMoney(summary.net),14)
                        Label(s("Distribusi ","Distributions ")+s.grossMoney(summary.proceeds),14)
                        Label(summary.valuation?.let{s("Nilai aset ","Asset value ")+s.grossMoney(it)}
                            ?:s("Valuasi belum lengkap","Incomplete valuation"),14)
                        for(deal in ledger.catalog.ventureDeals.filter{it.platformId==p.id}){
                            val status=deal.metrics(ledger.asOf)
                            CatalogRow(deal.name,s.ventureStatus(status.status),status.nav,
                                modifier=Modifier.testTag("platform-deal-"+deal.id),open={
                                    model.update{if(this.ledger!==session.ledger || panel!=Panel.VenturePlatforms || !sectionReady())this
                                        else copy(panel=Panel.VentureDealDetail,ventureDealId=deal.id,venturePlatformId=p.id,ventureError=false)}
                                })
                        }
                    }
                    VentureYieldPanel(ledger.asOf,ledger.catalog.ventureDeals.filter{it.platformId==p.id},"platform-yield-"+p.id)
                    if(p.description.isNotBlank())Label(p.description,13,color=s.muted)
                    Label(s("Biaya masuk ","Entry ")+bpsText(p.terms.entryBps)+s("% · Bagi hasil ","% · Carry ")+bpsText(p.terms.carryBps)+"%",12,color=s.muted)
                    Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("venture-platform-edit-"+p.id)){model.update{copy(panel=Panel.VenturePlatformEditor,venturePlatformId=p.id,ventureError=false)}}
                        IntentAction(s("Hapus","Delete"),Modifier.weight(1f).testTag("venture-platform-delete-"+p.id),ActionIntent.Destructive,true){model.update{copy(panel=Panel.VenturePlatformDelete,venturePlatformId=p.id,ventureError=false)}}
                    }
                }}
            }
        }
        Panel.VenturePlatformEditor->{
            val id=remember(platform?.id){platform?.id?:UUID.randomUUID().toString()}
            var name by rememberReading("VenturePanel.form0.name", id){mutableStateOf(platform?.name.orEmpty())}
            var website by rememberReading("VenturePanel.form0.website", id){mutableStateOf(platform?.website.orEmpty())}
            var description by rememberReading("VenturePanel.form0.description", id){mutableStateOf(platform?.description.orEmpty())}
            var terms by rememberReading("VenturePanel.form0.terms", id){mutableStateOf(VentureTermsText(platform?.terms?:VentureTerms()))}
            TrackPageChoices(name,website,description,terms)
            FormWithPinnedAction({
                Card{
                    PanelHeading(LajurGlyph.Globe,s("Informasi platform","Platform details"))
                    Field(name,s("Nama platform","Platform name"),"venture-platform-name",caption=true){name=it.take(100)}
                    Field(website,s("Situs (opsional, https://)","Website (optional, https://)"),"venture-platform-website",caption=true,keyboardType=androidx.compose.ui.text.input.KeyboardType.Uri){website=it.take(200)}
                    Field(description,s("Deskripsi","Description"),"venture-platform-description",caption=true){description=it.take(500)}
                }
                VentureTermFields(terms){terms=it}
            },{
                if(session.ventureError)Label(s("Nama, situs atau persentase tidak valid.","Invalid name, website or percentage."),13,color=s.red)
                Action(s("Simpan platform","Save platform"),Modifier.fillMaxWidth().testTag("venture-platform-save"),true,name.isNotBlank()&&terms.parsed()!=null&&!session.saving){
                    terms.parsed()?.let{t->model.changeVenture({saveVenturePlatform(VenturePlatform(id,name,website,description,t))},Panel.VenturePlatforms)}
                }
            })
        }
        Panel.VenturePlatformDelete->{
            val p=platform?:return
            val uses=ledger.catalog.ventureDeals.count{it.platformId==p.id}
            Confirmation(s("Hapus platform?","Delete platform?"),if(uses>0)s("Platform masih dipakai untuk pendanaan. Lepaskan kaitannya dahulu.","Unlink the ventures that use this platform first.")
                else s("Platform akan dihapus dari daftar. Saldo rekening tetap sama.","This platform will be removed. Account balances stay the same."),s("Batal","Cancel"),s("Hapus","Delete"),"venture-platform-confirm",uses==0&&!session.saving,session.ventureError,{model.update{back()}},
                subject=p.name+" · "+uses+s(" usaha"," deals")){
                model.changeVenture({deleteVenturePlatform(p.id)},Panel.VenturePlatforms)
            }
        }
        Panel.VentureDealEditor->{
            val id=remember(deal?.id){deal?.id?:UUID.randomUUID().toString()}
            var name by rememberReading("VenturePanel.form1.name", id){mutableStateOf(deal?.name.orEmpty())}
            var platformId by rememberReading("VenturePanel.form1.platformId", id){mutableStateOf(deal?.platformId)}
            val picker=rememberFormPicker()
            val choosePlatform=picker.value=="platform"
            var subtype by rememberReading("VenturePanel.form1.subtype", id){mutableStateOf(deal?.subtype?:VentureSubtype.MultiCompany)}
            var company by rememberReading("VenturePanel.form1.company", id){mutableStateOf(deal?.company.orEmpty())}
            var principal by rememberReading("VenturePanel.form1.principal", id){mutableStateOf(deal?.principal?.toString().orEmpty())}
            var fee by rememberReading("VenturePanel.form1.fee", id){mutableStateOf(deal?.entryFee?.toString().orEmpty())}
            var invested by rememberReading("VenturePanel.form1.invested", id){mutableStateOf((deal?.investmentDate?:ledger.asOf).toString())}
            var expected by rememberReading("VenturePanel.form1.expected", id){mutableStateOf(deal?.expectedExit?.toString().orEmpty())}
            var notes by rememberReading("VenturePanel.form1.notes", id){mutableStateOf(deal?.notes.orEmpty())}
            var terms by rememberReading("VenturePanel.form1.terms", id){mutableStateOf(VentureTermsText(deal?.terms?:VentureTerms()))}
            TrackPageChoices(name,platformId,subtype,company,principal,fee,invested,expected,notes,terms)
            val locked=deal?.events?.isNotEmpty()==true
            val day=runCatching{LocalDate.parse(invested)}.getOrNull()
            val exit=expected.takeIf{it.isNotBlank()}?.let{runCatching{LocalDate.parse(it)}.getOrNull()}
            val valid=name.isNotBlank()&&principal.wholeInput() && principal.toLong()>0&&day!=null&&(expected.isBlank()||exit!=null)&&terms.parsed()!=null&&(fee.isEmpty()||fee.wholeInput())
            FormWithPinnedAction({
                Card{
                    PanelHeading(LajurGlyph.Layers,s("Informasi usaha","Deal details"))
                    Field(name,s("Nama usaha","Deal name"),"venture-name",caption=true){name=it.take(100)}
                    DetailChoice(s("Platform","Platform"),ledger.venturePlatform(platformId)?.name?:s("Tanpa platform","Independent"),Modifier.testTag("venture-platform-choice"),expanded=choosePlatform){picker.value=if(choosePlatform)null else "platform"}
                    if(choosePlatform)CatalogGroup(picker=true, radioGroup=true){
                        CatalogRow(s("Tanpa platform","No platform"),mode=RowMode.Radio(platformId==null),open={platformId=null;picker.value=null})
                        ledger.catalog.venturePlatforms.forEach{p->SheetRule();CatalogRow(p.name,mode=RowMode.Radio(platformId==p.id),open={
                            if(deal==null && platformId!=p.id)terms=VentureTermsText(p.terms)
                            platformId=p.id;picker.value=null
                        })}
                    }
                    Label(s("Jumlah perusahaan","SPV subtype"),14,true)
                    ChoiceSegments(listOf(s("Satu","Single company"),s("Beberapa","Multi company")),
                        if(subtype==VentureSubtype.SingleCompany)0 else 1,tag={"venture-subtype-$it"}){
                        subtype=if(it==0)VentureSubtype.SingleCompany else VentureSubtype.MultiCompany
                    }
                    Field(company,s("Perusahaan target (opsional)","Target company (optional)"),"venture-company",caption=true){company=it.take(100)}
                }
                PanelHeading(LajurGlyph.Banknote,s("Modal dan tanggal","Capital and date"))
                if(locked){
                    Label(s("Modal dan ketentuan dikunci setelah investasi awal dicatat.","Capital and terms are locked after the initial event."),12,color=s.muted)
                    CatalogGroup{CatalogRow(s("Pokok","Principal"),amount=deal!!.principal);SheetRule();CatalogRow(s("Biaya masuk","Entry fee"),amount=deal.actualEntryFee)}
                }else{
                    Label(s("Pokok investasi (IDR)","Investment principal (IDR)"),13,true)
                    Field(principal,"IDR","venture-principal",true,18){principal=it}
                    Label(s("Biaya masuk tetap (opsional)","Fixed entry fee (optional)"),13,true)
                    Field(fee,"IDR","venture-entry-fee",true,18){fee=it}
                    PlanningDate(day,null,"venture-investment-date",s("Tanggal investasi","Investment date"),ledger.asOf,picker,
                        latest=ledger.asOf,required=true){it?.let{value->
                        invested=value.toString()
                        if(exit!=null && exit<value)expected=""
                    }}
                    VentureTermFields(terms){terms=it}
                }
                PlanningDate(exit,day,"venture-expected-exit",s("Rencana pencairan (opsional)","Expected exit (optional)"),
                    ledger.asOf,picker){expected=it?.toString().orEmpty()}
                Field(notes,s("Catatan","Notes"),"venture-notes",caption=true){notes=it.take(500)}
            },{
                if(session.ventureError)Label(s("Periksa nama, pokok, tanggal dan ketentuan investasi.","Check name, principal, dates and terms."),13,color=s.red)
                Action(s("Simpan pendanaan","Save deal"),Modifier.fillMaxWidth().testTag("venture-save"),true,valid&&!session.saving){
                    val d=VentureDeal(id,name,day!!,platformId,subtype,company,principal.toLong(),fee.toLongOrNull(),terms.parsed()!!,exit,notes,deal?.events.orEmpty())
                    model.changeVenture({saveVentureDeal(d)},Panel.VentureDealDetail,dealId=id)
                }
            })
        }
        Panel.VentureDealDetail->{
            val d=deal?:return
            val m=remember(d,ledger.asOf){d.metrics(ledger.asOf)}
            var detail by rememberReading("VenturePanel.activity",d.id){mutableStateOf<String?>(null)}
            val event=d.events.firstOrNull{it.id==detail}
            if(event!=null){
                androidx.activity.compose.BackHandler{detail=null}
                DetailHeading(s("Rincian aktivitas","Activity details"),"venture-event-back"){detail=null}
                Card{
                    PanelHeading(LajurGlyph.Activity,s.ventureKind(event.kind),d.name+" · "+s.day(event.date)+" "+event.date.year)
                    if(event.kind==VentureEventKind.Initial)VentureMoney(s("Modal awal","Initial capital"),d.principal)
                    if(event.gross>0)VentureMoney(s("Jumlah sebelum potongan","Gross amount"),event.gross)
                    if(event.nav!=null)VentureMoney(s("Nilai investasi","Investment value"),event.nav)
                    if(event.carry>0)VentureMoney(s("Bagi hasil","Carry"),event.carry)
                    if(event.note.isNotBlank())Label(event.note,14,color=s.muted)
                }
                IntentAction(s("Hapus aktivitas","Delete activity"),Modifier.fillMaxWidth().testTag("venture-event-delete-"+event.id),ActionIntent.Destructive,true){
                    model.update{copy(panel=Panel.VentureEventDelete,ventureEventId=event.id,ventureError=false)}
                }
                return
            }
            val closed=m.status in setOf(VentureStatus.FullyExited,VentureStatus.WrittenOff)
            RevealItem(0){Card{
                PanelHeading(LajurGlyph.Chart,d.name,s.ventureStatus(m.status)+" · "+d.events.size+s(" aktivitas"," events"))
                VentureMoney(s("Nilai investasi","Investment value"),m.nav,27)
                Label(m.navDate?.let{s("Dinilai pada ","Valued on ")+s.day(it)+" "+it.year}
                    ?:s("Catat penilaian setelah dana berubah.","Add a valuation after cash flows."),13,color=s.muted)
                SheetRule()
                ValuePair(s.money(m.paidNet)){Label(s("Modal dan biaya","Net capital and fees"),14,color=s.muted)}
                ValuePair(s.money(m.distributions)){Label(s("Hasil diterima","Net distributions"),14,color=s.muted)}
                if(m.refunds>0)ValuePair(s.money(m.refunds)){Label(s("Modal kembali","Refunds"),14,color=s.muted)}
                m.pnl?.let{ValuePair(s.money(it,true)){Label(s("Untung atau rugi","Profit or loss"),14,true)}}
                if(!closed)Action(if(d.events.isEmpty())s("Catat modal awal","Record initial capital")else s("Catat aktivitas","Record activity"),
                    Modifier.fillMaxWidth().testTag("venture-add-event"),true){model.update{copy(panel=Panel.VentureEventEditor,ventureEventId=null,ventureError=false)}}
            }}
            if(d.events.isNotEmpty()){
                Label(s("Riwayat aktivitas","Activity history"),16,true)
                val events=remember(d.events){d.events.asReversed().sortedByDescending{it.date}}
                var shown by remember(d.id){mutableIntStateOf(6)}
                CatalogGroup{
                    events.take(shown).forEachIndexed{i,e->
                        if(i>0)SheetRule()
                        CatalogRow(s.ventureKind(e.kind),s.day(e.date)+" "+e.date.year,
                            e.nav?:e.gross.takeIf{it>0}?:d.principal.takeIf{e.kind==VentureEventKind.Initial},
                            modifier=Modifier.testTag("venture-event-"+e.id),open={detail=e.id})
                    }
                }
                if(shown<events.size)BareAction(s("Lihat aktivitas lainnya","Show more activity"),
                    Modifier.fillMaxWidth().testTag("venture-events-more")){shown+=6}
            }
            if(d.events.isNotEmpty())InsightFold("venture-cutoff",s("Cek nilai di tanggal lain","Position as of")){
                var text by rememberReading("VenturePanel.text",d){mutableStateOf(ledger.asOf.toString())}
                Field(text,"YYYY-MM-DD","venture-date-review"){text=it.take(10)}
                val state=remember(d,text){runCatching{java.time.LocalDate.parse(text)}.getOrNull()
                    ?.takeIf{it<=ledger.asOf}?.let{d.historyAt(it)}}
                if(state==null)Label(s("Pilih tanggal sejak investasi hingga hari buku.","Choose a day between investment and book date."),13,color=s.red)
                else{
                    Label(s.ventureStatus(state.status),15,true)
                    val cutoff=java.time.LocalDate.parse(text)
                    val visible=d.events.filter{it.date<=cutoff}.sortedByDescending{it.date}
                    Label(s("Peristiwa tercatat ","Recorded events ")+visible.size,14,true,modifier=Modifier.testTag("venture-events-at"))
                    for(e in visible.take(12))CatalogRow(e.date.toString(),e.note.ifBlank{d.name},e.nav?:e.gross)
                    if(visible.size>12)Label(s("12 peristiwa terbaru ditampilkan.","Showing the latest 12 events."),13,color=s.muted)
                    VentureMoney(s("Nilai tercatat","NAV"),state.nav)
                    VentureMoney(s("Hasil diterima","Distributions"),state.distributions)
                    VentureMoney(s("Laba rugi","Profit or loss"),state.pnl)
                }
            }
            if(m.tvpi!=null||m.dpi!=null)Card{
                Label(s("Rasio hasil","Return multiples"),13,true,s.muted)
                Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    Column(Modifier.weight(1f)){Label(s("Nilai total / modal","TVPI"),12,color=s.muted);Label(m.tvpi?.let{String.format(if(s.english)Locale.US else Locale.forLanguageTag("id-ID"),"%.2f×",it)}?:"—",19,true)}
                    Column(Modifier.weight(1f)){Label(s("Distribusi / modal","DPI"),12,color=s.muted);Label(m.dpi?.let{String.format(if(s.english)Locale.US else Locale.forLanguageTag("id-ID"),"%.2f×",it)}?:"—",19,true)}
                }
                Label(s("Modal mencakup biaya bersih. Bagi hasil diisi manual.","Local multiples use net capital and fees; carry is entered manually. Not an automatic waterfall."),12,color=s.muted)
            }
            VentureYieldPanel(ledger.asOf,listOf(d),"deal-yield")
            CatalogGroup{
                CatalogRow(s("Platform","Platform"),ledger.venturePlatform(d.platformId)?.name?:s("Tanpa platform","Independent"));SheetRule()
                CatalogRow(s("Pokok investasi","Principal"),amount=d.principal,glyph=LajurGlyph.Wallet);SheetRule()
                CatalogRow(s("Biaya masuk","Entry fee"),amount=d.actualEntryFee,glyph=LajurGlyph.Tag);SheetRule()
                CatalogRow(s("Biaya dibayar","Fees paid"),amount=m.fees,glyph=LajurGlyph.Cards);SheetRule()
                CatalogRow(s("Bagi hasil","Carry"),amount=m.carry,glyph=LajurGlyph.Transfer)
                if(d.company.isNotBlank()){SheetRule();CatalogRow(d.company)}
                if(d.notes.isNotBlank()){SheetRule();CatalogRow(d.notes)}
            }
            Action(s("Ubah pendanaan","Edit venture"),Modifier.fillMaxWidth().testTag("venture-edit")){model.update{copy(panel=Panel.VentureDealEditor,ventureError=false)}}
            IntentAction(s("Hapus pendanaan","Delete venture"),Modifier.fillMaxWidth().testTag("venture-delete"),ActionIntent.Destructive,true){model.update{copy(panel=Panel.VentureDealDelete,ventureError=false)}}
        }
        Panel.VentureDealDelete->{
            val d=deal?:return
            Confirmation(s("Hapus pendanaan?","Delete deal?"),s("Semua aktivitas pendanaan ini akan dihapus dari perangkat. Saldo jurnal tetap.","All local venture events are removed. Journal balances stay unchanged."),s("Batal","Cancel"),s("Hapus","Delete"),"venture-delete-confirm",!session.saving,session.ventureError,{model.update{back()}},
                subject=d.name+" · "+d.events.size+s(" aktivitas"," events")){
                model.changeVenture({deleteVentureDeal(d.id)},Panel.Venture)
            }
        }
        Panel.VentureEventEditor->{
            val d=deal?:return
            val initial=d.events.isEmpty()
            val id=remember(d.id){UUID.randomUUID().toString()}
            var kind by rememberReading("VenturePanel.form2.kind", id){mutableStateOf(if(initial)VentureEventKind.Initial else VentureEventKind.Distribution)}
            val picker=rememberFormPicker()
            val expanded=picker.value=="kind"
            var date by rememberReading("VenturePanel.form2.date", id){mutableStateOf((if(initial)d.investmentDate else ledger.asOf).toString())}
            var gross by rememberReading("VenturePanel.form2.gross", id){mutableStateOf("")}
            var carry by rememberReading("VenturePanel.form2.carry", id){mutableStateOf("")}
            var nav by rememberReading("VenturePanel.form2.nav", id){mutableStateOf("")}
            var note by rememberReading("VenturePanel.form2.note", id){mutableStateOf("")}
            TrackPageChoices(kind,date,gross,carry,nav,note)
            val carryBearing=kind in setOf(VentureEventKind.Distribution,VentureEventKind.Exit)
            val navRequired=kind in setOf(VentureEventKind.NavUpdate,VentureEventKind.Writedown,VentureEventKind.Exit)
            val grossRequired=kind !in setOf(VentureEventKind.Initial,VentureEventKind.NavUpdate,VentureEventKind.Writedown)
            val parsedDate=runCatching{LocalDate.parse(date)}.getOrNull()
            val event=parsedDate?.let{VentureEvent(id,kind,it,if(grossRequired)gross.toLongOrNull()?:-1 else 0,if(carryBearing)carry.toLongOrNull()?:-1 else 0,if(navRequired)nav.toLongOrNull() else null,note)}
            val valid=event!=null && (!grossRequired || gross.wholeInput()) &&
                (!carryBearing || carry.wholeInput()) && (!navRequired || nav.wholeInput()) && (runCatching{d.copy(events=d.events+event).metrics(ledger.asOf)}.isSuccess)
            FormWithPinnedAction({
                PanelHeading(LajurGlyph.Layers,d.name,s.day(parsedDate?:d.investmentDate))
                if(initial)Label(s("Aktivitas pertama mencatat modal awal.","The first event records initial capital."),13,color=s.muted)
                else DetailChoice(s("Jenis aktivitas","Activity type"),s.ventureKind(kind),Modifier.testTag("venture-event-kind"),expanded=expanded){picker.value=if(expanded)null else "kind"}
                if(expanded)CatalogGroup(picker=true, radioGroup=true){
                    VentureEventKind.entries.filter{it!=VentureEventKind.Initial}.forEachIndexed{i,k->if(i>0)SheetRule();CatalogRow(s.ventureKind(k),mode=RowMode.Radio(kind==k),modifier=Modifier.testTag("venture-kind-"+k.name),open={if(kind!=k){kind=k;gross="";carry="";nav=""};picker.value=null})}
                }
                if(initial){
                    CatalogGroup{CatalogRow(s("Pokok","Principal"),amount=d.principal,glyph=LajurGlyph.Wallet);SheetRule();CatalogRow(s("Biaya masuk","Entry fee"),amount=d.actualEntryFee)}
                }else {
                    PlanningDate(parsedDate,d.investmentDate,"venture-event-date",s("Tanggal aktivitas","Activity date"),
                        ledger.asOf,picker,latest=ledger.asOf,required=true){it?.let{value->date=value.toString()}}
                }
                if(grossRequired){Label(s("Jumlah sebelum potongan (Rp)","Gross amount (IDR)"),13,true);Field(gross,"IDR","venture-event-gross",true,18){gross=it}}
                if(carryBearing){
                    Label(s("Bagi hasil (isi 0 bila tidak ada)","Actual carry (enter 0 if none)"),13,true)
                    Field(carry,"IDR","venture-event-carry",true,18){carry=it}
                    if(gross.wholeInput()&&carry.wholeInput()&&carry.toLong()<=gross.toLong())VentureMoney(s("Hasil diterima","Net distribution"),gross.toLong()-carry.toLong())
                }
                if(navRequired){Label(s("Nilai investasi setelah aktivitas (Rp)","NAV after event (IDR)"),13,true);Field(nav,"IDR","venture-event-nav",true,18){nav=it}}
                Field(note,s("Catatan","Notes"),"venture-event-note"){note=it.take(500)}
                Label(s("Aktivitas lokal di luar rekening jurnal. Perubahan divalidasi terhadap seluruh riwayat.","Local activity outside ledger accounts. Changes are validated against the full timeline."),12,color=s.muted)
            },{
                if(session.ventureError)Label(s("Urutan aktivitas atau nominal tidak valid.","Invalid event order or amount."),13,color=s.red)
                Action(s("Simpan aktivitas","Save activity"),Modifier.fillMaxWidth().testTag("venture-event-save"),true,valid&&!session.saving){
                    event?.let{e->model.changeVenture({addVentureEvent(d.id,e)},Panel.VentureDealDetail,dealId=d.id)}
                }
            })
        }
        Panel.VentureEventDelete->{
            val d=deal?:return
            val e=d.events.firstOrNull{it.id==session.ventureEventId}?:return
            Confirmation(s("Hapus aktivitas?","Delete activity?"),s("Riwayat dihitung ulang. Penghapusan yang membuat urutan tidak valid akan ditolak.","History is replayed. Deletion that invalidates the timeline is rejected."),s("Batal","Cancel"),s("Hapus","Delete"),"venture-event-delete-confirm",!session.saving,session.ventureError,{model.update{back()}},
                subject=listOfNotNull(d.name,s.ventureKind(e.kind),s.day(e.date)+" "+e.date.year,
                    (e.nav?:e.gross.takeIf{it>0}?:d.principal.takeIf{e.kind==VentureEventKind.Initial})?.let{s.money(it)}).joinToString(" · ")){
                model.changeVenture({deleteVentureEvent(d.id,e.id)},Panel.VentureDealDetail,dealId=d.id)
            }
        }
        else->Unit
    }
}
