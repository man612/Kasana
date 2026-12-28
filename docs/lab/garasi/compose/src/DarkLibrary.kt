package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*

private val surfaceBase = graphite
private val fieldBase = pigment("#212124")
private val dangerInk = Color(0xffff8286)
private val faintLine = white.copy(.09f)
private val softInk = Color(0xff858e9d)

private val cornerField = SoftCorner(23.dp)
private val cornerGroup = SoftCorner(35.dp)
private val gap = Modifier.height(12.dp)

@Composable private fun Hairline(indent:Int=0){
    Box(Modifier.padding(start=indent.dp).fillMaxWidth().height(.65.dp).background(faintLine))
}
@Composable private fun RowScope.Flex(){ Spacer(Modifier.weight(1f)) }
@Composable private fun Lead(icon:Int,tint:Color=sky){
    Box(Modifier.size(40.dp).background(tint.copy(.11f),SoftCorner(17.dp)),Alignment.Center){
        GarageIcon(icon,tint,21)
    }
}
@Composable private fun H(t:String,sub:String,icon:Int=R.drawable.garage_x){
    Row(Modifier.fillMaxWidth().padding(top=22.dp,bottom=20.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Txt(t,27,white,730)
            Spacer(Modifier.height(4.dp));Txt(sub,13,fog,500)
        }
        GarageActionIcon(icon,if(icon==R.drawable.garage_plus)"Tambah" else "Tutup")
    }
}
@Composable internal fun DarkField(
    label:String,value:String,placeholder:String,tag:String,modifier:Modifier=Modifier,icon:Int?=null,
    focused:Boolean=false,invalid:String?=null,enabled:Boolean=true,onChange:(String)->Unit
){
    var active by remember { mutableStateOf(false) }
    val line by garageColor(when { invalid!=null->dangerInk;focused||active->snow.copy(.69f);else->faintLine })
    Column(modifier){
        if(label.isNotEmpty()){Txt(label,13,fog);Spacer(Modifier.height(8.dp))}
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).alpha(if(enabled)1f else .52f)
            .background(fieldBase,cornerField).border(if(invalid!=null||focused||active)1.4.dp else .7.dp,line,cornerField)
            .padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
            if(icon!=null){GarageIcon(icon,fog,20);Spacer(Modifier.width(12.dp))}
            val source=remember {androidx.compose.foundation.interaction.MutableInteractionSource()}
            val focus by source.collectIsFocusedAsState()
            LaunchedEffect(focus){active=focus}
            BasicTextField(value,onChange,Modifier.weight(1f).testTag(tag).semantics{
                contentDescription=label.ifEmpty{placeholder}
                if(invalid!=null)error(invalid)
            },enabled=enabled,singleLine=true,interactionSource=source,
                textStyle=TextStyle(color=white,fontSize=15.sp,fontFamily=garageSans),
                cursorBrush=SolidColor(sky),decorationBox={inner->
                    Box(Modifier.heightIn(min=48.dp),contentAlignment=Alignment.CenterStart){
                        if(value.isEmpty())Txt(placeholder,14,Color(0xffa7adb7),500)
                        inner()
                    }
                })
            if(invalid!=null)GarageIcon(R.drawable.garage_info,dangerInk,19)
        }
        MotionVisibility(invalid!=null){Column{Spacer(Modifier.height(5.dp));Txt(invalid.orEmpty(),12,dangerInk,500)}}
    }
}
private val kinds=listOf("Motor","Mobil","Sepeda","Truk","Perahu")
private val marks=listOf(R.drawable.garage_type_motorbike,R.drawable.garage_type_car_front,R.drawable.garage_type_bike,R.drawable.garage_type_truck,R.drawable.garage_type_sailboat)
private val methods=listOf("Standar","Persentase tahunan","Nilai manual")
@Composable internal fun GarageCategories(index:Int,pick:(Int)->Unit){
    Row(Modifier.fillMaxWidth().padding(top=20.dp,bottom=16.dp),horizontalArrangement=Arrangement.SpaceBetween){
        kinds.forEachIndexed{i,label->
            val on=i==index
            val pop=garageTime(160,on)
            Column(Modifier.width(57.4.dp).testTag("kind$i").semantics{selected=on}
                .motionClick(role=Role.RadioButton){pick(i)},horizontalAlignment=Alignment.CenterHorizontally){
                Box(Modifier.size(43.dp).graphicsLayer{scaleX=if(on).88f+.12f*pop.value.garagePhase(160)else 1f;scaleY=scaleX}
                    .garageFace(if(on)enamel else pigment("#212124"),.07f),Alignment.Center){
                    GarageIcon(marks[i],if(on)pigment("#141414")else pigment("#B7B8BC"),22)
                }
                GarageLabel(label,11f,Modifier.padding(top=6.dp),if(on)snow else mist)
            }
        }
    }
}
@Composable internal fun GarageLine(
    label:String,value:String,hint:String,tag:String,big:Boolean=false,focused:Boolean=false,
    issue:String?=null,money:Boolean=false,change:(String)->Unit
){
    val src=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}
    val active by src.collectIsFocusedAsState()
    val textAlign=if(big)androidx.compose.ui.text.style.TextAlign.Start else androidx.compose.ui.text.style.TextAlign.End
    val fieldInk=TextStyle(color=snow,fontFamily=garageSans,fontSize=if(big)20.sp else 13.sp,
        textAlign=textAlign,fontWeight=androidx.compose.ui.text.font.FontWeight(if(big)650 else 500))
    Column(Modifier.fillMaxWidth()){
        Row(Modifier.fillMaxWidth().heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically){
            if(!big)GarageLabel(label,14f,Modifier.weight(.43f),mist,lines=2)
            BasicTextField(value,{raw->
                if(!money)change(raw.take(100))else garageDigits(raw,false)?.let(change)
            },Modifier.weight(if(big)1f else .57f).testTag(tag).semantics{contentDescription=label;if(issue!=null)error(issue)},
                interactionSource=src,textStyle=fieldInk,singleLine=true,cursorBrush=SolidColor(snow),
                visualTransformation=if(money)remember{AmountWithPrefix()} else androidx.compose.ui.text.input.VisualTransformation.None,
                decorationBox={inner->
                    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=if(big)Arrangement.Start else Arrangement.End){
                        Box(Modifier.weight(1f,!money||value.isEmpty()),if(big)Alignment.CenterStart else Alignment.CenterEnd){
                            if(value.isEmpty())GarageLabel(hint,if(big)19f else 13f,color=mist.copy(.83f),weight=if(big)650 else 500)
                            inner()
                        }
                    }
                })
        }
        val edge by garageColor(when{issue!=null->dangerInk;focused||active->snow.copy(.7f);else->Color.Transparent})
        Box(Modifier.fillMaxWidth().height(1.dp).background(edge))
        MotionVisibility(issue!=null){GarageLabel(issue.orEmpty(),12f,Modifier.padding(top=4.dp).garageChange(issue),dangerInk)}
    }
}
@Composable internal fun GarageMenuRow(label:String,value:String,tag:String,expanded:Boolean,calendar:Boolean=false,open:()->Unit){
    Row(Modifier.fillMaxWidth().height(54.dp).testTag(tag).semantics{stateDescription=if(expanded)"Terbuka" else "Tertutup"}.motionClick{open()},
        verticalAlignment=Alignment.CenterVertically){
        GarageLabel(label,14f,Modifier.weight(1f),mist)
        GarageLabel(value,13f,Modifier.garageChange(value),color=snow,weight=650)
        Spacer(Modifier.width(7.dp))
        val angle=animateFloatAsState(if(expanded && !calendar)180f else 0f,
            if(LocalReducedMotion.current)snap() else tween(Motion.VehicleReturnDuration,easing=garageEase),label="Menu")
        GarageIcon(if(calendar)R.drawable.garage_calendar_days else R.drawable.garage_chevron_down,snow,17,
            Modifier.graphicsLayer{rotationZ=angle.value})
    }
}
@Composable internal fun GarageMethodMenu(selected:Int,onSelect:(Int)->Unit){
    Column(Modifier.fillMaxWidth().reviewSurface(35).padding(7.dp)){
        methods.forEachIndexed{i,t->
            val picked=i==selected
            Row(Modifier.fillMaxWidth().height(50.dp).garageFace(if(picked)pigment("#393D44")else Color.Transparent,if(picked).13f else 0f,SoftCorner(26.dp))
                .testTag("type$i").semantics{this.selected=picked}.motionClick(role=Role.RadioButton){onSelect(i)}
                .padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
                GarageIcon(listOf(R.drawable.garage_chart_no_axes_combined,R.drawable.garage_sliders_horizontal,R.drawable.garage_pencil_line)[i],if(picked)snow else mist,18)
                Spacer(Modifier.width(12.dp));Txt(t,14,if(picked)snow else mist)
                Flex()
                if(picked)GarageIcon(R.drawable.garage_check_swatch,snow,18)
            }
        }
    }
}
@Composable private fun Calendar(day:Int,onPick:(Int)->Unit){
    Column(Modifier.fillMaxWidth().reviewSurface(40).padding(16.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Txt("Desember 2026",18);Flex()
            Txt("Pilih tanggal",12,fog)
        }
        Spacer(gap)
        Row(Modifier.fillMaxWidth()){listOf("Sen","Sel","Rab","Kam","Jum","Sab","Min").forEach{t->
            Box(Modifier.weight(1f).height(34.dp),Alignment.Center){Txt(t,11,fog)}
        }}
        repeat(5){r->Row(Modifier.fillMaxWidth()){repeat(7){col->
            val d=r*7+col
            Box(Modifier.weight(1f).height(48.dp),Alignment.Center){
                if(d in 1..31)Box(Modifier.size(38.dp).background(if(d==day)white else Color.Transparent,CircleShape)
                    .testTag("day$d").semantics{selected=d==day}.motionClick(d<=15){onPick(d)},Alignment.Center){
                    Txt(d.toString(),14,if(d==day)ink else if(d>15)softInk else white,600,true)
                }
            }
        }}}
    }
}
@Composable internal fun VehicleFormExample(initial:String,photo:ImageBitmap){
    val blank=initial=="blank"
    var name by remember {mutableStateOf(if(initial=="invalid"||blank)"" else "Motor kampus")}
    var model by remember {mutableStateOf(if(blank)"" else "Yamaha Fazzio")}
    var year by remember {mutableStateOf(if(blank)"" else "2025")}
    var amount by remember {mutableStateOf(if(blank)"" else if(initial=="invalid")"0" else "18750000")}
    var expanded by remember {mutableStateOf(initial=="menu")}
    var category by remember {mutableIntStateOf(0)}
    var method by remember {mutableIntStateOf(0)}
    var date by remember {mutableIntStateOf(15)}
    var calendar by remember {mutableStateOf(initial=="date")}
    var modal by remember{mutableStateOf<Decision?>(when(initial){"confirm"->Decision.Save;"discard"->Decision.Discard;else->null})}
    var saved by remember {mutableStateOf(false)}
    val validAmount=amount.toLongOrNull()?.let{it in 1..999999999999L}==true
    Box(Modifier.fillMaxSize()){
    Column(Modifier.fillMaxSize().then(if(modal!=null)Modifier.blur(7.dp).clearAndSetSemantics{} else Modifier).padding(horizontal=20.dp).imePadding()){
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){
        H(if(blank)"Tambah kendaraan" else "Edit kendaraan","Garasi   /   Data aset")
        Column(Modifier.fillMaxWidth().reviewSurface(44).padding(horizontal=17.dp,vertical=18.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.size(54.dp).garageFace(enamel.copy(.06f),.15f),Alignment.Center){
                    if(!blank)Image(photo,null,Modifier.size(52.dp)) else GarageIcon(R.drawable.garage_camera,snow,22)
                    Box(Modifier.align(Alignment.BottomEnd).size(19.dp).background(enamel,CircleShape),Alignment.Center){GarageIcon(if(blank)R.drawable.garage_plus else R.drawable.garage_camera,carbon,12)}
                }
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f)){GarageLine("Nama",name,"Nama kendaraan","name",big=true,issue=if(name.isBlank()&&!blank)"Isi nama kendaraan." else null){name=it;saved=false}}
            }
            GarageCategories(category){category=it;saved=false}
            Hairline()
            if(!calendar){
                GarageLine("Merek dan model",model,"Masukkan model","model",focused=initial=="focus"){model=it;saved=false}
                GarageLine("Tahun kendaraan",year,"2025","year"){year=it.filter(Char::isDigit).take(4);saved=false}
                Hairline()
                GarageMenuRow("Metode nilai",methods[method],"type",expanded){expanded=!expanded}
            }
            MotionVisibility(expanded,follow=true){
                Column {
                    Spacer(Modifier.height(8.dp))
                    GarageMethodMenu(method){method=it;expanded=false;saved=false}
                }
            }
            if(!expanded){
                GarageMenuRow("Tanggal penilaian","$date Des 2026","date",calendar,true){calendar=!calendar}
                MotionVisibility(calendar,follow=true){Calendar(date){date=it;calendar=false;saved=false}}
                if(!calendar){
                    GarageLine("Nilai saat ini",amount,"Rp0","value",money=true,issue=if(!validAmount&&!blank)"Masukkan nilai lebih dari Rp0." else null){amount=it;saved=false}
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if(!calendar&&!expanded){
            Row(Modifier.fillMaxWidth().padding(horizontal=7.dp).heightIn(min=49.dp),verticalAlignment=Alignment.CenterVertically){
                GarageIcon(R.drawable.garage_info,mist,18);Spacer(Modifier.width(9.dp))
                Txt("Koreksi nilai tidak mengubah kas.",13,mist,500)
            }
        }
        Spacer(Modifier.height(12.dp))
        }
        if(!calendar){
            Hairline()
            Row(Modifier.fillMaxWidth().height(67.dp).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
                Txt("Nilai kendaraan",13,mist)
                Flex()
                if(validAmount)Txt("Rp"+String.format(java.util.Locale.US,"%,d",amount.toLong()).replace(',','.'),20,snow,600,true)
                else if(blank)Txt("Belum diisi",14,mist) else Txt("Belum valid",14,dangerInk)
            }
            Primary(if(saved)"Tersimpan" else "Simpan perubahan",R.drawable.garage_check,enabled=name.isNotBlank()&&validAmount&&!expanded&&!saved){modal=Decision.Save}
        }
        Spacer(Modifier.height(24.dp))
    }
    val decision=modal ?: if(initial=="discard")Decision.Discard else Decision.Save
    GarageOverlay(modal!=null,Modifier.fillMaxSize()){
        GarageDecision(decision,photo,{modal=null},{saved=decision==Decision.Save;modal=null},active=modal!=null)
    }
    }
}
private data class Item(val id:String,val name:String,val model:String,val price:String,val type:Int)
private val fleet=listOf(
    Item("vario","Motor harian","Honda Vario 125","17.250.000",1),
    Item("y33","Motor kampus","Yamaha Fazzio","18.750.000",1),
    Item("mpv","Mobil keluarga","Hyundai Stargazer","198.000.000",2),
    Item("bp1","Sepeda lipat","Polygon Urbano 5","3.950.000",3)
)
@Composable internal fun VehicleListExample(initial:String,photo:(String)->ImageBitmap){
    val multiple=initial=="multi"
    var choice by remember {mutableStateOf(setOf(0,1))}
    var filter by remember {mutableIntStateOf(0)}
    var query by remember {mutableStateOf(if(initial=="empty")"Kapal" else "")}
    val rows=fleet.filter{(filter==0||it.type==filter)&&(it.name+" "+it.model).contains(query,true)}
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp)){
        H(if(multiple)"Pilih kendaraan" else "Semua kendaraan",if(multiple)"${choice.size} dipilih" else "4 aset   /   Garasi",if(multiple)R.drawable.garage_x else R.drawable.garage_plus)
        DarkField("",query,"Cari nama atau model","query",icon=R.drawable.garage_search){query=it}
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth(),Alignment.Center){
            GaragePillTabs(listOf("Semua","Motor","Mobil","Sepeda"),filter,"filter",84.dp){filter=it}
        }
        Spacer(Modifier.height(24.dp))
        if(rows.isEmpty()){
            Column(Modifier.fillMaxWidth().weight(1f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                Box(Modifier.size(76.dp).background(surfaceBase,CircleShape),Alignment.Center){GarageIcon(R.drawable.garage_search,sky,32)}
                Spacer(Modifier.height(20.dp));Txt("Kendaraan tidak ditemukan",19)
                Spacer(Modifier.height(6.dp));Txt("Coba nama lain atau hapus filter.",13,fog,500)
                Spacer(Modifier.height(22.dp))
                Row(Modifier.background(fieldBase,GarageCapsule).height(48.dp).testTag("clear").motionClick{query="";filter=0}.padding(horizontal=19.dp),verticalAlignment=Alignment.CenterVertically){Txt("Hapus pencarian",14,snow)}
            }
        }else{
            Row(Modifier.fillMaxWidth().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
                Txt("Kendaraan",14,fog);Flex();Txt(if(multiple)"Pilihan" else "Nilai saat ini",12,fog)
            }
            Spacer(gap)
            Column(Modifier.fillMaxWidth().clip(cornerGroup).background(surfaceBase).weave(90.dp,.027f)){
                rows.forEachIndexed{i,v->
                    val idx=fleet.indexOf(v)
                    val checked=multiple&&idx in choice
                    if(i!=0)Hairline(82)
                    Row(Modifier.fillMaxWidth().heightIn(min=77.dp).background(garageColor(if(checked)snow.copy(.052f)else Color.Transparent).value)
                        .testTag("row$idx").then(if(multiple) Modifier.motionToggle(checked,true){choice=if(checked)choice-idx else choice+idx} else Modifier)
                        .padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
                        Image(photo(v.id),null,Modifier.size(56.dp,48.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)){
                            GarageLabel(v.name,14.5f,color=snow,weight=650);Spacer(Modifier.height(3.dp));Txt(v.model,11,fog,500)
                        }
                        if(multiple)GarageCheck(checked,true)
                        else Txt("Rp"+v.price,14,snow,575,true)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if(multiple)Primary("Pilih ${choice.size} kendaraan",R.drawable.garage_check,enabled=choice.isNotEmpty())
            else{
                Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
                    Txt("Total nilai",14,fog);Flex()
                    Txt("Rp"+String.format(java.util.Locale.US,"%,d",rows.sumOf{it.price.replace(".","").toLong()}).replace(',','.'),21,white,600,true)
                }
                Spacer(Modifier.height(20.dp))
                Primary("Tambah kendaraan",R.drawable.garage_plus)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
@Composable internal fun SettingsExample(initial:String,photo:ImageBitmap){
    var selected by remember{mutableIntStateOf(0)}
    var notify by remember{mutableStateOf(true)}
    var hidden by remember{mutableStateOf(false)}
    var confirm by remember{mutableStateOf(initial=="delete")}
    var removed by remember{mutableStateOf(initial=="undo")}
    Box(Modifier.fillMaxSize()){
        Column(Modifier.fillMaxSize().padding(horizontal=16.dp).then(if(removed)Modifier.clearAndSetSemantics{} else if(confirm)Modifier.blur(7.dp).clearAndSetSemantics{}else Modifier)){
            H("Pengaturan","Motor kampus   /   Yamaha Fazzio")
            Txt("Metode penilaian",15,fog);Spacer(gap)
            Column(Modifier.fillMaxWidth().clip(cornerGroup).background(surfaceBase).weave(90.dp,.027f)){
                listOf("Penyusutan standar","Persentase tahunan","Nilai manual").forEachIndexed{i,text->
                    if(i>0)Hairline(68)
                    Row(Modifier.fillMaxWidth().height(68.dp).background(garageColor(if(i==selected)snow.copy(.052f)else Color.Transparent).value).testTag("method$i").semantics{this.selected=selected==i}
                        .motionClick(role=Role.RadioButton){selected=i}.padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
                        GarageCheck(selected==i,false);Spacer(Modifier.width(12.dp));Txt(text,15,if(selected==i)snow else mist)
                    }
                }
            }
            Spacer(Modifier.height(24.dp));Txt("Tampilan",15,fog);Spacer(gap)
            Column(Modifier.fillMaxWidth().clip(cornerGroup).background(surfaceBase).weave(90.dp,.027f)){
                listOf("Tampilkan grafik","Samarkan nilai").forEachIndexed{i,text->
                    if(i>0)Hairline(68)
                    Row(Modifier.fillMaxWidth().height(68.dp).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
                        Lead(if(i==0)R.drawable.garage_chart_no_axes_combined else R.drawable.garage_eye_off)
                        Spacer(Modifier.width(12.dp));Box(Modifier.weight(1f)){Txt(text,14)}
                        SmallToggle(if(i==0)notify else hidden,true,"toggle$i",text){if(i==0)notify=!notify else hidden=!hidden}
                    }
                }
                Hairline(68)
                Row(Modifier.fillMaxWidth().height(68.dp).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
                    Lead(R.drawable.garage_palette);Spacer(Modifier.width(12.dp));Txt("Warna studio");Flex()
                    Box(Modifier.size(24.dp).garageSwatch(garagePaints[0],true));Spacer(Modifier.width(12.dp));GarageIcon(R.drawable.garage_chevron_right,fog,18)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().height(56.dp).background(dangerInk.copy(.08f),GarageCapsule)
                .testTag("erase").motionClick{confirm=true},horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                GarageIcon(R.drawable.garage_trash_2,dangerInk,20);Spacer(Modifier.width(10.dp));Txt("Hapus kendaraan",15,dangerInk)
            }
            Spacer(Modifier.height(24.dp))
        }
        GarageOverlay(confirm,Modifier.fillMaxSize()){
            GarageDecision(Decision.Delete,photo,{confirm=false},{confirm=false;removed=true},active=confirm,masked=hidden)
        }
        GarageOverlay(removed,Modifier.fillMaxSize()){
            Column(Modifier.fillMaxSize().background(day).padding(16.dp)){
                H("Garasi","3 kendaraan")
                Box(Modifier.fillMaxWidth().weight(1f),Alignment.Center){Txt("Motor kampus dihapus",17)}
                Row(Modifier.fillMaxWidth().reviewSurface(32).padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                    Lead(R.drawable.garage_check);Spacer(Modifier.width(10.dp));Txt("Kendaraan dihapus",14);Flex()
                    Box(Modifier.height(48.dp).testTag("undo").motionClick{removed=false},Alignment.Center){Txt("Urungkan",14,sky)}
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private class AmountWithPrefix:androidx.compose.ui.text.input.VisualTransformation {
    private val group=id.lajur.mobile.RupiahGrouping('.')
    override fun filter(text:androidx.compose.ui.text.AnnotatedString):androidx.compose.ui.text.input.TransformedText{
        val result=group.filter(text)
        if(text.isEmpty())return result
        return androidx.compose.ui.text.input.TransformedText(
            androidx.compose.ui.text.AnnotatedString("Rp"+result.text.text),object:androidx.compose.ui.text.input.OffsetMapping{
                override fun originalToTransformed(offset:Int)=2+result.offsetMapping.originalToTransformed(offset)
                override fun transformedToOriginal(offset:Int)=result.offsetMapping.transformedToOriginal((offset-2).coerceAtLeast(0))
            })
    }
}
