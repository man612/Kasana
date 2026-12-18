@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

internal const val CSV_MAX_BYTES=2*1024*1024
private const val CSV_MAX_ROWS=2000
internal const val TRADE_PASTE_LIMIT=200_000
internal const val STATEMENT_PASTE_LIMIT=100_000

// Never parse a prefix. A cut can turn a valid final amount into a different one.
internal data class CsvPaste(val limit:Int,val text:String="",val refused:Boolean=false) {
    val ready get()=!refused && text.isNotBlank() && text.length<=limit
    fun edit(next:String)=if(next.length>limit)copy(refused=true) else copy(text=next,refused=false)
}
internal enum class ImportFormat(val title:String){Csv("CSV"),Ofx("OFX")}
internal data class CsvTable(val headers:List<String>,val rows:List<List<String>>,val delimiter:Char,
    val format:ImportFormat=ImportFormat.Csv,val sourceRefs:List<String> = emptyList()){
    init{require(if(format==ImportFormat.Ofx)sourceRefs.size==rows.size else sourceRefs.isEmpty())}
}
internal enum class CsvDateOrder{DayFirst,MonthFirst}
private val debitHeaders=setOf("debit","debet","pengeluaran","outflow")
private val creditHeaders=setOf("credit","kredit","pemasukan","inflow")
internal enum class StatementDirection { Signed, Debit, Credit, Split }

internal data class CsvMap(val date:String,val amount:String,val note:String?,val accountId:String,val categoryId:String,
    val dateOrder:CsvDateOrder?=null,val recalculate:Boolean=false,val allowAutoCategory:Boolean=false,val credit:String?=null){
    val direction:StatementDirection get()=when{
        credit!=null->StatementDirection.Split
        amount.lowercase() in debitHeaders->StatementDirection.Debit
        amount.lowercase() in creditHeaders->StatementDirection.Credit
        else->StatementDirection.Signed
    }
    fun oppositePresent(t:CsvTable)=when(direction){
        StatementDirection.Debit->t.headers.any{it.lowercase() in creditHeaders}
        StatementDirection.Credit->t.headers.any{it.lowercase() in debitHeaders}
        StatementDirection.Split->amount.lowercase() in creditHeaders || credit?.lowercase()?.let{it in debitHeaders}==true
        else->false
    }
    fun valid(t:CsvTable,l:Ledger)=!oppositePresent(t)&&date in t.headers&&amount in t.headers&&date!=amount&&(note==null||(note in t.headers && note!=date && note!=amount))&&
        (credit==null||(t.format==ImportFormat.Csv&&credit in t.headers&&credit!=date&&credit!=amount&&credit!=note&&amount!=note))&&
        l.manualAccounts().any{it.id==accountId}&&l.categories.any{it.id==categoryId&&!it.protected}&&
        (dateOrder!=null||!requiresDateOrder(t))&&(t.format!=ImportFormat.Ofx||(date=="date"&&amount=="amount"&&note=="note"))
    fun requiresDateOrder(t:CsvTable)=t.localDateExample(date)!=null
}
internal enum class CsvRowIssue{Date,Amount,Note,Width,BeforeOpening,DuplicateRef,ConflictingRef,BothSides,NeitherSide,Debit,Credit}
internal data class CsvRow(val index:Int,val date:LocalDate?,val amount:Long?,val note:String,val issue:CsvRowIssue?,val duplicate:Boolean=false,val payeeId:String?=null,val categorySuggestion:String?=null,val enforceCategoryId:String?=null)
internal data class CsvPreview(val rows:List<CsvRow>){
    val valid get()=rows.filter{it.issue==null}
    val recommended get()=valid.filterNot{it.duplicate}.map{it.index}.toSet()
    val invalid get()=rows.count{it.issue!=null}
}
@kotlinx.serialization.Serializable
internal data class CsvBatch(val id:String,val accountId:String,val imported:Int,val skipped:Int,val invalid:Int,
    val before:Long,val after:Long,val rowIds:Set<String>,val date:LocalDate,val openingOffset:Long,val format:ImportFormat=ImportFormat.Csv)
