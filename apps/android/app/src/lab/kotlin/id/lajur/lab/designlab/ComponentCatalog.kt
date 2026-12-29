package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import id.lajur.mobile.parseLabAmount

internal enum class LabPage(val idTitle:String,val enTitle:String,val glyph:LajurGlyph) {
    Garage("Garasi Astra","Astra Garage",LajurGlyph.Vehicle),
    Glass("Kaca dan permukaan","Glass and surfaces",LajurGlyph.Layers),
    Actions("Tombol dan konfirmasi","Buttons and confirmation",LajurGlyph.Checklist),
    Options("Pilihan dan sakelar","Selection and switches",LajurGlyph.Sliders),
    Form("Formulir dan nominal","Forms and amounts",LajurGlyph.Banknote),
    Picker("Pemilih di dalam panel","In-sheet picker",LajurGlyph.List),
    Motion("Grafik dan gerak","Charts and motion",LajurGlyph.Chart),
    Studio("Studio gerak","Motion Studio",LajurGlyph.Layers),
    Calibration("Kalibrasi sesi","Session tuning",LajurGlyph.Gear)
}

// Only the lab overlay sees these preferences. No book, entry or settings write.
@Stable
internal class LabOptions(
    destination:MutableState<LabPage?>,night:MutableState<Boolean>,big:MutableState<Boolean>,
    reduced:MutableState<Boolean>
){
    var page by destination
    var dark by night
    var large by big
    var quiet by reduced
    val nested=mutableStateOf(false)

    fun back(){
        if(nested.value)nested.value=false else page=null
    }
}
internal val LocalDesignLab=staticCompositionLocalOf<LabOptions?>{null}

@Composable
internal fun DesignLabEnvironment(content:@Composable ()->Unit){
    val base=style
    val page=rememberSaveable{mutableStateOf<LabPage?>(null)}
    val dark=rememberSaveable{mutableStateOf(base.dark)}
    val large=rememberSaveable{mutableStateOf(false)}
    val quiet=rememberSaveable{mutableStateOf(false)}
    val options=remember{LabOptions(page,dark,large,quiet)}
    // Direct links from the Studio keep the same speed and profile. Returning to
    // the catalog or disposing the sheet restores the session's original settings.
    val clock = LocalMotionClock.current
    if (BuildConfig.DEBUG && clock != null && options.page != null) {
        DisposableEffect(clock) {
            val savedProfile = clock.preferences.profile
            val savedSpeed = clock.studioSpeed
            onDispose {
                clock.studioSpeed = savedSpeed
                clock.preferences.profile = savedProfile
            }
        }
    }
    val palette=remember(base,options.dark){Style(options.dark,base.english,base.accent,base.masked,base.tone)}
    val density=LocalDensity.current
    val preview=remember(density,options.large){
        if(options.large)Density(density.density,maxOf(1.5f,density.fontScale)) else density
    }
    val reduced=LocalReducedMotion.current || options.quiet
    CompositionLocalProvider(LocalStyle provides palette,LocalDesignLab provides options,
        LocalDensity provides preview,LocalReducedMotion provides reduced,
        id.lajur.mobile.LocalAmountMotion provides !reduced,content=content)
}

