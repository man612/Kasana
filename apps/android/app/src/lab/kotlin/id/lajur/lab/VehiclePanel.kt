package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.checkedSum
import id.lajur.mobile.parseLabAmount
import java.time.LocalDate
import java.util.UUID

private fun Style.vehicleType(t:VehicleType)=if(english)t.key.replace(Regex("([a-z])([A-Z])"),"$1 $2").replaceFirstChar{it.uppercase()}else t.title
private fun Style.vehiclePreset(p:VehiclePreset)=if(english)when(p){VehiclePreset.Default->"Standard curve";VehiclePreset.Slow->"Slow";VehiclePreset.Average->"Average";VehiclePreset.Fast->"Fast";VehiclePreset.Custom->"Fixed rate";VehiclePreset.Straight->"Straight line";VehiclePreset.Manual->"Manual value"}else p.title
private fun Style.vehicleDate(d:LocalDate)=day(d)+" "+d.year
private fun vehicleGlyph(t:VehicleType?)=when(t?.family){
    "motorcycles"->LajurGlyph.Motorcycle
    "watercraft"->LajurGlyph.Boat
    "aircraft"->LajurGlyph.Plane
    "mobility"->if(t==VehicleType.Bicycle||t==VehicleType.Ebike||t==VehicleType.KickScooter)LajurGlyph.Bicycle else LajurGlyph.Mobility
    "fictional"->LajurGlyph.Spark
    else->LajurGlyph.Vehicle
}
private fun Style.vehicleError(e:VehicleIssue)=when(e){
    VehicleIssue.Invalid->invoke("Periksa isian kendaraan dan metode penilaian.","Check vehicle details and valuation method.")
    VehicleIssue.Missing->invoke("Kendaraan tidak ditemukan.","Vehicle not found.")
    VehicleIssue.History->invoke("Lepaskan referensi transaksi sebelum menghapus kendaraan.","Remove transaction references before deleting the vehicle.")
    VehicleIssue.Replay->invoke("Penyesuaian ini sudah dicatat.","This adjustment was already recorded.")
}