internal enum class CsvStage{Upload,Map,Review,Done}
internal enum class CsvIssue{File,Format,Mapping,Commit}
// Identity is intentional. A callback from an earlier review cannot consent
// to a new import, even if all visible values happen to match.
internal class CsvConsent(val ledger:Ledger,val table:CsvTable,val mapping:CsvMap,
    val preview:CsvPreview,val selected:Set<Int>) {
    fun matches(book:Ledger,wizard:CsvWizard)=book===ledger && wizard.table===table &&
        wizard.mapping==mapping && wizard.preview===preview && wizard.selected==selected
}
internal data class CsvWizard(val stage:CsvStage=CsvStage.Upload,val table:CsvTable?=null,val mapping:CsvMap?=null,
    val preview:CsvPreview?=null,val selected:Set<Int> = emptySet(),val result:CsvBatch?=null,val issue:CsvIssue?=null,val format:ImportFormat=ImportFormat.Csv,
    val consent:CsvConsent?=null,val ofxProblem:OfxProblem?=null)

internal fun readCsv(input:InputStream,declared:Long?=null,checkActive:()->Unit={}):String{
    if(declared!=null && declared !in 0..CSV_MAX_BYTES.toLong())throw java.io.IOException("Invalid document length")
    val b=ByteArrayOutputStream()
    val buffer=ByteArray(8192)
    while(true){
        checkActive()
        val n=input.read(buffer,0,minOf(buffer.size,CSV_MAX_BYTES+1-b.size()))
        if(n<0)break
        require(n>0&&b.size()+n<=CSV_MAX_BYTES)
        b.write(buffer,0,n)
    }
    if(declared!=null && declared!=b.size().toLong())throw java.io.IOException("Incomplete or changed document")
    return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b.toByteArray())).toString()
}
internal fun parseCsv(text:String,delimiter:Char?=null):CsvTable{
    require(text.length<=CSV_MAX_BYTES)
    val src=text.removePrefix("\uFEFF")
    val delim=delimiter?:run{
        var quoted=false;val counts=mutableMapOf(',' to 0,';' to 0,'\t' to 0)
        for(c in src){
            if(c=='"')quoted=!quoted
            if(!quoted&&(c=='\n'||c=='\r'))break
            if(!quoted&&c in counts)counts[c]=counts.getValue(c)+1
        }
        counts.maxBy{it.value}.key
    }
    require(delim in listOf(',',';','\t'))
    val raw=mutableListOf<List<String>>()
    val fields=mutableListOf<String>();val cell=StringBuilder()
    var quoted=false;var closed=false;var pos=0
    fun finishField(){require(fields.size<200);fields.add(cell.toString());cell.setLength(0);closed=false}
    fun finishRow(){
        finishField()
        if(fields.any{it.isNotBlank()})raw.add(fields.toList())
        fields.clear()
        require(raw.size<=CSV_MAX_ROWS+1)
    }
    while(pos<src.length){
        val c=src[pos++]
        when{
            quoted&&c=='"'->{if(pos<src.length&&src[pos]=='"'){cell.append('"');pos++}else{quoted=false;closed=true}}
            quoted->cell.append(c)
            c==delim->finishField()
            c=='\r'||c=='\n'->{if(c=='\r'&&pos<src.length&&src[pos]=='\n')pos++;finishRow()}
            c=='"'&&!closed&&cell.isEmpty()->quoted=true
            closed&&(c==' '||c=='\t')->Unit
            closed||c=='"'->error("Malformed CSV")
            else->cell.append(c)
        }
        require(cell.length<=16384&&fields.size<=200)
    }
    require(!quoted)
    if(fields.isNotEmpty()||cell.isNotEmpty()||closed)finishRow()
    require(raw.size>=2)
    val headers=raw.first().map{it.trim()}
    require(headers.size in 2..200&&headers.all{it.isNotBlank()&&it.length<=200&&it.lowercase() !in setOf("__proto__","prototype","constructor")}&&
        headers.map{it.lowercase()}.distinct().size==headers.size)
    return CsvTable(headers,raw.drop(1),delim)
}
internal fun defaultCsvMap(t:CsvTable,ledger:Ledger,prefs:GeneralPrefs):CsvMap{
    fun find(vararg tokens:String)=t.headers.singleOrNull{h->tokens.any{it.equals(h,true)}}
    val date=find("date","tanggal","time","transaction_date").orEmpty()
    val signed=find("amount","nominal","amount_idr","jumlah")
    val debit=t.headers.singleOrNull{it.lowercase() in debitHeaders}
    val credit=t.headers.singleOrNull{it.lowercase() in creditHeaders}
    val split=t.format==ImportFormat.Csv&&signed==null&&debit!=null&&credit!=null&&date!=debit&&date!=credit
    // A lone positive debit, reference number or running balance must
    // never become income because it was the second column in the file.
    val amount=when{
        split->requireNotNull(debit)
        signed!=null->signed
        t.headers.none{it.lowercase() in setOf("amount","nominal","amount_idr","jumlah")}->debit?:credit.orEmpty()
        else->""
    }
    return CsvMap(date,amount,find("note","description","catatan","keterangan"),prefs.source(ledger).id,
        ledger.defaultCategory.id,credit=credit.takeIf { split })
}

