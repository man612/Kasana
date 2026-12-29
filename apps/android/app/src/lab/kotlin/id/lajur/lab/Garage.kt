package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import java.util.Locale

internal val graphite = pigment("#1B1E23")
internal val studioInk = pigment("#152031")
internal val night = pigment("#090C10")
internal val mist = pigment("#C0C5CF")
internal val snow = pigment("#FAFAFA")

internal val garageNumbers = FontFamily(Font(R.font.garage_inter500,FontWeight.Medium),
    Font(R.font.garage_inter575,FontWeight(575)),Font(R.font.garage_inter600,FontWeight.SemiBold))
internal val garageSans = FontFamily(Font(R.font.garage_jakarta500,FontWeight.Medium),
    Font(R.font.garage_jakarta650,FontWeight(650)),Font(R.font.garage_jakarta730,FontWeight(730)))
internal fun Style.percentGarage(value:Double) =
    String.format(if(english) Locale.US else Locale.forLanguageTag("id-ID"),"%.1f%%",value)

@Composable internal fun GarageLabel(text:String, size:Float, modifier:Modifier=Modifier,
    color:Color=snow, weight:Int=500, numeric:Boolean=false, lines:Int=1, spacing:Float=0f, leading:Float?=null): Unit = LajurSlot(UiPart.Label) {
    BasicText(text,modifier,style=LocalLajurUi.current.typography(UiPart.Label, TextStyle(color=color,fontSize=size.sp,
        fontFamily=if(numeric)garageNumbers else garageSans,fontWeight=FontWeight(weight),
        letterSpacing=spacing.em,lineHeight=leading?.sp ?: TextUnit.Unspecified)),maxLines=lines,overflow=TextOverflow.Ellipsis)
}

@Composable internal fun GarageIcon(res:Int,color:Color=snow,dp:Int=19,modifier:Modifier=Modifier): Unit = LajurSlot(UiPart.Icon) {
    Image(painterResource(res),null,modifier.size(dp.dp),colorFilter=ColorFilter.tint(color))
}

@Composable internal fun GarageRound(icon:Int,label:String,modifier:Modifier=Modifier,
    ink:Color=snow,face:Color=enamel.copy(.05f),diameter:Int=44,enabled:Boolean=true,
    iconDp:Int=19,shine:Float=.08f,shift:Float=0f,click:()->Unit): Unit = LajurSlot(UiPart.IconButton) {
    val step=icon==R.drawable.garage_minus || icon==R.drawable.garage_plus
    val highlight=when {
        face==Color.Transparent || face==enamel -> 0f
        step -> .16f
        else -> shine
    }
    Box(modifier.offset(x=shift.dp).size(max(48,diameter).dp).semantics{contentDescription=label}
        .motionIconClick(enabled){click()},Alignment.Center) {
        Box(Modifier.size(diameter.dp).then(if(step)Modifier.shadow(3.dp,CircleShape) else Modifier)
            .garageFace(if(step)pigment("#24272C")else face,highlight),Alignment.Center) {
            GarageIcon(icon,ink.copy(if(enabled)1f else .35f),if(step)17 else iconDp)
        }
    }
}

@Composable internal fun GarageAmount(value:Long,size:Float,ink:Color,modifier:Modifier=Modifier,compact:Boolean=false,end:Boolean=false): Unit = LajurSlot(UiPart.Money) {
    val s=style
    val formatted=s.money(value)
    val digits=formatted.substringAfter("Rp")
    val prefix=if(s.masked)"" else formatted.substringBefore("Rp")+"Rp "
    val roll=id.lajur.mobile.rememberDigitRoll(prefix+digits,!s.masked && !LocalReducedMotion.current)
    BoxWithConstraints(modifier.fillMaxWidth(),if(compact)Alignment.CenterStart else if(end)Alignment.CenterEnd else Alignment.Center) {
        val scale=LocalDensity.current.fontScale
        val fit=min(size,maxWidth.value/(scale*(digits.count{it.isDigit()||it=='•'}*.65f+digits.count{it=='.'||it==','}*.28f+1.25f)))
        BasicText(buildAnnotatedString {
            if(!s.masked)withStyle(SpanStyle(fontSize=(fit*if(compact).64f else .61f).sp,letterSpacing=(-.045).em,color=if(ink==snow)pigment("#DADDE2")else pigment("#263142"))){append(prefix)}
            append(digits)
        },modifier=Modifier.then(roll.paint),onTextLayout={roll.layout=it},style=TextStyle(fontSize=fit.sp,color=ink,fontFamily=garageNumbers,fontWeight=FontWeight(575),
            letterSpacing=if(compact)(-.05).em else if(ink==snow)(-.019).em else (-.036).em),maxLines=1)
    }
}