@Composable
internal fun ComponentCatalog(tuning:Tuning,opticalPreview:Boolean): Unit = LajurSlot(UiPart.Catalog) {
    val s=style
    val lab=requireNotNull(LocalDesignLab.current)
    val page=lab.page
    if(page==null){
        Card(Modifier.testTag("lab-catalog")){
            PanelHeading(LajurGlyph.Tiles,s("Contoh komponen","Component examples"),
                s("Data rekaan · saldo tetap","Sample data · balance unchanged"))
            ChoiceSegments(listOf(s("Terang","Light"),s("Gelap","Dark")),if(lab.dark)1 else 0,
                tag={"lab-theme-"+it}){lab.dark=it==1}
            LabSwitch(s("Teks besar","Large text"),lab.large,"lab-large"){lab.large=!lab.large}
            val forced=LocalReducedMotion.current && !lab.quiet
            LabSwitch(s("Kurangi gerakan","Reduce motion"),LocalReducedMotion.current,"lab-quiet",!forced){lab.quiet=!lab.quiet}
        }
        CatalogGroup{
            LabPage.entries.filterNot{it==LabPage.Calibration || (it==LabPage.Studio && !BuildConfig.DEBUG)}.forEachIndexed{i,p->
                if(i>0)SheetRule()
                CatalogRow(s(p.idTitle,p.enTitle),glyph=p.glyph,modifier=Modifier.testTag("lab-open-"+p.name),
                    open={lab.page=p})
            }
        }
        Label(s("Alat pengujian","Testing tools"),15,true,s.muted)
        CatalogGroup{
            CatalogRow(s(LabPage.Calibration.idTitle,LabPage.Calibration.enTitle),
                s("Kaca, sudut, pengukuran dan JSON","Glass, corners, measurements and JSON"),
                glyph=LabPage.Calibration.glyph,modifier=Modifier.testTag("lab-open-Calibration"),
                open={lab.page=LabPage.Calibration})
        }
        return@LajurSlot
    }
    when(page){
        LabPage.Garage->GarageGallery()
        LabPage.Glass->{
            var variant by rememberSaveable{mutableIntStateOf(0)}
            val flat=variant==2 || tuning.solid || LocalFlatControls.current || !opticalPreview
            val available=LocalGlassSource.current!=null && !flat
            ChoiceSegments(listOf(s("Kaca","Glass"),s("Air","Water"),s("Solid","Solid")),variant,
                tag={"lab-material-"+it}){variant=it}
            CompositionLocalProvider(LocalFlatControls provides flat){
                NavigationPreview(if(variant==1)NavigationStyle.Water else NavigationStyle.Clear)
            }
            Card{
                Label(when{
                    variant==2->s("Permukaan solid","Solid surface")
                    !available->s("Kaca tidak tersedia pada sesi ini","Glass unavailable in this session")
                    else->s("Latar contoh tersedia","Sample backdrop available")
                },15,true,modifier=Modifier.testTag("lab-optics-status"))
                Label(s("Amati tepi bilah, ikon terpilih dan tombol tambah. Gunakan ponsel untuk menilai kejernihan.",
                    "Compare the rail, selection and add button. Check clarity on a phone."),13,color=s.muted)
            }
            Label(s("Kontrol di dalam panel","Inside the sheet"),15,true)
            CatalogGroup{
                CatalogRow(s("Latar isi","Content surface"),s("Teks dan nominal tetap solid","Solid text and amounts"),glyph=LajurGlyph.Layers)
                SheetRule()
                CatalogRow(s("Saldo contoh","Example balance"),amount=1250000L,glyph=LajurGlyph.Wallet)
            }
        }
        LabPage.Actions->{
            var confirm by lab.nested
            var removed by rememberSaveable{mutableStateOf(false)}
            var saved by rememberSaveable{mutableStateOf(false)}
            var busy by remember{mutableStateOf(false)}
            if(busy)LaunchedEffect(Unit){kotlinx.coroutines.delay(900);saved=true;busy=false}
            if(confirm){
                Confirmation(s("Hapus contoh?","Delete example?"),
                    s("Hanya contoh di halaman ini yang dihapus.","Only this example is removed."),
                    s("Batal","Cancel"),s("Hapus contoh","Delete example"),"lab-confirm",true,false,{confirm=false},
                    subject=s("Makan siang","Lunch")){
                    confirm=false;removed=true;saved=false
                }
            }else if(removed){
                EmptyPanel(LajurGlyph.Trash,s("Contoh dihapus","Example removed"),
                    s("Buku dan riwayat transaksi tetap sama.","Your journal is unchanged.")){
                    Action(s("Pulihkan contoh","Restore example"),Modifier.fillMaxWidth().testTag("lab-restore"),true){removed=false}
                }
            }else{
                Card{
                    PanelHeading(LajurGlyph.Tag,s("Makan siang","Lunch"),when{
                        busy->s("Menyimpan contoh…","Saving example…")
                        saved->s("Tersimpan di lab","Saved in the lab")
                        else->s("Belum disimpan","Unsaved")
                    })
                    FittedRollingMoney(35000L,28)
                    Action(if(busy)s("Menyimpan…","Saving…")else s("Simpan contoh","Save example"),
                        Modifier.fillMaxWidth().testTag("lab-save"),true,!busy && !saved){busy=true}
                    Action(s("Atur ulang","Reset"),Modifier.fillMaxWidth().testTag("lab-reset"),enabled=saved){saved=false}
                }
                IntentAction(s("Hapus contoh","Delete example"),Modifier.fillMaxWidth().testTag("lab-delete"),
                    ActionIntent.Destructive,!busy){confirm=true}
            }
        }
        LabPage.Options->{
            var kind by rememberSaveable{mutableStateOf<Kind?>(Kind.Expense)}
            var selected by rememberSaveable{mutableStateOf(false)}
            var second by rememberSaveable{mutableStateOf(true)}
            var alerts by rememberSaveable{mutableStateOf(true)}
            Label(s("Jenis transaksi","Transaction type"),14,true)
            KindTrack(kind,includeAll=true){kind=it}
            Label(s("Tag · boleh lebih dari satu","Tags · select any"),14,true)
            CatalogGroup{
                CatalogRow(s("Harian","Daily"),mode=RowMode.Check(selected),
                    modifier=Modifier.testTag("lab-daily"),open={selected=!selected})
                SheetRule()
                CatalogRow(s("Pribadi","Personal"),mode=RowMode.Check(second),
                    modifier=Modifier.testTag("lab-personal"),open={second=!second})
            }
            Card{
                LabSwitch(s("Pengingat contoh","Example reminder"),alerts,"lab-switch"){alerts=!alerts}
                Label(s("Pilih transaksi","Select entry"),13,true,s.muted)
                var row by rememberSaveable{mutableStateOf(false)}
                val signed=if(kind==null || kind==Kind.Expense)-35000L else 35000L
                BookJournalRow(JournalItem(s("Catatan contoh","Example entry"),signed,kind!=Kind.Transfer),
                    "lab-row",{SelectionGlyph(row,multiple=true)},{row=!row},selected=row){
                    Label(kind?.let{s.kind(it)}?:s.kind(Kind.Expense),color=s.muted)
                }
            }
        }
        LabPage.Form->{
            var digits by remember{mutableStateOf("1250000")}
            var mask by rememberSaveable{mutableStateOf(false)}
            var applied by remember{mutableLongStateOf(1250000L)}
            val amount=parseLabAmount(digits)
            Card{
                Label(s("Nominal contoh","Sample amount"),14,true)
                if(mask || s.masked)Label(MASKED_AMOUNT,28,true)
                else FittedRollingMoney(applied,28)
                LabSwitch(s("Samarkan contoh","Hide example"),mask || s.masked,"lab-hide",!s.masked){mask=!mask}
            }
            if(!mask && !s.masked){
                Label(s("Masukkan rupiah","Enter rupiah"),14,true)
                Field(digits,s("Nominal","Amount"),"lab-amount",numeric=true){digits=it.take(16)}
                if(amount==null || amount<=0L)Label(s("Masukkan nominal lebih dari nol.","Enter an amount above zero."),
                    13,true,s.red,Modifier.testTag("lab-amount-error"))
                BareAction(s("Coba nominal panjang","Try a long amount"),Modifier.fillMaxWidth().testTag("lab-long")){
                    digits="987654321000"
                }
                Action(s("Terapkan nominal","Apply amount"),Modifier.fillMaxWidth().testTag("lab-apply"),true,
                    amount!=null && amount>0L && amount!=applied){applied=requireNotNull(amount)}
            }
        }
        LabPage.Picker->LabPicker()
        LabPage.Motion->{
            var replay by rememberSaveable{mutableIntStateOf(0)}
            var slow by rememberSaveable{mutableStateOf(false)}
            var amount by rememberSaveable{mutableLongStateOf(1250000L)}
            val reduced=LocalReducedMotion.current
            val phase=rememberReveal(replay,if(slow)Motion.RevealDuration*3 else Motion.RevealDuration)
            Card{
                Row(verticalAlignment=Alignment.CenterVertically){
                    Label(s("Saldo contoh","Sample balance"),15,true,modifier=Modifier.weight(1f))
                    LajurIconButton(s("Ulangi gerak masuk","Replay entrance"),{replay++},
                        Modifier.testTag("lab-replay"),enabled=!reduced){LajurIcon(LajurGlyph.Repeat,s.text)}
                }
                if(reduced)Label(s("Gerak dikurangi","Motion reduced"),13,color=s.muted)
                else LabSwitch(s("Perlambat gerak masuk","Slow entrance"),slow,"lab-slow"){slow=!slow}
                CompositionLocalProvider(LocalReveal provides phase,LocalBeat provides 0){
                    RevealItem(0){FittedRollingMoney(amount,28)}
                    if(!s.masked)RevealItem(1){RatioRail(listOf(amount.toDouble() to s.green,2500000.0-amount to s.muted))}
                }
                Action(s("Ubah nominal","Change amount"),Modifier.fillMaxWidth().testTag("lab-change"),true){
                    amount=if(amount==1250000L)1875000L else 1250000L
                }
            }
            if(!s.masked)Card{
                Label(s("Geser untuk melihat saldo","Slide to see balances"),15,true)
                val points=remember(s.english){listOf(840000L,1180000L,910000L,1250000L,1460000L,1310000L,1875000L)
                    .mapIndexed{i,value->ProjectionSample(i/6f,value,s("Hari ","Day ")+(i+1))}}
                ProjectionChart(points,points.lastIndex,"lab-chart")
            }
        }
        LabPage.Studio->if(BuildConfig.DEBUG) MotionStudio()
        LabPage.Calibration->Unit
    }
}