private val unsignedIdr=Regex("[0-9]{1,12}")
private val signedIdr=Regex("[+-]?[0-9]{1,12}")
private fun statementSide(text:String):Long? {
    val v=text.trim()
    if(v.isEmpty()) return 0L
    return v.takeIf { unsignedIdr.matches(it) }?.toLongOrNull()?.takeIf { it<=ACCOUNT_INPUT_LIMIT }
}
private fun splitIssue(raw:String,credit:String):CsvRowIssue? {
    val outgoing=statementSide(raw)?:return CsvRowIssue.Debit
    val incoming=statementSide(credit)?:return CsvRowIssue.Credit
    return when {
        outgoing>0 && incoming>0 -> CsvRowIssue.BothSides
        outgoing==0L && incoming==0L -> CsvRowIssue.NeitherSide
        else -> null
    }
}
internal fun statementAmount(raw:String,credit:String?):Long? {
    if(credit==null) return raw.trim().takeIf { signedIdr.matches(it) }?.toLongOrNull()
        ?.takeIf { it!=0L && it in -ACCOUNT_INPUT_LIMIT..ACCOUNT_INPUT_LIMIT }
    val debit=statementSide(raw)?:return null
    val incoming=statementSide(credit)?:return null
    if((debit==0L)==(incoming==0L))return null
    return incoming-debit
}