@Composable internal fun VehiclePanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val p=ledger.vehicle(session.selectedVehicleId)
    val a=p?.let{ledger.vehicleAccount(it.id)}
    fun open(target:Panel)=model.update{copy(panel=target,vehicleIssue=null)}
    @Composable fun Error(){session.vehicleIssue?.let{Label(s.vehicleError(it),13,color=s.red)}}
    when(session.panel){
        Panel.Inventory->{
            val list=ledger.catalog.vehicles
            val total=list.fold(0L){sum,v->checkedSum(sum,ledger.vehicleBalance(v.id))}
            @Composable fun Create() {
                Action(s("Tambah kendaraan","Add vehicle"),Modifier.fillMaxWidth().testTag("vehicle-create"),true){
                    model.update{copy(panel=Panel.VehicleCreate,selectedVehicleId=null,vehicleIssue=null,groupReturnId=null)}
                }
            }
            if(list.isEmpty()) {
                RevealItem(0) {
                    EmptyPanel(LajurGlyph.Vehicle,s("Belum ada kendaraan","No vehicles yet"),
                        s("Masukkan harga dan tanggal beli untuk melihat perubahan nilai tanpa mengubah arus kas.","Enter the purchase date and cost to track changes in value without affecting cash flow.")) { Create() }
                }
                return
            }
            RevealItem(0){Card{
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Label(s("Nilai kendaraan","Vehicle value"),13,color=s.muted)
                        FittedRollingMoney(total,30)
                        InsightFold("vehicle-cost",s("Perubahan sejak beli","Change from purchase")){
                            val changes=remember(ledger){ledger.vehicleChanges()}
                            Label(s.grossMoney(changes.sumOf{it.second}),16,true)
                            for((v,n) in changes)CatalogRow(ledger.vehicleAccount(v.id).name,s.grossMoney(n),modifier=Modifier.testTag("vehicle-cost-"+v.id),open={
                                model.update{copy(panel=Panel.VehicleDetail,selectedVehicleId=v.id)}
                            })
                        }
                    }
                    LajurIcon(LajurGlyph.Vehicle,s.blue,Modifier.size(30.dp))
                }
                Label(list.size.toString()+s(" kendaraan tercatat"," recorded vehicles"),12,color=s.muted)
                Create()
            }}
            RevealItem(1){CatalogGroup{
                list.forEachIndexed{i,v->
                    if(i>0)SheetRule()
                    CatalogRow(ledger.vehicleAccount(v.id).name,v.make+" "+v.model+" · "+v.year,ledger.vehicleBalance(v.id),
                        glyph=vehicleGlyph(v.method.type),modifier=Modifier.testTag("vehicle-row-"+v.id),
                        open={model.update{copy(panel=Panel.VehicleDetail,selectedVehicleId=v.id,vehicleIssue=null,groupReturnId=null)}})
                }
            }}
        }
        Panel.VehicleCreate,Panel.VehicleEdit->VehicleForm(session,ledger,p,a,model)
        Panel.VehicleDetail->{
            if(p==null||a==null)return
            val current=ledger.vehicleBalance(p.id)
            var tab by rememberReading("VehiclePanel.tab"){mutableIntStateOf(0)}
            RevealItem(0){Card{
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    Badge(vehicleGlyph(p.method.type),pigment(a.color))
                    Column(Modifier.weight(1f)){
                        Label(a.name,20,true);Label(p.make+" "+p.model+" · "+p.year,13,color=s.muted)
                    }
                }
                Label(s("Nilai tercatat · ","Recorded value · ")+s.vehicleDate(ledger.asOf),13,color=s.muted)
                FittedRollingMoney(current,32)
                @Composable fun Adjust(modifier:Modifier){
                    Action(s("Sesuaikan nilai","Adjust value"),modifier.testTag("vehicle-override"),true){open(Panel.VehicleOverride)}
                }
                @Composable fun Edit(modifier:Modifier){
                    Action(s("Ubah","Edit"),modifier.testTag("vehicle-edit")){open(Panel.VehicleEdit)}
                }
                if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f){
                    Adjust(Modifier.fillMaxWidth())
                    Edit(Modifier.fillMaxWidth())
                }else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Adjust(Modifier.weight(1.4f).fillMaxHeight())
                    Edit(Modifier.weight(1f).fillMaxHeight())
                }
            }}
            RevealItem(1){VehicleTabs(tab){tab=it}}
            @Composable fun TabContent(selected:Int){
                val reveal=rememberReveal(selected)
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    when(selected){
                        0->{
                            Card(Modifier.revealAt(reveal,0)){
                                ValuePair(s.money(p.purchasePrice)){
                                    Label(s("Harga perolehan","Acquisition cost"),13,true)
                                }
                                Label(s.vehicleDate(p.purchaseDate),12,color=s.muted)
                                SheetRule()
                                ValuePair(s.money(current-p.purchasePrice,true),ink=if(current>=p.purchasePrice)s.green else s.text){
                                    Label(s("Perubahan nilai","Value change"),13,true)
                                }
                                Label(s.vehiclePreset(p.method.preset),12,color=s.muted)
                            }
                            Card(Modifier.revealAt(reveal,1)){
                                Label(s("Estimasi nilai","Estimated value"),16,true)
                                VehicleChart(p,ledger.asOf)
                                Label(s("Perkiraan mengikuti metode penilaian. Harga jual bisa berbeda.","Projection based on valuation method; not a market sale price."),12,color=s.muted)
                            }
                            InsightFold("vehicle-estimates",s("Perkiraan lima tahun","Five-year outlook")){
                                Label(s("Metode saat ini, tanpa penyesuaian baru. Harga pasar bisa berbeda.",
                                    "Current method, no new adjustments. Market prices may differ."),13,color=s.muted)
                                var cutoff by rememberReading("VehiclePanel.cutoff",p){mutableStateOf(ledger.asOf.toString())}
                                Label(s("Tanggal penilaian","Valuation date"),14)
                                Field(cutoff,"YYYY-MM-DD","vehicle-cutoff"){cutoff=it.take(10)}
                                val at=runCatching{java.time.LocalDate.parse(cutoff)}.getOrNull()
                                if(at==null || at<p.purchaseDate || at>ledger.asOf.plusYears(5))
                                    Label(s("Pilih sejak pembelian hingga lima tahun ke depan.","Choose from purchase through five years ahead."),13,color=s.red)
                                else{
                                    val estimate=remember(p,at){p.estimate(at)}
                                    Label(s.money(estimate),16,true,modifier=Modifier.testTag("vehicle-at"))
                                    Label(s("Selisih dari harga beli ","Change since purchase ")+s.money(estimate-p.purchasePrice,true),14)
                                }
                                for((date,n) in remember(p,ledger.asOf){p.annualValues(ledger.asOf)})
                                    CatalogRow(date.toString(),amount=n)
                            }
                        }
                        1->{
                            val rows=ledger.entries.filter{it.account.id==a.id&&it.balanceAdjustment}
                            if(rows.isEmpty())Card{Label(s("Belum ada penyesuaian nilai","No value adjustments yet"),13,color=s.muted)}
                            else CatalogGroup{
                                rows.forEachIndexed{i,row->
                                    if(i>0)SheetRule()
                                    CatalogRow(s("Penyesuaian nilai","Value adjustment"),s.vehicleDate(row.date),row.signed,glyph=LajurGlyph.Chart)
                                }
                            }
                            if(p.anchors.size>1)Card{
                                Label(s("Riwayat metode dan nilai","Valuation history"),15,true)
                                p.anchors.asReversed().forEach{anchor->
                                    CatalogRow(if(anchor.override)s("Nilai manual","Manual override")else s.vehiclePreset(anchor.method.preset),
                                        s.vehicleDate(anchor.date),anchor.value)
                                }
                            }
                        }
                        else->{
                            Column(Modifier.fillMaxWidth().revealAt(reveal,0)){CatalogGroup{
                                VehicleInfoRow(s("Jenis kendaraan","Vehicle type"),s.vehicleType(p.method.type));SheetRule()
                                VehicleInfoRow(s("Merek dan model","Make and model"),p.make+" "+p.model);SheetRule()
                                VehicleInfoRow(s("Varian","Trim"),p.trim.ifBlank{"—"});SheetRule()
                                VehicleInfoRow(s("Tahun","Year"),p.year.toString());SheetRule()
                                VehicleInfoRow(s("Pelat nomor","License plate"),p.plate.ifBlank{"—"});SheetRule()
                                VehicleInfoRow(s("Odometer","Mileage"),p.mileage?.let{"$it km"}?:"—")
                            }}
                            Column(Modifier.fillMaxWidth().revealAt(reveal,1)){CatalogGroup{
                                VehicleInfoRow(s("Metode penilaian","Valuation method"),s.vehiclePreset(p.method.preset));SheetRule()
                                VehicleInfoRow(s("Nilai sisa minimum","Salvage floor"),vehiclePercent(p.method.floor))
                                if(p.method.preset.hasRate){SheetRule();VehicleInfoRow(s("Depresiasi tahunan","Annual depreciation"),vehiclePercent(requireNotNull(p.method.rate)))}
                                SheetRule();VehicleInfoRow(s("Tanggal acuan","Anchor date"),s.vehicleDate(p.anchor.date))
                                SheetRule();VehicleInfoRow(s("Nilai acuan","Anchor value"),s.money(p.anchor.value))
                            }}
                            IntentAction(s("Hapus kendaraan","Delete vehicle"),Modifier.fillMaxWidth().revealAt(reveal,2).testTag("vehicle-delete"),ActionIntent.Destructive,!session.saving){open(Panel.VehicleDelete)}
                        }
                    }
                }
            }
            if(LocalReducedMotion.current)key(tab){TabContent(tab)}
            else AnimatedContent(tab,transitionSpec={ paneTransition() },label="Vehicle detail tab"){TabContent(it)}
        }
        Panel.VehicleOverride->{
            if(p==null)return
            val old=ledger.vehicleBalance(p.id)
            var value by remember{mutableStateOf(old.toString())}
            val amount=value.toLongOrNull()?.takeIf{it in 0..ACCOUNT_INPUT_LIMIT}
            val key=remember{UUID.randomUUID().toString()}
            RevealItem(0){Card{
                PanelHeading(vehicleGlyph(p.method.type),a?.name ?: p.model,s("Nilai saat ini","Current value")+" · "+s.money(old))
                Label(s("Nilai baru · ","New value · ")+s.vehicleDate(ledger.asOf),13,color=s.muted)
                Field(value,s("Nominal","Amount"),"vehicle-override-amount",true,28){value=it}
                if(amount!=null) ValuePair(s.money(amount-old,true),Modifier.testTag("vehicle-delta"),
                    when { s.masked -> s.muted; amount>old -> s.green; amount<old -> s.red; else -> s.muted },16) {
                    Label(s("Perubahan aset","Asset change"),13,true)
                }
                Label(s("Koreksi nilai ini tidak masuk arus kas.","This adjustment does not affect cash flow."),12,color=s.muted)
            }}
            Error()
            RevealItem(1){Action(s("Simpan nilai","Save value"),Modifier.fillMaxWidth().testTag("vehicle-override-save"),true,!session.saving&&amount!=null&&amount!=old){
                model.applyVehicle(VehicleChange.Override(p.id,requireNotNull(amount),key))
            }}
        }
        Panel.VehicleDelete->{
            if(p==null)return
            Error()
            Confirmation(s("Hapus kendaraan?","Delete vehicle?"),s("Aset dan penyesuaian nilainya dalam sesi ini dihapus. Tidak ada arus kas yang berubah.","Remove this asset and its session valuation adjustments. No cash flow changes."),
                s("Batal","Cancel"),s("Hapus","Delete"),"vehicle-delete-confirm",!session.saving&&ledger.canDeleteVehicle(p.id),false,{model.update{back()}},
                subject=(a?.name?:p.model)+" · "+s.money(ledger.vehicleBalance(p.id))){
                model.applyVehicle(VehicleChange.Delete(p.id))
            }
            if(!ledger.canDeleteVehicle(p.id))Label(s.vehicleError(VehicleIssue.History),13,color=s.red)
        }
        else->Unit
    }
}

