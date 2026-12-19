package id.lajur.lab

import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONObject

internal enum class ExportFormat(val extension:String,val mime:String,val title:String){
    Json("json","application/json","JSON"),Csv("zip","application/zip","CSV (ZIP)"),
    Xlsx("xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","Excel (XLSX)")
}
internal enum class ExportGroup(val key:String){Transactions("transactions"),Budgets("budgets"),Subscriptions("subscriptions"),Investments("investments")}
internal val accountExportGroups = setOf(ExportGroup.Transactions, ExportGroup.Subscriptions)
internal data class ExportSpec(val format:ExportFormat=ExportFormat.Json,val groups:Set<ExportGroup> = ExportGroup.entries.toSet(),
    val from:LocalDate?=null,val to:LocalDate?=null,val accounts:Set<String> = emptySet(),val journal:JournalQuery?=null){
    val scoped get() = accounts.isNotEmpty() || from != null || to != null
    // The account filter is a hard boundary, including for callers outside Compose.
    val selectedGroups get() = if (accounts.isEmpty()) groups else groups.intersect(accountExportGroups)
    fun valid(ledger:Ledger)= selectedGroups.isNotEmpty() && (journal==null || (journal.filters.valid && groups==setOf(ExportGroup.Transactions) &&
        accounts.isEmpty() && from==null && to==null)) && groups.isNotEmpty()&&(from==null||to==null||from<=to)&&accounts.all{id->ledger.accounts.any{it.id==id}}
    fun includes(date:LocalDate)=(from==null||date>=from)&&(to==null||date<=to)
    fun includesEntry(row: Entry) = (accounts.isEmpty() || row.account.id in accounts) && includes(row.date)
    fun overlaps(start:LocalDate,end:LocalDate)=(from==null||end>from)&&(to==null||start<=to)
    fun filename(date:LocalDate)="Lajur-Lab-"+date+"."+format.extension
}
internal data class ExportTable(val name:String,val columns:List<String>,val rows:List<List<Any?>>){
    init{require(name.matches(Regex("[a-z_]{1,31}"))&&columns.isNotEmpty()&&rows.all{it.size==columns.size})}
}
internal data class ExportBundle(val date:LocalDate,val tables:List<ExportTable>){
    val rowCount=tables.sumOf{it.rows.size}
    init{require(rowCount<=250_000&&tables.map{it.name}.distinct().size==tables.size)}
}
internal enum class ExportStatus{Cancelled,Failed,Unverified,Mismatch,Saved}
internal class ExportRequest(val book:Ledger,spec:ExportSpec){
    val key=java.util.UUID.randomUUID().toString()
    val spec=spec.copy(groups=spec.groups.toSet(),accounts=spec.accounts.toSet())
}

// Verification is a point-in-time read of the selected document only. No
// permanent grants, cached documents, retry or provider deletion on failure.
internal fun verifiedExport(bundle:ExportBundle,format:ExportFormat,
    openOutput:()->OutputStream?,openInput:()->java.io.InputStream?):ExportStatus {
    val expected=java.security.MessageDigest.getInstance("SHA-256")
    var size=0L
    try {
        val output=openOutput()?:return ExportStatus.Failed
        output.use{destination->
            // The ZIP encoder closes its wrapper. Only the owner closes the
            // actual provider stream, including failures during finalization.
            val sink=object:OutputStream(){
                override fun write(b:Int){
                    expected.update(b.toByte())
                    destination.write(b)
                    size++
                }
                override fun write(b:ByteArray,off:Int,len:Int){
                    expected.update(b,off,len)
                    destination.write(b,off,len)
                    size+=len
                }
                override fun flush()=destination.flush()
            }
            writeExport(bundle,format,sink)
            sink.flush()
        }
    } catch(e:Exception) {
        if(e is java.util.concurrent.CancellationException)throw e
        return ExportStatus.Failed
    }
    if(size<=0L)return ExportStatus.Failed
    return try{
        val actual=java.security.MessageDigest.getInstance("SHA-256")
        val input=openInput()?:return ExportStatus.Unverified
        input.use{stream->
            val buffer=ByteArray(16384)
            try{
                var remaining=size
                while(remaining>0){
                    val n=stream.read(buffer,0,minOf(remaining,buffer.size.toLong()).toInt())
                    if(n<0)return ExportStatus.Mismatch
                    if(n==0)return ExportStatus.Unverified
                    actual.update(buffer,0,n)
                    remaining-=n.toLong()
                }
                if(stream.read()!=-1 || !java.security.MessageDigest.isEqual(expected.digest(),actual.digest()))
                    ExportStatus.Mismatch else ExportStatus.Saved
            }finally{buffer.fill(0)}
        }
    }catch(e:Exception){
        if(e is java.util.concurrent.CancellationException)throw e
        ExportStatus.Unverified
    }
}