private val dateOnlyIso=Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val dateOnlyLocal=Regex("""([0-9]{1,2})([/.-])([0-9]{1,2})\2([0-9]{4})""")
// One shared local-date grammar for bank and portfolio files. Select
// an actual example without assuming that the first row is usable.
internal fun CsvTable.localDateExample(header:String?):String?{
    val index=headers.indexOf(header)
    if(index<0)return null
    return rows.asSequence().mapNotNull{it.getOrNull(index)?.trim()}.firstOrNull{dateOnlyLocal.matches(it)}
}
internal fun parseCsvDate(value:String,order:CsvDateOrder?):LocalDate?{
    val text=value.trim()
    if(dateOnlyIso.matches(text))return runCatching{LocalDate.parse(text)}.getOrNull()
    if(order==null)return null
    val parts=dateOnlyLocal.matchEntire(text)?.groupValues?:return null
    val a=parts[1].toInt()
    val b=parts[3].toInt()
    val year=parts[4].toInt()
    return runCatching{if(order==CsvDateOrder.DayFirst)LocalDate.of(year,b,a)else LocalDate.of(year,a,b)}.getOrNull()
}
@kotlinx.serialization.Serializable
internal data class CsvOrigin(val accountId:String,val day:LocalDate,val amount:Long,val originalNote:String,val sourceRef:String?=null)
private data class CsvKey(val day:LocalDate,val amount:Long,val note:String)
internal fun Ledger.previewCsv(table:CsvTable,map:CsvMap):CsvPreview{
    require(map.valid(table,this))
    val account=manualAccounts().single{it.id==map.accountId}
    val existing=entries.filter{it.account.id==account.id&&it.isCashFlow}.map{CsvKey(it.date,it.signed,it.note.trim().lowercase())}.toMutableSet()
    entries.asSequence().mapNotNull{it.csvOrigin}.filter{it.accountId==account.id}.forEach{existing.add(CsvKey(it.day,it.amount,it.originalNote.trim().lowercase()))}
    // OFX has stable, hashed source identity. Block exact replays (including trash) rather
    // than allowing selection override; CSV fuzzy equivalents remain reviewable.
    val refs=mutableSetOf<String>()
    val conflicts=mutableSetOf<String>()
    if(table.format==ImportFormat.Ofx){
        // Do not choose a winner by row order when two postings with one
        // identity disagree. Block both, including a conflicting first row.
        val facts=mutableMapOf<String,Pair<String,String>>()
        fun observe(ref:String,day:String,value:String){
            val posting=day to value
            if(facts.getOrPut(ref){posting}!=posting)conflicts.add(ref)
        }
        for(entry in entries.asSequence()+planned.asSequence()+deleted.asSequence().flatMap{it.entries.asSequence()}){
            val origin=entry.csvOrigin?:continue
            val ref=origin.sourceRef?:continue
            refs.add(ref)
            observe(ref,origin.day.toString(),origin.amount.toString())
        }
        table.rows.forEachIndexed{i,r->if(r.size==3)observe(table.sourceRefs[i],r[0],r[1])}
    }
    val dateIndex=table.headers.indexOf(map.date);val amountIndex=table.headers.indexOf(map.amount)
    val creditIndex=map.credit?.let{table.headers.indexOf(it)}
    val noteIndex=map.note?.let{table.headers.indexOf(it)}
    val earliest=months.last().month.atDay(1)
    val direction=map.direction
    val rows=table.rows.mapIndexed{i,row->
        if(row.size!=table.headers.size)return@mapIndexed CsvRow(i+1,null,null,"",CsvRowIssue.Width)
        val day=parseCsvDate(row[dateIndex],map.dateOrder)
        val raw=row[amountIndex]
        val amount=when(direction){
            StatementDirection.Debit->statementAmount(raw,"")
            StatementDirection.Credit->statementAmount("",raw)
            else->statementAmount(raw,creditIndex?.let{row[it]})
        }
        val note=noteIndex?.let{row[it].trim()}.orEmpty()
        val issue=when{
            day==null||day<earliest||day>asOf->CsvRowIssue.Date
            account.openingDate!=null&&day<account.openingDate->CsvRowIssue.BeforeOpening
            amount==null->when(direction){
                StatementDirection.Debit->CsvRowIssue.Debit
                StatementDirection.Credit->CsvRowIssue.Credit
                StatementDirection.Split->splitIssue(raw,row[requireNotNull(creditIndex)])?:CsvRowIssue.Amount
                StatementDirection.Signed->CsvRowIssue.Amount
            }
            note.length>1000->CsvRowIssue.Note
            table.format==ImportFormat.Ofx && table.sourceRefs[i] in conflicts->CsvRowIssue.ConflictingRef
            table.format==ImportFormat.Ofx&&!refs.add(table.sourceRefs[i])->CsvRowIssue.DuplicateRef
            else->null
        }
        val duplicate=if(issue==null)!existing.add(CsvKey(requireNotNull(day),requireNotNull(amount),note.lowercase()))else false
        val detected=if(issue==null&&catalog.payeeDetection.description)detectExistingPayee(note)else null
        val suggestion=detected?.let{p->p.categoryId?.takeIf{p.categoryMode!=PayeeCategoryMode.Off&&categories.any{c->c.id==it&&!c.protected}}}
        val enforced=suggestion?.takeIf{map.allowAutoCategory&&detected?.categoryMode==PayeeCategoryMode.Enforce}
        CsvRow(i+1,day,amount,note,issue,duplicate,detected?.id,suggestion,enforced)
    }
    return CsvPreview(rows)
}
internal data class ImportImpact(val before:Long,val total:Long,val openingOffset:Long) {
    val after=checkedSum(before,checkedSum(total,openingOffset))
}

internal fun Ledger.importImpact(account:Account,recalculate:Boolean,rows:List<CsvRow>):ImportImpact {
    val boundary=if(recalculate)entries.asSequence().filter{it.account.id==account.id}.maxOfOrNull{it.date} else null
    var total=0L
    var offset=0L
    for (row in rows) {
        require(row.issue==null)
        val amount=requireNotNull(row.amount)
        total=checkedSum(total,amount)
        if(!recalculate || (boundary!=null && requireNotNull(row.date)<boundary)) offset=checkedSum(offset,-amount)
    }
    checkedSum(account.opening,offset)
    return ImportImpact(balances.getValue(account),total,offset)
}