@Composable private fun VehicleForm(session:Session,ledger:Ledger,p:VehicleProfile?,a:Account?,model:LabModel){
    val s=style
    val creating=session.panel==Panel.VehicleCreate
    if(!creating&&(p==null||a==null))return
    val id=remember{p?.id?:UUID.randomUUID().toString()}
    var name by remember{mutableStateOf(a?.name.orEmpty())}
    var make by remember{mutableStateOf(p?.make.orEmpty())}
    var carModel by remember{mutableStateOf(p?.model.orEmpty())}
    var trim by remember{mutableStateOf(p?.trim.orEmpty())}
    var year by remember{mutableStateOf((p?.year?:ledger.asOf.year).toString())}
    var plate by remember{mutableStateOf(p?.plate.orEmpty())}
    var mileage by remember{mutableStateOf(p?.mileage?.toString().orEmpty())}
    var price by remember{mutableStateOf(p?.purchasePrice?.toString().orEmpty())}
    var dateText by remember{mutableStateOf((p?.purchaseDate?:ledger.asOf).toString())}
    var type by remember{mutableStateOf(p?.method?.type)}
    var preset by remember{mutableStateOf(p?.method?.preset)}
    var rate by remember{mutableStateOf(p?.method?.rate?.toString().orEmpty())}
    var floor by remember{mutableStateOf((p?.method?.floor?:10.0).toString())}
    val picker=rememberFormPicker()
    val typeOpen=picker.value=="type"
    val presetOpen=picker.value=="preset"
    var query by remember{mutableStateOf("")}
    val approvedType=type
    val approvedPreset=preset
    val amount=parseLabAmount(price)
    val date=runCatching{LocalDate.parse(dateText)}.getOrNull()?.takeIf{it<=ledger.asOf&&it.year>=1900}
    val y=year.toIntOrNull()?.takeIf{it in 1900..(ledger.asOf.year+1)}
    val km=mileage.toIntOrNull()?.takeIf{it in 0..10_000_000}
    val f=floor.replace(',','.').toDoubleOrNull()
    val r=if(approvedPreset?.hasRate==true)rate.replace(',','.').toDoubleOrNull()else null
    val method=if(approvedType!=null&&approvedPreset!=null&&f!=null)VehicleMethod(approvedType,approvedPreset,r,f).takeIf{it.valid}else null
    val estimate=remember(date,amount,method,p){if(creating&&date!=null&&amount!=null&&method!=null)vehicleValue(VehicleAnchor(date,amount,method),ledger.asOf)else p?.let{ledger.vehicleBalance(it.id)}}
    FormWithPinnedAction(body={
        RevealItem(0){Card{
            PanelHeading(approvedType?.let{vehicleGlyph(it)}?:LajurGlyph.Vehicle,s("Nama kendaraan","Vehicle name"),
                listOf(make,carModel,year).filter{it.isNotBlank()}.joinToString(" · ").ifBlank{null})
            Field(name,s("Nama","Name"),"vehicle-name"){name=it.take(200)}
            CatalogRow(s("Jenis kendaraan","Vehicle type"),approvedType?.let{s.vehicleType(it)}?:s("Pilih jenis","Choose type"),
                glyph=vehicleGlyph(approvedType),modifier=Modifier.testTag("vehicle-type"),expanded=typeOpen,open={query="";picker.value=if(typeOpen)null else "type"})
            MotionVisibility(typeOpen){
                Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Field(query,s("Cari jenis kendaraan","Search vehicle type"),"vehicle-type-search"){query=it}
                    val matches=VehicleType.entries.filter{query.isBlank()||s.vehicleType(it).contains(query,true)||it.key.contains(query,true)}
                    if(matches.isEmpty())Label(s("Jenis tidak ditemukan","No matching vehicle type"),13,color=s.muted)
                    else CatalogGroup(picker=true){
                        PanelList(Modifier.fillMaxWidth().heightIn(max=260.dp).testTag("vehicle-type-list")){
                            itemsIndexed(matches,key={_,t->t.key}){i,t->
                                if(i>0)SheetRule()
                                CatalogRow(s.vehicleType(t),modifier=Modifier.testTag("vehicle-type-"+t.key),selected=t==type,open={
                                    if(type!=t){type=t;preset=t.defaultPreset();rate=""};query="";picker.value=null
                                })
                            }
                        }
                    }
                }
            }
            Label(s("Merek","Make"),12,true,s.muted);Field(make,s("Merek kendaraan","Vehicle make"),"vehicle-make"){make=it.take(100)}
            Label(s("Model","Model"),12,true,s.muted);Field(carModel,s("Model kendaraan","Vehicle model"),"vehicle-model"){carModel=it.take(100)}
            Label(s("Tahun","Year"),12,true,s.muted);Field(year,"2026","vehicle-year"){year=it.filter(Char::isDigit).take(4)}
            Label(s("Varian (opsional)","Trim (optional)"),12,true,s.muted);Field(trim,s("Varian","Trim"),"vehicle-trim"){trim=it.take(100)}
        }}
        RevealItem(1){Card{
            Label(s("Perolehan","Acquisition"),15,true)
            if(creating){
                Label(s("Harga perolehan (Rp)","Acquisition cost (IDR)"),12,color=s.muted)
                Field(price,"0","vehicle-price",true,26){price=it}
                Label(s("Tanggal perolehan (TTTT-BB-HH)","Acquisition date (YYYY-MM-DD)"),12,color=s.muted)
                Field(dateText,"2026-12-15","vehicle-date-input"){dateText=it.take(10)}
                PlanningDate(date,LocalDate.of(1900,1,1),"vehicle-date",s("Pilih tanggal","Choose date"),ledger.asOf,picker,latest=ledger.asOf,required=true){it?.let{dateText=it.toString()}}
            }else{
                FittedRollingMoney(requireNotNull(p).purchasePrice,22)
                Label(s.vehicleDate(p.purchaseDate),12,color=s.muted)
            }
            Label(s("Pelat nomor (opsional)","License plate (optional)"),12,true,s.muted);Field(plate,s("Pelat nomor","Plate"),"vehicle-plate"){plate=it.take(32)}
            Label(s("Odometer (km, opsional)","Mileage (km, optional)"),12,true,s.muted);Field(mileage,"0","vehicle-mileage"){mileage=it.filter(Char::isDigit).take(8)}
        }}
        RevealItem(2){Card{
            Label(s("Penilaian","Valuation"),15,true)
            CatalogRow(s("Metode depresiasi","Depreciation method"),approvedPreset?.let{s.vehiclePreset(it)}?:s("Pilih jenis kendaraan dahulu","Choose vehicle type first"),
                modifier=Modifier.testTag("vehicle-preset"),expanded=if(approvedType!=null)presetOpen else null,open=if(approvedType!=null)({picker.value=if(presetOpen)null else "preset"})else null)
            MotionVisibility(presetOpen&&approvedType!=null){CatalogGroup(picker=true){
                approvedType?.presets()?.forEachIndexed{i,v->
                    if(i>0)SheetRule()
                    CatalogRow(s.vehiclePreset(v),modifier=Modifier.testTag("vehicle-preset-"+v.key),selected=v==preset,open={preset=v;picker.value=null})
                }
            }}
            MotionVisibility(approvedPreset?.hasRate==true){Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                Label(s("Depresiasi tahunan (%)","Annual depreciation (%)"),12,true,s.muted)
                Field(rate,"0","vehicle-rate"){rate=it.filter{c->c.isDigit()||c=='.'||c==','}.take(7)}
            }}
            if(approvedPreset!=VehiclePreset.Manual){
                Label(s("Nilai sisa minimum (%)","Salvage floor (%)"),12,true,s.muted)
                Field(floor,"10","vehicle-floor"){floor=it.filter{c->c.isDigit()||c=='.'||c==','}.take(7)}
            }
            if(estimate!=null){Label(s("Estimasi nilai saat ini","Estimated current value"),12,color=s.muted);FittedRollingMoney(estimate,24)}
            if(!creating)Label(s("Metode baru berlaku dari nilai saat ini; histori sebelumnya tetap.","A new method starts from the current value; earlier history remains."),12,color=s.muted)
        }}
        session.vehicleIssue?.let{Label(s.vehicleError(it),13,color=s.red)}
    },footer={
        val valid=name.isNotBlank()&&make.isNotBlank()&&carModel.isNotBlank()&&y!=null&&amount!=null&&date!=null&&method!=null&&(mileage.isBlank()||km!=null)
        if(!creating)Label(name,13,true,s.muted,Modifier.padding(bottom=5.dp),lines=2)
        Action(s("Simpan kendaraan","Save vehicle"),Modifier.fillMaxWidth().testTag("vehicle-save"),true,valid&&!session.saving){
            model.applyVehicle(VehicleChange.Save(id,name,make,carModel,trim,requireNotNull(y),plate,km,requireNotNull(amount),requireNotNull(date),requireNotNull(method),creating))
        }
    })
}

