package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// A shared heading, with the contribution calculated by the owning ledger.
@Composable
internal fun JournalDayHeading(date: java.time.LocalDate, today: java.time.LocalDate,
    net: java.math.BigInteger, count: Int, transfersOnly: Boolean, modifier: Modifier = Modifier) {
    val s = style
    val amount = (if (net.signum() > 0) "+" else "") + s.grossMoney(net)
    val dayName = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL,
        if (s.english) java.util.Locale.ENGLISH else java.util.Locale.forLanguageTag("id-ID"))
    val dateLabel = if (date == today) s("Hari ini", "Today")
        else if (date == today.minusDays(1)) s("Kemarin", "Yesterday") else dayName
    val fullDate = s.day(date) + " " + date.year
    ValuePair(if (count > 1 && !transfersOnly) amount else "", modifier
        .padding(horizontal = 3.dp).padding(top = 16.dp, bottom = 7.dp)
        .testTag("journal-day-" + date).clearAndSetSemantics {
            heading()
            contentDescription = fullDate + if (transfersOnly) s(", transfer", ", transfers")
                else s(", arus bersih ", ", net flow ") + amount
        }, if (net.signum() > 0) s.green else s.muted, 12) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            val caption=if(date.year==today.year) s.day(date) else fullDate
            Label(if(date==today || date==today.minusDays(1)) dateLabel+" · "+caption else caption,
                13,true,if(date==today)s.blue else s.muted,modifier=Modifier.componentEntrance(0))
        }
    }
}

@Composable
internal fun EntryLine(e: Entry, model: LabModel, origin: Panel? = null, refunds: RefundIndex? = null, contribution: Long? = null, showDate:Boolean=false) {
    val s = style
    BookJournalRow(JournalItem(e.note.ifBlank { e.category.name }, e.signed, e.isCashFlow),
        tag = "journal-record-" + e.id, mark = { Entity(e.category) },
        open = { model.update { copy(panel = Panel.Receipt, receipt = e, receiptOrigin = origin) } }) {
            if(e.outsideWallet)Label(s("Transfer luar buku","Outside-wallet transfer"),12,color=s.muted)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                val time = e.time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                val caption = (if(showDate) s.day(e.date) else time) + "  ·  " + e.account.name
                Label(caption, 12, color = s.muted, lines=2)
            }
            if (contribution!=null) Label(s("Porsi ","Share ")+s.money(contribution,true),12,color=s.muted)
            else if (refunds != null && refunds.linked(e.id)) {
                val net = refunds.net(e).signed
                Label(if (net == e.signed) s("Pengembalian ditangguhkan","Refund paused")
                    else s("Bersih ","Net ")+s.money(net,true), 12, color=s.muted,
                    modifier=Modifier.testTag("journal-net-"+e.id))
            }
    }
}