@Composable
private fun LabSwitch(label:String,value:Boolean,tag:String,enabled:Boolean=true,change:()->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
        Label(label,14,modifier=Modifier.weight(1f))
        SmallToggle(value,enabled,tag,label,change)
    }
}

@Composable
private fun LabPicker(){
    val s=style
    val options=listOf(s("Dompet tunai","Cash wallet"),s("Rekening utama","Main account"),s("Tabungan","Savings"))
    var account by rememberSaveable{mutableIntStateOf(0)}
    var picking by requireNotNull(LocalDesignLab.current).nested
    var expanded by rememberSaveable{mutableStateOf(false)}
    if(picking){
        fun cancel(){picking=false}
        var query by remember{mutableStateOf("")}
        Label(s("Pilih rekening","Choose account"),17,true)
        SearchEntry(query,s("Cari rekening","Find account"),"lab-search"){query=it.take(80)}
        val visible=options.indices.filter{options[it].contains(query.trim(),true)}
        if(visible.isEmpty())Card{
            Label(s("Rekening tidak ditemukan","No matches"),15,true,modifier=Modifier.testTag("lab-none"))
            Label(s("Coba nama lain atau kosongkan pencarian.","Try another name or clear the search."),13,color=s.muted)
        }else CatalogGroup(radioGroup=true){
            visible.forEachIndexed{i,index->
                if(i>0)SheetRule()
                CatalogRow(options[index],mode=RowMode.Radio(index==account),modifier=Modifier.testTag("lab-option-"+index),
                    open={account=index;picking=false})
            }
        }
        BareAction(s("Batal memilih","Cancel selection"),Modifier.fillMaxWidth().testTag("lab-cancel")){cancel()}
    }else{
        CatalogGroup{
            CatalogRow(s("Rekening","Account"),options[account],glyph=LajurGlyph.Wallet,
                modifier=Modifier.testTag("lab-account"),open={expanded=false;picking=true})
        }
        CatalogGroup{
            CatalogRow(s("Rincian saldo","Balance details"),mode=RowMode.Disclosure(expanded),
                modifier=Modifier.testTag("lab-expand"),open={expanded=!expanded})
            MotionVisibility(expanded){
                Column(Modifier.padding(LajurSpacing.inset),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    Label(options[account],14,true,modifier=Modifier.testTag("lab-picked"))
                    FittedRollingMoney(listOf(75000L,1250000L,3750000L)[account],23)
                }
            }
        }
        BackHandler(expanded){expanded=false}
    }
}