@Composable internal fun GarageDelta(n:Long,base:Long,label:String,day:Boolean=false,accent:Color=pigment("#9BD3FF"),start:Boolean=false) {
    val s=style
    val ink=if(day)pigment("#364458") else mist
    val d=n-base
    Row(Modifier.fillMaxWidth().padding(horizontal=if(start)0.dp else 9.dp),horizontalArrangement=if(start)Arrangement.Start else Arrangement.Center,
        verticalAlignment=Alignment.CenterVertically) {
        if(s.masked) GarageLabel(s("Nilai disembunyikan","Amounts hidden"),12f,color=ink)
        else {
            val tint=if(day)ink else accent
            Row(Modifier.background(if(day)snow.copy(.44f) else if(start)pigment("#4F97EF").copy(.13f) else tint.copy(.12f),GarageCapsule)
                .padding(horizontal=7.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                if(d!=0L) GarageIcon(if(d<0) R.drawable.garage_arrow_down_right else R.drawable.garage_arrow_up_right,tint,if(start)15 else 13)
                GarageLabel(if(base==0L)"—" else s.percentGarage(abs(d)*100.0/base),if(start)12f else 11.5f,color=tint,weight=600,numeric=true)
            }
            Spacer(Modifier.width(LajurSpacing.space(7)))
            GarageLabel(s.money(abs(d))+" "+label,12f,color=ink,lines=3)
        }
    }
}

internal class GarageUndo(val original:Ledger,val corrected:Ledger,val id:String,
    val photo:android.graphics.Bitmap?=null,val tone:Int?=null)
internal class GarageVisit(basis:MutableState<Boolean>) {
    var selected by mutableStateOf<String?>(null)
    var difference by basis
    var subset by mutableStateOf(emptySet<String>())
    var search by mutableStateOf("")
    var transfer by mutableStateOf<Rect?>(null)
    var undo by mutableStateOf<GarageUndo?>(null)
    var chart by mutableStateOf(false)
    var editIdentity by mutableStateOf(false)
    var direction by mutableIntStateOf(1)
}

@Composable internal fun GaragePage(session:Session,book:Ledger,model:LabModel,up:()->Unit): Unit = LajurSlot(UiPart.Vehicle) {
    val media=model.garageMedia
    val basis=rememberReading("garage-basis"){mutableStateOf(false)}
    val visit=remember(model){ GarageVisit(basis) }
    val s=style
    val context=LocalContext.current
    val panel=session.panel
    val vehicle=book.vehicle(session.selectedVehicleId)
    val creating=panel==Panel.VehicleCreate
    val editing=panel==Panel.VehicleEdit
    val deleting=panel==Panel.VehicleDelete
    val list=panel==Panel.Inventory || creating || vehicle==null
    var filtering by remember(panel){mutableStateOf(false)}
    val cover=creating || editing || deleting || filtering
    LaunchedEffect(book,panel) {
        if(!editing)visit.editIdentity=false
        if(visit.undo?.corrected!==book || panel==Panel.VehicleCreate)visit.undo=null
        if(panel==Panel.VehicleDetail && vehicle!=null && vehicle.id !in visit.subset){
            visit.subset=emptySet()
        }
        if(panel==Panel.Inventory && visit.subset.isNotEmpty()){
            visit.subset=visit.subset.intersect(book.catalog.vehicles.map{it.id}.toSet())
        }
    }
    val listState=androidx.compose.foundation.lazy.rememberLazyListState()
    val studioVisible by remember(listState){derivedStateOf{listState.firstVisibleItemIndex==0}}
    val lightStatus=list && !cover && studioVisible
    GarageBars(lightStatus)
    val title=s("Garasi","Garage")
    LaunchedEffect(media) { media.ready=withContext(Dispatchers.IO){ context.garageDir().isDirectory } }
    fun select(p:VehicleProfile,from:Rect?) {
        visit.direction=if(list || book.catalog.vehicles.indexOf(p)>=book.catalog.vehicles.indexOf(vehicle))1 else -1
        visit.selected=p.id
        visit.transfer=from
        visit.undo=null
        model.update {
            if(ledger!==book || this.panel!=panel)this else copy(panel=Panel.VehicleDetail,
                selectedVehicleId=p.id,vehicleIssue=null,groupReturnId=if(list)null else groupReturnId)
        }
    }
    val local=remember(s){Style(true,s.english,s.accent,s.masked,s.tone)}
    val statusInset=WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    Box(Modifier.fillMaxSize().background(if(list)graphite else night).drawBehind {
        if(lightStatus)drawRect(pigment("#DBE3EE"),size=Size(size.width,statusInset))
    }.testTag("sheet")
        .windowInsetsPadding(WindowInsets.safeDrawing).imePadding(),Alignment.TopCenter) {
        Column(Modifier.widthIn(max=540.dp).fillMaxSize().testTag("page-"+panel?.name)
            .semantics { paneTitle=title;isTraversalGroup=true }) {
            SheetSaveWarning(model,session)
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w=maxWidth.value
                val h=maxHeight.value
                val eye:()->Unit={model.update{copy(walletHidden=!walletHidden)}}
                val backdrop=if(cover)Modifier.garageBackdrop().clearAndSetSemantics{} else Modifier
                if(list) {
                    Column(Modifier.fillMaxSize()){
                        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).then(backdrop)){
                            GarageList(listState,book,media,visit,w,maxHeight.value,up,eye,::select,{filtering=true}) {
                                visit.transfer=null
                                model.update{copy(panel=Panel.VehicleCreate,selectedVehicleId=null,vehicleIssue=null,groupReturnId=null)}
                            }
                        }
                        if(!cover)Box(Modifier.fillMaxWidth()){GarageDeleteUndo(book,visit,model)}
                    }
                } else {
                    CompositionLocalProvider(LocalStyle provides local) {
                        Box(Modifier.fillMaxSize().then(backdrop)){
                            key(vehicle.id) {
                                GarageDetail(session,book,model,vehicle,visit,w,h,up,eye) { select(it,null) }
                            }
                        }
                    }
                }
                CompositionLocalProvider(LocalStyle provides local) {
                    GarageOverlay(filtering,Modifier.fillMaxSize()){
                        GarageSelection(book,media,visit,filtering,eye){filtering=false}
                    }
                    if(creating || editing && vehicle!=null)key(panel,vehicle?.id) {
                        androidx.activity.compose.BackHandler { if(!session.saving)up() }
                        GarageVehicleForm(session,book,model,if(creating)null else vehicle,up,eye,editing && visit.editIdentity)
                    }
                    if(deleting && vehicle!=null) {
                        val allowed=book.canDeleteVehicle(vehicle.id)
                        GarageDecision(Decision.Delete,book.vehicleAccount(vehicle.id).name+" · "+vehicle.make+" "+vehicle.model,
                            when{
                                !allowed->s.vehicleError(VehicleIssue.History)
                                session.vehicleIssue!=null->s.vehicleError(session.vehicleIssue)
                                else->s("Aset dan penyesuaian nilainya dihapus. Kas tetap.","Remove this asset and its adjustments. Cash stays unchanged.")
                            },"vehicle-delete-confirm",up,{
                                model.applyVehicle(VehicleChange.Delete(vehicle.id)){visit.undo=it}
                            },!session.saving,allowed,art={GarageThumb(media,vehicle,Modifier.size(178.dp,124.dp))}){
                            GarageAmount(book.vehicleBalance(vehicle.id),19f,snow)
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun GarageEye(onDay:Boolean,toggle:()->Unit): Unit = LajurSlot(UiPart.Privacy) {
    val s=style
    GarageRound(if(s.masked)R.drawable.garage_eye_off else R.drawable.garage_eye,
        if(s.masked)s("Tampilkan nilai","Reveal values") else s("Sembunyikan nilai","Hide values"),
        Modifier.testTag("garage-privacy"),if(onDay)pigment("#161E2A") else snow,enamel.copy(if(onDay).404f else .047f),shine=if(onDay).66f else .063f,click=toggle)
}

@Composable private fun GarageList(state:androidx.compose.foundation.lazy.LazyListState,book:Ledger,media:GarageMedia,visit:GarageVisit,w:Float,h:Float,
    up:()->Unit,eye:()->Unit,pick:(VehicleProfile,Rect?)->Unit,filter:()->Unit,create:()->Unit) {
    val s=style
    val all=book.catalog.vehicles
    val vehicles=remember(all,visit.subset){
        if(visit.subset.isEmpty())all else all.filter{it.id in visit.subset}.ifEmpty{all}
    }
    val scoped=visit.subset.isNotEmpty() && vehicles!==all
    val total=remember(book,vehicles){ vehicles.sumOf{book.vehicleBalance(it.id)} }
    val cost=remember(vehicles){ vehicles.sumOf{it.purchasePrice} }
    val stage=w*if(h<=790).55f else .58f
    val edge=(w*.05f).dp
    val reduced=LocalReducedMotion.current
    val large=LocalDensity.current.fontScale>1.18f
    val list=remember(vehicles,book,visit.search,s.english){
        vehicles.filter{book.garageMatches(it,visit.search,s)}
    }
    val first=if(visit.search.isNotBlank())list.firstOrNull()?.id else visit.selected
    var help by remember{mutableStateOf(false)}
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var loading by remember{mutableStateOf(false)}
    val progress=remember{mutableFloatStateOf(0f)}
    var failed by remember{mutableStateOf(false)}
    val importer=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){ uri->
        if(uri!=null)scope.launch {
            progress.floatValue=0f
            loading=true
            val ok=withContext(Dispatchers.IO) {
                runCatching{requireNotNull(context.contentResolver.openInputStream(uri)).use{installGarageCatalog(context,it){part->progress.floatValue=part}}}.isSuccess
            }
            media.ready=ok
            loading=false
            failed=!ok
        }
    }
    val topH=if(h<=790)150f else 166.6f
    val preferred=(w*(if(h<=790).179f else .197f)).coerceIn(72f,94f)
    val rowH=if(vehicles.size==4)min(preferred,((h-topH-stage-137)/4).coerceAtLeast(64f))else preferred
    val top=topH
    val empty=vehicles.isEmpty()
    val initialBasis=remember{visit.difference}
    var changed by remember{mutableStateOf(false)}
    LaunchedEffect(visit.difference){if(initialBasis!=visit.difference)changed=true}
    val basisTime=garageTime(Motion.Scrim,visit.difference)
    LazyColumn(Modifier.fillMaxSize().testTag("garage-list"),state=state) {
        item("studio",contentType="stage") {
            Box(Modifier.fillMaxWidth().layout{measurable,constraints->
                val stageView=measurable.measure(constraints)
                layout(stageView.width,stageView.height-24.dp.roundToPx()){stageView.place(0,0)}
            }.background(pigment("#DBE3EE"))) {
                Image(painterResource(R.drawable.garage_studio),null,Modifier.matchParentSize(),contentScale=ContentScale.FillBounds)
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Column(Modifier.fillMaxWidth().heightIn(min=top.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth().padding(horizontal=(w*.044f).dp).padding(top=if(h<=790)3.dp else 11.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                            GarageRound(R.drawable.garage_arrow_left,s("Kembali","Back"),Modifier.testTag("close"),pigment("#161E2A"),enamel.copy(.404f),shine=.66f,click=up)
                            GarageLabel(s("Garasi","Garage"),16f,Modifier.testTag("sheet-title").semantics{heading()},studioInk,730)
                            GarageEye(true,eye)
                        }
                        Spacer(Modifier.height(if(h<=790)3.dp else 12.dp))
                        GarageLabel(if(scoped)s("Total pilihan","Selected value")else s("Total nilai kendaraan","Total vehicle value"),12f,color=pigment("#425062"),weight=650)
                        GarageAmount(total,w*.105f,studioInk,Modifier.padding(horizontal=edge).heightIn(min=(w*.147f).dp))
                        if(!empty)GarageDelta(total,cost,s("sejak beli","since purchase"),true)
                    }
                    if(!empty) GarageStudio(book,vehicles,media,first,visit,stage,pick)
                    else Box(Modifier.fillMaxWidth().height((stage+32).dp),Alignment.Center) {
                        GarageLabel(s("Belum ada kendaraan","No vehicles yet"),18f,color=studioInk,weight=650)
                    }
                }
                // Fade into the graphite list before row one. A shadow on this overlay cuts across the vehicle name.
                val rim=SoftCorner(48.dp,topOnly=true)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(90.dp).offset(y=58.dp)
                    .clip(rim).background(graphite)
                    .background(Brush.verticalGradient(0f to snow.copy(.035f),.76f to Color.Transparent)).weave(68.dp,.027f)
                    .border(1.dp,Brush.verticalGradient(0f to snow.copy(.19f),.54f to Color.Transparent),rim))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=edge).heightIn(min=53.dp),verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget).testTag("garage-filter")
                    .semantics{if(!empty)contentDescription=s("Pilih kendaraan dan tampilan","Select vehicles and display")}
                    .motionClick(!empty){filter()},verticalAlignment=Alignment.CenterVertically){
                    GarageLabel("${list.size} "+if(scoped)s("dipilih","selected")else s("kendaraan","vehicles"),
                        16f,Modifier.weight(1f,false),weight=730,lines=2)
                    if(!empty)GarageIcon(R.drawable.garage_chevron_down,mist,16,Modifier.padding(start=5.dp))
                }
                if(!empty) GaragePillTabs(
                    listOf(s("Nilai kini","Current"),s("Sejak beli","Change")),
                    if(visit.difference)1 else 0,"basis",(w*.186f).coerceIn(70f,98f).dp,
                    small=large,tags=listOf("garage-now","vehicle-cost")
                ){visit.difference=it==1}
            }
            if(!media.ready && vehicles.any{it.studioModel()!=null}) {
                if(loading)Box(Modifier.padding(horizontal=edge)){ GarageProgress(progress.floatValue) }
                GarageLabel(when {
                    loading->s("Memeriksa katalog…","Checking catalog…")
                    failed->s("ZIP tidak cocok. Pilih Katalog-Garasi.zip.","Select the original Katalog-Garasi.zip.")
                    else->s("Muat foto contoh · Katalog-Garasi.zip","Load sample images · Katalog-Garasi.zip")
                },14f,Modifier.padding(horizontal=edge).fillMaxWidth().garageChange(loading to failed).testTag("garage-import")
                    .motionClick(!loading){importer.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))}
                    .padding(vertical=LajurSpacing.inset),pigment("#A3D4FF"),650,lines=3)
            }
            if(all.size>=6 || visit.search.isNotEmpty())Box(Modifier.padding(horizontal=edge)) {
                GarageSearch(visit.search,s("Cari nama, model, atau tahun","Find name, model or year"),"garage-search"){visit.search=it}
            }
            if(list.isEmpty())GarageLabel(if(empty)s("Tambahkan kendaraan untuk mencatat nilainya.","Add your first vehicle.")
                else s("Kendaraan tidak ditemukan.","No results."),14f,Modifier.padding(edge),mist,lines=3)
        }
        itemsIndexed(list,key={_,p->"vehicle-"+p.id},contentType={_,_->"vehicle"}) { i,p->
            val n=book.vehicleBalance(p.id)
            val d=n-p.purchasePrice
            var bounds by remember{mutableStateOf<Rect?>(null)}
            val amount=s.money(if(visit.difference)d else n,visit.difference)
            val placement=if(reduced) Modifier else Modifier.animateItem(
                fadeInSpec=tween(Motion.FilterChipDuration),fadeOutSpec=null,
                placementSpec=spring(Motion.TravelDamping,Motion.LayoutStiffness))
            Row(placement.fillMaxWidth().padding(horizontal=edge).heightIn(min=rowH.dp)
                .testTag((if(visit.difference)"vehicle-cost-" else "vehicle-row-")+p.id).motionClick{pick(p,bounds)},
                verticalAlignment=Alignment.CenterVertically) {
                GarageThumb(media,p,Modifier.size((w*.19f).dp,(w*.14f).dp).onGloballyPositioned{bounds=it.boundsInRoot()})
                Spacer(Modifier.width((w*.03f).dp))
                Box(Modifier.weight(1f)) {
                    if(i>0)Box(Modifier.fillMaxWidth().height(1.dp).background(snow.copy(.08f)))
                    @Composable fun name(mod:Modifier) {
                        Column(mod,verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                            GarageLabel(book.vehicleAccount(p.id).name,14.5f,weight=650)
                            GarageLabel("${p.make} ${p.model} ${p.trim}".trim()+" · "+p.year,11f,color=mist)
                        }
                    }
                    @Composable fun price() {
                        Column(Modifier.graphicsLayer{
                            val t=if(changed || visit.difference!=initialBasis)basisTime.value.garagePhase(Motion.BasisRow,min(i*12,70).toFloat()) else 1f
                            translationY=4.dp.toPx()*(1-t)
                            alpha=.05f+.95f*t
                        },horizontalAlignment=Alignment.End) {
                            GarageLabel(amount,if(amount.length>14)12f else 14f,weight=575,numeric=true,lines=2)
                            if(visit.difference && !s.masked) GarageLabel(s.percentGarage(abs(d)*100.0/p.purchasePrice)+
                                when {d<0->s(" turun"," down");d>0->s(" naik"," up");else->""},11f,color=mist)
                        }
                    }
                    if(large)Column(Modifier.fillMaxWidth().padding(vertical=LajurSpacing.control)){name(Modifier);price()}
                    else Row(Modifier.fillMaxWidth().heightIn(min=rowH.dp),verticalAlignment=Alignment.CenterVertically){
                        name(Modifier.weight(1f).padding(end=4.dp));price()
                    }
                }
            }
        }
        item("actions",contentType="actions") {
            Row(Modifier.padding(horizontal=edge).padding(top=max(11f,h-top-stage-61-rowH*vehicles.size-67).dp,bottom=16.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                Row(Modifier.weight(1f).heightIn(min=51.dp).background(enamel,GarageCapsule).testTag("vehicle-create").motionClick{create()},
                    horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                    GarageIcon(R.drawable.garage_plus,carbon);Spacer(Modifier.width(LajurSpacing.related))
                    GarageLabel(s("Tambah kendaraan","Add vehicle"),14f,color=carbon,weight=730,lines=2,spacing=-.014f)
                }
                GarageRound(R.drawable.garage_info,s("Tentang Garasi","About Garage"),diameter=49){help=!help}
            }
            Row(Modifier.padding(horizontal=edge).fillMaxWidth().heightIn(min=52.dp)
                .testTag("garage-motion-catalog").motionClick {
                    context.startActivity(android.content.Intent(context, lajur.play.MainActivity::class.java))
                },verticalAlignment=Alignment.CenterVertically){
                GarageLabel("Lajur Motion",15f,Modifier.weight(1f),snow,650)
                GarageLabel(s("57 animasi","57 animations"),14f,color=mist)
                GarageIcon(R.drawable.garage_chevron_right,mist,18,Modifier.padding(start=8.dp))
            }
            MotionVisibility(help,follow=true) { GarageLabel(s("Foto acuan dari Astra Honda, Hyundai, Yamaha dan Polygon. Tahun dan warna dapat berbeda. Foto pilihanmu hanya untuk sesi ini.",
                "Reference photos by Astra Honda, Hyundai, Yamaha and Polygon. Year and color may differ. Your photos last for this session."),
                13f,Modifier.padding(edge),mist,lines=8) }
        }
    }
}

