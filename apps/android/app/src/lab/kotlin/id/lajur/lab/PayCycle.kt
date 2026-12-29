package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal data class PayCycle(val start:LocalDate, val next:LocalDate) {
    fun daysLeft(today:LocalDate)=ChronoUnit.DAYS.between(today,next)
}
internal fun GeneralPrefs.cycle(today:LocalDate):PayCycle {
    val candidate=today.withDayOfMonth(payday)
    val start=if (candidate<=today) candidate else candidate.minusMonths(1)
    return PayCycle(start,start.plusMonths(1))
}

// A fixed journal range. Do not silently move prior saved ranges,
// change the budget month or create a salary record.
internal fun JournalFilter.sincePayday(prefs:GeneralPrefs,today:LocalDate)=
    copy(window=null,monthOnly=false,from=prefs.cycle(today).start,until=today)

@Composable internal fun PayCycleSettings(session:Session,book:Ledger,model:LabModel){
    val s=style
    val prefs=session.general
    val cycle=prefs.cycle(book.asOf)
    var show by remember { mutableStateOf(false) }
    CatalogGroup {
        CatalogRow(s("Tanggal gajian","Payday"),s("Setiap tanggal ","Day ")+prefs.payday+
            s(" · berikutnya "," · next ")+s.day(cycle.next),glyph=LajurGlyph.Calendar,
            modifier=Modifier.testTag("payday-choice"),open={show=!show})
        if (show) {
            Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                Label(s("Pilih tanggal 1–28 agar tersedia setiap bulan. Tidak ada pemasukan otomatis.",
                    "Choose day 1–28 so it exists every month. No income is recorded automatically."),13,color=s.muted)
                val columns=if (androidx.compose.ui.platform.LocalDensity.current.fontScale>1.4f) 3 else 4
                Column(Modifier.selectableGroup(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)){
                    for (days in (1..28).chunked(columns)) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.caption)){
                        for (day in days) {
                            val active=day==prefs.payday
                            Box(Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget).clip(RoundedCornerShape(14.dp))
                                .choiceFill(if(active)s.text else s.field)
                                .testTag("payday-"+day).motionSelect(active,!session.saving){
                                    model.update{
                                        if(panel==Panel.General && ledger===book)copy(general=general.copy(payday=day)) else this
                                    }
                                },contentAlignment=Alignment.Center) {
                                Label(day.toString(),15,active,if(active)s.actionText else s.text)
                            }
                        }
                        repeat(columns-days.size){Spacer(Modifier.weight(1f))}
                    }
                }
                Label(s.day(cycle.start)+" – "+s.day(book.asOf)+" · "+cycle.daysLeft(book.asOf)+
                    s(" hari ke gajian"," days to payday"),14,true)
                Action(s("Jurnal sejak gajian","Journal since payday"),Modifier.fillMaxWidth().testTag("payday-journal")) {
                    model.update{
                        if(panel!=Panel.General || ledger!==book)this
                        else openJournal(JournalFilter().sincePayday(general,book.asOf))
                    }
                }
            }
        }
    }
}