internal fun Ledger.exportBundle(spec:ExportSpec):ExportBundle{
    require(spec.valid(this))
    spec.journal?.let { query ->
        // A scoped export must contain no unrelated catalog, account balance,
        // future posting or refund counterpart outside the visible result.
        val result=journalResult(query)
        require(result.count>0)
        val summary=ExportTable("summary",listOf("rows","income_idr","expense_idr","net_idr"),
            listOf(listOf(result.count,result.income,result.expense,result.net)))
        val rows=ExportTable("journal",listOf("date","time","account","primary_category","note","payment",
            "original_idr","contribution_idr","type"),result.groups.values.flatten().map { e ->
            listOf(e.date.toString(),e.time.toString(),e.account.name,e.category.name,e.note,e.payment,
                e.signed,result.contributions.getValue(e.id),when {
                    e.balanceAdjustment -> "adjustment"
                    e.outsideWallet -> "outside_wallet"
                    e.transfer!=null -> "transfer"
                    else -> "cash_flow"
                })
        })
        return ExportBundle(asOf,listOf(summary,rows))
    }
    val chosen=accounts.filter{spec.accounts.isEmpty()||it.id in spec.accounts}
    val chosenIds=chosen.map{it.id}.toSet()
    // Avoid copying a large journal for unrelated export groups.
    val rows = if (ExportGroup.Transactions in spec.selectedGroups)
        (entries.asSequence() + planned.asSequence()).filter(spec::includesEntry).toList()
    else emptyList()
    fun table(name:String,columns:String,rows:List<List<Any?>>)=ExportTable(name,columns.split(" "),rows)
    val tables=buildList{
        add(table("manifest","key value",listOf(listOf("schema","lajur-native-lab-1"),listOf("synthetic",true),listOf("currency","IDR"),listOf("as_of",asOf.toString()))))
        if(ExportGroup.Transactions in spec.selectedGroups){
            add(table("transactions","id date time account_id category_id amount_idr payment note transfer_id payee_id tags reference url planned balance_adjustment",
                rows.map{e->listOf(e.id,e.date.toString(),e.time.toString(),e.account.id,e.category.id,e.signed,e.payment,e.note,e.transfer,e.payeeId,e.tagIds.sorted().joinToString("|"),e.reference,e.url,e.isPlanned,e.balanceAdjustment)}))
            val outside=rows.filter{it.outsideWallet}
            if(outside.isNotEmpty())add(table("outside_wallet","transaction_id",outside.map{listOf(it.id)}))
            add(table("splits","transaction_id category_id amount_idr note",rows.flatMap{e->e.splits.map{sp->listOf(e.id,sp.category.id,sp.amount,sp.note)}}))
            val exported = rows.mapTo(hashSetOf()) { it.id }
            val links = refunds.filter { refundIndex.active(it) && it.original in exported && it.refund in exported }
            if (links.isNotEmpty()) add(table("refund_links","credit_id purchase_id split_category_id amount_idr",
                links.map { listOf(it.refund, it.original, it.splitCategory, it.amount) }))
            // A scoped statement only needs the identifiers and labels of
            // references in these rows. Never attach unrelated contact aliases,
            // tag descriptions, current balances or vehicle valuations.
            val references = if (spec.scoped) buildSet<String> {
                rows.forEach { row ->
                    add(row.category.id)
                    row.splits.forEach { add(it.category.id) }
                }
                val parents = categories.associate { it.id to it.parentId }
                for (id in toList()) {
                    var parent = parents[id]
                    while (parent != null && add(parent)) parent = parents[parent]
                }
            } else emptySet()
            val tags = if (spec.scoped) rows.flatMapTo(hashSetOf()) { it.tagIds } else emptySet()
            val people = if (spec.scoped) rows.mapNotNullTo(hashSetOf()) { it.payeeId } else emptySet()
            val usedAccounts = if (spec.scoped) rows.mapTo(hashSetOf()) { it.account.id } else emptySet()
            add(table("accounts","id name category opening_idr opening_date balance_idr credit_limit_idr default_payment",
                chosen.filter { !spec.scoped || it.id in usedAccounts }.map{a->
                    if (spec.scoped) listOf(a.id, a.name, null, null, null, null, null, null)
                    else listOf(a.id,a.name,catalog.accounts[a.id]?.kind,a.opening,a.openingDate?.toString(),balances.getValue(a),catalog.accounts[a.id]?.creditLimit,catalog.accounts[a.id]?.defaultPayment)}))
            if(!spec.scoped){
                val archived=chosen.filter{isArchived(it.id)}
                if(archived.isNotEmpty())add(table("archived_accounts","account_id",archived.map{listOf(it.id)}))
            }
            add(table("categories","id name parent_id type color icon",categories.filter { !spec.scoped || it.id in references }.map{c->listOf(c.id,c.name,c.parentId?.takeIf { !spec.scoped || it in references },c.type,c.color,c.icon)}))
            add(table("tags","id name color description",catalog.tags.filter { !spec.scoped || it.id in tags }.map{t->listOf(t.id,t.name,t.color,t.description.takeUnless { spec.scoped })}))
            add(table("payees","id name default_category_id aliases",catalog.payees.filter { !spec.scoped || it.id in people }.map{p->
                if (spec.scoped) listOf(p.id,p.name,null,null) else listOf(p.id,p.name,p.categoryId,p.aliases.sorted().joinToString("|"))}))
            add(table("vehicles","id account_id type make model year purchase_price_idr purchase_date anchor_value_idr anchor_date preset rate_pct floor_pct",
                catalog.vehicles.filter{!spec.scoped && it.id in chosenIds}.map{v->listOf(v.id,v.id,v.method.type.key,v.make,v.model,v.year,v.purchasePrice,v.purchaseDate.toString(),v.anchor.value,v.anchor.date.toString(),v.method.preset.key,v.method.rate,v.method.floor)}))
        }
        if(ExportGroup.Budgets in spec.selectedGroups){
            val periods=catalog.periods().filter { spec.overlaps(it.start,it.end) }
            add(table("budgets","id name start end",periods.map { listOf(it.id,it.name,it.start.toString(),it.end.toString()) }))
            add(table("budget_lines","budget_id id name group_id assigned_idr category_ids",periods.flatMap { b ->
                b.lines.map { l -> listOf(b.id,l.id,l.name,l.groupId,l.assigned,l.categoryIds.sorted().joinToString("|")) }
            }))
            add(table("budget_groups","budget_id id name sort_order",periods.flatMap { b ->
                b.groups.map { g -> listOf(b.id,g.id,g.name,g.order) }
            }))
        }
        if(ExportGroup.Investments in spec.selectedGroups) {
            // Only include parent records referenced by an in-range event when filtered.
            // Omit import fingerprints, input paths and external identifiers.
            val allDates=spec.from==null && spec.to==null
            val portfolios=catalog.portfolios.filter { p -> allDates || p.events.any { spec.includes(it.date) } }
            val deals=catalog.ventureDeals.filter { d -> allDates || d.events.any { spec.includes(it.date) } }
            add(table("portfolios","id name kind enabled",portfolios.map { p ->
                listOf(p.id,p.name,p.kind.name,p.enabled)
            }))
            add(table("portfolio_events","portfolio_id id date type amount_idr symbol units price_idr fee_idr note",
                portfolios.flatMap { p -> p.events.filter { spec.includes(it.date) }.map { e ->
                    listOf(p.id,e.id,e.date.toString(),e.kind.name,e.amount,e.symbol,e.units,e.price,e.fee,e.note)
                }}))
            add(table("venture_deals","id name subtype platform",deals.map { d ->
                listOf(d.id,d.name,d.subtype.name,venturePlatform(d.platformId)?.name)
            }))
            add(table("venture_events","deal_id id date type gross_idr carry_idr nav_idr entry_fee_idr note",
                deals.flatMap { d -> d.events.filter { spec.includes(it.date) }.map { e ->
                    val initial=e.kind==VentureEventKind.Initial
                    listOf(d.id,e.id,e.date.toString(),e.kind.name,if(initial)d.principal else e.gross,
                        e.carry,e.nav,if(initial)d.actualEntryFee else null,e.note)
                }}))
        }
        if(ExportGroup.Subscriptions in spec.selectedGroups){
            val allDates = spec.from == null && spec.to == null
            val selected = bills.filter { bill ->
                (spec.accounts.isEmpty() || bill.accountId in spec.accounts) &&
                    (allDates || bill.due?.let(spec::includes) == true || bill.periods.any { spec.includes(it.due) })
            }
            add(table("subscriptions","id name type frequency direction active amount_idr start end due account_id category_id notes",
                selected.map{b->listOf(b.id,b.name,b.type.key,b.frequency.key,b.direction.name.lowercase(),b.active,b.expectedAmount,b.start.toString(),b.end?.toString(),b.due?.takeIf(spec::includes)?.toString(),b.accountId,b.categoryId,b.notes)}))
            // Bill settings may have changed since payment. Check the actual
            // posting separately from its due date and current bill account.
            val referenced = selected.asSequence().flatMap { it.periods.asSequence() }
                .filter { spec.includes(it.due) }.mapNotNull { it.transactionId }.toHashSet()
            val allowed = if (referenced.isEmpty()) emptySet() else entries.asSequence()
                .filter { it.id in referenced && spec.includesEntry(it) }.map { it.id }.toHashSet()
            add(table("subscription_periods", "subscription_id due status transaction_id",
                selected.flatMap { bill ->
                    bill.periods.filter { spec.includes(it.due) }.map { period ->
                        listOf(bill.id, period.due.toString(), period.status.name.lowercase(),
                            period.transactionId?.takeIf { it in allowed })
                    }
                }))
        }
    }
    return ExportBundle(asOf,tables)
}

