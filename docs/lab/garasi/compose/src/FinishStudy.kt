package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*

@Composable internal fun FinishStudy(){
    var basis by remember { mutableIntStateOf(0) }
    var graph by remember { mutableStateOf(false) }
    var mask by remember { mutableStateOf(true) }
    var filter by remember { mutableIntStateOf(0) }
    val labels=listOf("Nilai kini","Sejak beli")
    Column(Modifier.fillMaxSize().background(day).padding(horizontal=18.dp)){
        Spacer(Modifier.height(42.dp))
        Txt("LAJUR.    /    GARASI",12,sky,730)
        Spacer(Modifier.height(9.dp))
        Txt("Pill dan sakelar",30,snow,730)
        Spacer(Modifier.height(23.dp))
        Column(Modifier.fillMaxWidth().reviewSurface(48,tint=Color(0xff323c49)).padding(17.dp)){
            Txt("Tampilan nilai",17,snow,730)
            Spacer(Modifier.height(9.dp))
            repeat(2) { i ->
                if(i==1)Box(Modifier.fillMaxWidth().height(1.dp).background(enamel.copy(.08f)))
                Row(Modifier.fillMaxWidth().height(77.dp), verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Txt(if(i==0)"Pilihan A" else "Pilihan B",15,snow)
                        Spacer(Modifier.height(3.dp));Txt(labels[if(i==0)basis else 1-basis],12,mist,500)
                    }
                    GaragePillTabs(labels,if(i==0)basis else 1-basis,"pair$i"){basis=if(i==0)it else 1-it}
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().reviewSurface(46).padding(17.dp)){
            Txt("Tampilan Garasi",17,snow,730)
            Spacer(Modifier.height(9.dp))
            listOf("Tampilkan grafik","Sembunyikan nominal","Ingat pilihan").forEachIndexed { i,t ->
                if(i>0)Box(Modifier.fillMaxWidth().height(1.dp).background(enamel.copy(.08f)))
                Row(Modifier.fillMaxWidth().height(59.dp), verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.weight(1f)){Txt(t,14,if(i==2)mist else snow)}
                    Box(Modifier.alpha(if(i==2).38f else 1f)){
                        SmallToggle(if(i==0)graph else i==1&&mask,i!=2,"example$i",t){if(i==0)graph=!graph else mask=!mask}
                    }
                }
            }
        }
        Spacer(Modifier.height(17.dp))
        Column(Modifier.fillMaxWidth().reviewSurface(46).padding(12.dp)){
            Box(Modifier.padding(start=5.dp,top=4.dp,bottom=12.dp)){Txt("Jenis kendaraan",17,snow,730)}
            GaragePillTabs(listOf("Semua","Motor","Mobil","Sepeda"),filter,"class",81.dp){filter=it}
        }
    }
}