internal fun Ledger.importCsv(table:CsvTable,map:CsvMap,selected:Set<Int>,batchId:String,
    consent:CsvConsent?=null,reviewed:CsvPreview?=null):Pair<Ledger,CsvBatch>{
    require(batchId.matches(Regex("[A-Za-z0-9-]{1,100}"))&&catalog.csvBatches.none{it.id==batchId})
    val preview=previewCsv(table,map)
    require(reviewed==null || reviewed==preview)
    val accepted=preview.valid.filter{it.index in selected}
    require(accepted.isNotEmpty()&&accepted.size==selected.size)
    if(accepted.any{it.duplicate}) {
        require(consent!=null && consent.ledger===this && consent.table===table &&
            consent.mapping==map && consent.selected==selected && consent.preview==preview)
    }
    val a=manualAccounts().single{it.id==map.accountId}
    val category=categories.single{it.id==map.categoryId&&!it.protected}
    val impact=importImpact(a,map.recalculate,accepted)
    val revised=a.copy(opening=checkedSum(a.opening,impact.openingOffset))
    fun remap(entry:Entry)=if(entry.account.id==a.id)entry.copy(account=revised)else entry
    val payment=catalog.accounts[a.id]?.defaultPayment?:"bankTransfer"
    val existingIds=(entries+planned+deleted.flatMap{it.entries}).map{it.id}.toSet()
    val added=accepted.map{r->
        val day=requireNotNull(r.date)
        val id="csv-"+batchId+"-"+r.index
        require(id !in existingIds)
        val selectedCategory=r.enforceCategoryId?.let{cid->categories.single{it.id==cid}}?:category
        Entry(id,day,revised,selectedCategory,r.note,requireNotNull(r.amount),payment,null,payeeId=r.payeeId,time=if(day==asOf)minOf(LocalTime.NOON,asOfTime)else LocalTime.NOON,importedForAutomation=true,automationCategoryProtected=!map.allowAutoCategory||r.enforceCategoryId!=null,csvOrigin=CsvOrigin(a.id,day,requireNotNull(r.amount),r.note,table.sourceRefs.getOrNull(r.index-1)))
    }
    val next=copy(accounts=accounts.map{if(it.id==a.id)revised else it},
        entries=(entries.map(::remap)+added).sortedByDescending{it.date},planned=planned.map(::remap),
        deleted=deleted.map{it.copy(entries=it.entries.map(::remap))}).reconcileTrackers()
    check(next.balances.getValue(revised)==impact.after)
    val batch=CsvBatch(batchId,a.id,added.size,preview.valid.size-added.size,preview.invalid,impact.before,
        impact.after,added.map{it.id}.toSet(),asOf,impact.openingOffset,table.format)
    return next.copy(catalog=next.catalog.copy(csvBatches=next.catalog.csvBatches+batch)).applyLiveRules(batch.rowIds) to batch
}


internal fun Ledger.csvBatch(id:String?)=catalog.csvBatches.firstOrNull{it.id==id}
internal fun Ledger.canRemoveCsvBatch(id:String):Boolean{
    val b=csvBatch(id)?:return false
    if(b.rowIds.any { refundIndex.linked(it) } || manualAccounts().none{it.id==b.accountId})return false
    val rows=entries.filter{it.id in b.rowIds}
    return rows.size==b.rowIds.size&&rows.all{it.account.id==b.accountId&&it.isCashFlow}&&
        catalog.groups.none{g->g.transactionIds.any{it in b.rowIds}}&&
        catalog.trackers.none{t->t.manualLinks.any{it in b.rowIds}}&&
        bills.none{bill->bill.periods.any{it.transactionId in b.rowIds}}&&
        catalog.loans.none{p->p.linkedCategories.keys.any{it in b.rowIds}}
}
internal fun Ledger.removeCsvBatch(id:String):Ledger{
    require(canRemoveCsvBatch(id))
    val b=requireNotNull(csvBatch(id))
    val account=manualAccounts().single{it.id==b.accountId}
    val revised=account.copy(opening=checkedSum(account.opening,-b.openingOffset))
    fun remap(e:Entry)=if(e.account.id==account.id)e.copy(account=revised)else e
    return copy(accounts=accounts.map{if(it.id==account.id)revised else it},
        entries=entries.filterNot{it.id in b.rowIds}.map(::remap),
        planned=planned.map(::remap),deleted=deleted.map{it.copy(entries=it.entries.map(::remap))},
        catalog=catalog.copy(csvBatches=catalog.csvBatches.filterNot{it.id==id},records=catalog.records-b.rowIds,
            trackers=catalog.trackers.map{t->t.copy(ruleLinks=t.ruleLinks-b.rowIds,rejected=t.rejected-b.rowIds)})).reconcileTrackers()
}