@Composable private fun GarageBars(studio:Boolean){
    val view=LocalView.current
    DisposableEffect(view,studio){
        val window=(view.context as? android.app.Activity)?.window
            ?: generateSequence(view.context){(it as? android.content.ContextWrapper)?.baseContext}
                .filterIsInstance<android.app.Activity>().firstOrNull()?.window
        val controller=window?.let{androidx.core.view.WindowCompat.getInsetsController(it,view)}
        val status=controller?.isAppearanceLightStatusBars
        val nav=controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars=studio
        controller?.isAppearanceLightNavigationBars=false
        onDispose {
            if(status!=null)controller.isAppearanceLightStatusBars=status
            if(nav!=null)controller.isAppearanceLightNavigationBars=nav
        }
    }
}

@Composable private fun BoxScope.GarageDeleteUndo(book:Ledger,visit:GarageVisit,model:LabModel): Unit = LajurSlot(UiPart.Feedback) {
    val undo=visit.undo?:return@LajurSlot
    if(undo.corrected!==book || book.vehicle(undo.id)!=null)return@LajurSlot
    val s=style
    LaunchedEffect(undo){delay(5500);if(visit.undo===undo)visit.undo=null}
    Row(Modifier.align(Alignment.BottomCenter).padding(LajurSpacing.item).garageCue(lajur.motion.Cue.Toast,undo,entering=true)
        .background(night,GarageCapsule).padding(horizontal=LajurSpacing.inset)
        .semantics{liveRegion=LiveRegionMode.Polite},verticalAlignment=Alignment.CenterVertically){
        GarageLabel(s("Kendaraan dihapus","Vehicle deleted"),14f,Modifier.weight(1f),lines=2)
        Box(Modifier.heightIn(min=LajurSpacing.touchTarget).testTag("garage-restore").motionClick{
            model.update {
                if(ledger!==undo.corrected || panel!=Panel.Inventory)this else {
                    undo.photo?.let{model.garageMedia.photos[undo.id]=it}
                    undo.tone?.let{model.garageMedia.tones[undo.id]=it}
                    copy(ledger=undo.original,vehicleIssue=null)
                }
            }
            visit.undo=null
        },Alignment.Center){GarageLabel(s("Urungkan","Undo"),14f,color=pigment("#A3D4FF"),weight=730)}
    }
}
