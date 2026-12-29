package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate

internal fun Style.vehicleType(t:VehicleType)=if(english)t.key.replace(Regex("([a-z])([A-Z])"),"$1 $2").replaceFirstChar{it.uppercase()}else t.title
internal fun Style.vehiclePreset(p:VehiclePreset)=if(english)when(p){VehiclePreset.Default->"Standard curve";VehiclePreset.Slow->"Slow";VehiclePreset.Average->"Average";VehiclePreset.Fast->"Fast";VehiclePreset.Custom->"Fixed rate";VehiclePreset.Straight->"Straight line";VehiclePreset.Manual->"Manual value"}else p.title
internal fun Style.vehicleDate(d:LocalDate)=day(d)+" "+d.year
internal fun Style.vehicleError(e:VehicleIssue)=when(e){
    VehicleIssue.Invalid->invoke("Periksa isian kendaraan dan metode penilaian.","Check vehicle details and valuation method.")
    VehicleIssue.Missing->invoke("Kendaraan tidak ditemukan.","Vehicle not found.")
    VehicleIssue.History->invoke("Lepaskan referensi transaksi sebelum menghapus kendaraan.","Remove transaction references before deleting the vehicle.")
    VehicleIssue.Replay->invoke("Penyesuaian ini sudah dicatat.","This adjustment was already recorded.")
}

@Composable internal fun VehiclePanel(session:Session,ledger:Ledger,model:LabModel,detailTab:MutableState<Int>?=null){
    val s=style
    val p=ledger.vehicle(session.selectedVehicleId)
    val a=p?.let{ledger.vehicleAccount(it.id)}
    fun open(target:Panel)=model.update{copy(panel=target,vehicleIssue=null)}
    when(session.panel){
        Panel.VehicleDetail->{
            if(p==null||a==null)return
            val current=ledger.vehicleBalance(p.id)
            var tab by requireNotNull(detailTab)
            GarageAction(s("Ubah kendaraan","Edit vehicle"),"vehicle-edit",R.drawable.garage_pencil_line){
                open(Panel.VehicleEdit)
            }
            RevealItem(1){VehicleTabs(tab){tab=it}}
            @Composable fun TabContent(selected:Int){
                val reveal=rememberReveal(selected)
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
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
                                GarageInput(s("Tanggal penilaian","Valuation date"),cutoff,"YYYY-MM-DD","vehicle-cutoff",last=true){cutoff=it.take(10)}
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
                            GarageAction(s("Hapus kendaraan","Delete vehicle"),"vehicle-delete",R.drawable.garage_trash_2,!session.saving,ActionIntent.Destructive){open(Panel.VehicleDelete)}
                        }
                    }
                }
            }
            if(LocalReducedMotion.current)key(tab){TabContent(tab)}
            else AnimatedContent(tab,transitionSpec={ paneTransition() },label="Vehicle detail tab"){TabContent(it)}
        }
        else->Unit
    }
}

@Composable private fun VehicleChart(p:VehicleProfile,today:LocalDate): Unit = LajurSlot(UiPart.Trend) {
    val s=style
    val points=remember(p,today){
        (listOf(p.purchaseDate)+p.anchors.map{it.date}+listOf(today)+ (1..24).map{today.plusMonths(it.toLong())}).distinct().sorted().map{it to p.estimate(it)}
    }
    val samples=remember(points,s.english,s.masked) {
        val start=points.first().first
        val duration=java.time.temporal.ChronoUnit.DAYS.between(start,points.last().first).coerceAtLeast(1)
        points.map { (date,amount) ->
            val days=java.time.temporal.ChronoUnit.DAYS.between(start,date)
            ProjectionSample(days.toFloat()/duration,if(s.masked)0L else amount,s.vehicleDate(date))
        }
    }
    ProjectionChart(samples,points.indexOfFirst{it.first==today},"vehicle-chart")
}

@Composable private fun VehicleTabs(tab:Int,select:(Int)->Unit){
    val s=style
    ChoiceSegments(
        labels = listOf(s("Ringkasan","Summary"), s("Aktivitas","Activity"), s("Informasi","Information")),
        active = tab, tagPrefix = "vehicle-tab-", select = select
    )
}

private fun vehiclePercent(rate:Double)=java.math.BigDecimal.valueOf(rate).stripTrailingZeros().toPlainString()+"%"

@Composable private fun VehicleInfoRow(label:String,value:String): Unit = LajurSlot(UiPart.Row) {
    val s=style
    Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget).padding(horizontal=12.dp,vertical=8.dp),
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item),verticalAlignment=Alignment.CenterVertically){
        Label(label,13,color=s.muted,modifier=Modifier.weight(1f))
        Label(value,13,true,modifier=Modifier.weight(1.15f),align=TextAlign.End)
    }
}