@Composable private fun VehicleChart(p:VehicleProfile,today:LocalDate){
    val s=style
    val points=remember(p,today){
        (listOf(p.purchaseDate)+p.anchors.map{it.date}+listOf(today)+ (1..24).map{today.plusMonths(it.toLong())}).distinct().sorted().map{it to p.estimate(it)}
    }
    val samples=remember(points,s.english) {
        val start=points.first().first
        val duration=java.time.temporal.ChronoUnit.DAYS.between(start,points.last().first).coerceAtLeast(1)
        points.map { (date,amount) ->
            val days=java.time.temporal.ChronoUnit.DAYS.between(start,date)
            ProjectionSample(days.toFloat()/duration,amount,s.vehicleDate(date))
        }
    }
    ProjectionChart(samples,points.indexOfFirst{it.first==today},"vehicle-chart")
}

@Composable private fun VehicleTabs(tab:Int,select:(Int)->Unit){
    val s=style
    ChoiceSegments(listOf(s("Ringkasan","Summary"), s("Aktivitas","Activity"), s("Informasi","Information")),
        tab, { "vehicle-tab-$it" }, role = androidx.compose.ui.semantics.Role.Tab, select = select)
}


private fun vehiclePercent(rate:Double)=java.math.BigDecimal.valueOf(rate).stripTrailingZeros().toPlainString()+"%"

@Composable private fun VehicleInfoRow(label:String,value:String){
    val s=style
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=12.dp,vertical=8.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
        Label(label,13,color=s.muted,modifier=Modifier.weight(1f))
        Label(value,13,true,modifier=Modifier.weight(1.15f),align=TextAlign.End)
    }
}