// Keep a single JSON row and a small text buffer live. The output stream
// belongs to the document provider. Propagate all write and flush errors.
private fun exportJson(bundle: ExportBundle, out: OutputStream) {
    val writer = out.bufferedWriter(Charsets.UTF_8)
    writer.write("""{"schema":"lajur-native-lab-1","synthetic":true,"currency":"IDR","as_of":"${bundle.date}","tables":{""")
    bundle.tables.forEachIndexed { index, table ->
        if (index > 0) writer.write(",")
        writer.write(JSONObject.quote(table.name))
        writer.write(":[")
        table.rows.forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) writer.write(",")
            val item = JSONObject()
            table.columns.forEachIndexed { i, key -> item.put(key, row[i] ?: JSONObject.NULL) }
            writer.write(item.toString())
        }
        writer.write("]")
    }
    writer.write("}}")
    writer.flush()
}
private fun csvCell(v:Any?):String{
    val original=v?.toString().orEmpty()
    // Keep numeric cells numeric. Ignore invisible prefixes when checking
    // user-entered text, including a BOM or directional formatting marks.
    val first = if (v is String) original.firstOrNull {
        !it.isWhitespace() && !it.isISOControl() && it.category != CharCategory.FORMAT
    } else null
    val safe = if (first != null && first in "=+-@＝＋－＠") "'"+original else original
    return "\""+safe.replace("\"","\"\"")+"\""
}
// Excel decodes _xHHHH_ sequences even inside inline strings. Protect
// literal prefixes before emitting control escapes, especially CR in CRLF.
private val escapedCellPrefix=Regex("_[xX][0-9a-fA-F]{4}_")
private fun xml(v:Any?):String {
    val raw=v?.toString().orEmpty()
    require(raw.length<=32767)
    return buildString(raw.length){
        raw.forEachIndexed{i,c->
            when {
                c=='_' && escapedCellPrefix.matchesAt(raw,i)->append("_x005F_")
                c=='&'->append("&amp;")
                c=='<'->append("&lt;")
                c=='>'->append("&gt;")
                c=='"'->append("&quot;")
                (c.code<32 && c!='\t' && c!='\n') || c.code in 65534..65535 ->
                    append("_x").append(c.code.toString(16).uppercase().padStart(4,'0')).append('_')
                else->append(c)
            }
        }
    }
}
private fun col(index:Int):String{
    var n=index+1;var s=""
    while(n>0){n--;s=('A'+n%26)+s;n/=26}
    return s
}
private fun ZipOutputStream.writeText(name:String,value:String){
    putNextEntry(ZipEntry(name));write(value.toByteArray(Charsets.UTF_8));closeEntry()
}
private const val SHEET_NS="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val REL_NS="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val PKG_NS="http://schemas.openxmlformats.org/package/2006/relationships"
private fun xlsx(bundle:ExportBundle,out:OutputStream){
    val decl="<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    ZipOutputStream(out).use{zip->
        val overrides=bundle.tables.indices.joinToString(""){i->"<Override PartName=\"/xl/worksheets/sheet${i+1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"}
        zip.writeText("[Content_Types].xml",decl+"<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"+overrides+"</Types>")
        zip.writeText("_rels/.rels",decl+"<Relationships xmlns=\"$PKG_NS\"><Relationship Id=\"rId1\" Type=\"$REL_NS/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
        val sheets=bundle.tables.mapIndexed{i,t->"<sheet name=\"${xml(t.name)}\" sheetId=\"${i+1}\" r:id=\"rId${i+1}\"/>"}.joinToString("")
        zip.writeText("xl/workbook.xml",decl+"<workbook xmlns=\"$SHEET_NS\" xmlns:r=\"$REL_NS\"><sheets>$sheets</sheets></workbook>")
        val links=bundle.tables.indices.joinToString(""){i->"<Relationship Id=\"rId${i+1}\" Type=\"$REL_NS/worksheet\" Target=\"worksheets/sheet${i+1}.xml\"/>"}
        zip.writeText("xl/_rels/workbook.xml.rels",decl+"<Relationships xmlns=\"$PKG_NS\">$links</Relationships>")
        bundle.tables.forEachIndexed{i,t->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet${i+1}.xml"))
            fun part(s:String)=zip.write(s.toByteArray(Charsets.UTF_8))
            part(decl+"<worksheet xmlns=\"$SHEET_NS\"><sheetData>")
            (listOf(t.columns)+t.rows).forEachIndexed{r,row->
                val rid=r+1
                part("<row r=\"$rid\">")
                row.forEachIndexed{c,v->
                    val cell=col(c)+rid
                    when(v){
                        null->Unit
                        // Excel preserves only 15 significant decimal digits in numeric cells.
                        is Long -> {
                            if (v in -999_999_999_999_999L..999_999_999_999_999L)
                                part("<c r=\"$cell\"><v>$v</v></c>")
                            else part("<c r=\"$cell\" t=\"inlineStr\"><is><t>$v</t></is></c>")
                        }
                        is Number->part("<c r=\"$cell\"><v>${xml(v)}</v></c>")
                        is Boolean->part("<c r=\"$cell\" t=\"b\"><v>${if(v)1 else 0}</v></c>")
                        else->part("<c r=\"$cell\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xml(v)}</t></is></c>")
                    }
                }
                part("</row>")
            }
            part("</sheetData></worksheet>");zip.closeEntry()
        }
    }
}
internal fun writeExport(bundle:ExportBundle,format:ExportFormat,out:OutputStream){
    when(format){
        ExportFormat.Json->exportJson(bundle, out)
        ExportFormat.Csv->ZipOutputStream(out).use{zip->
            zip.writeText("manifest.json",JSONObject().put("schema","lajur-native-lab-1").put("synthetic",true).put("currency","IDR").put("as_of",bundle.date.toString()).toString(2))
            bundle.tables.forEach{t->
                zip.putNextEntry(ZipEntry(t.name+".csv"))
                zip.write(byteArrayOf(0xEF.toByte(),0xBB.toByte(),0xBF.toByte()))
                (listOf(t.columns)+t.rows).forEach{row->zip.write((row.joinToString(","){csvCell(it)}+"\r\n").toByteArray(Charsets.UTF_8))}
                zip.closeEntry()
            }
        }
        ExportFormat.Xlsx->xlsx(bundle,out)
    }
}
