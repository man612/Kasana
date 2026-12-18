package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.math.BigDecimal
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.security.MessageDigest
import java.util.Locale

internal enum class RegisterFormat(val title:String){Ynab("YNAB"),Wallet("Wallet (BudgetBakers)")}
internal enum class RegisterIssue{Width,Account,Currency,Date,Amount,AmbiguousAmount,Direction,Metadata,Opening,Transfer}
internal data class RegisterRow(val index:Int,val account:String,val stamp:LocalDateTime,val signed:Long,
    val opening:Boolean=false,val transfer:Boolean=false,val target:String?=null,val category:String="",val payee:String="",
    val note:String="",val labels:String="",val payment:String="bankTransfer",val currencyUnknown:Boolean=false,val rawPayment:String="")
internal data class RegisterProblem(val index:Int,val issue:RegisterIssue)
// No line numbers in the new identity. Length-prefix each normalized field
// and sort whole records. Identical rows retain their multiplicity.
private fun RegisterRow.recordKey()=buildString{
    for(value in listOf(account,stamp.toString(),signed.toString(),opening.toString(),transfer.toString(),
        target,category,payee,note,labels,payment,currencyUnknown.toString(),rawPayment)){
        if(value==null)append("-1:") else append(value.length).append(':').append(value)
    }
}

internal class RegisterConsent(val preview:RegisterPreview)
internal class RegisterPreview(val book:Ledger,val order:CsvDateOrder,val format:RegisterFormat,
    rows:List<RegisterRow>,problems:List<RegisterProblem>,pairs:Map<Int,Int>){
    val rows=java.util.Collections.unmodifiableList(rows.toList())
    val problems=java.util.Collections.unmodifiableList(problems.toList())
    val pairs=java.util.Collections.unmodifiableMap(pairs.toMap())
    val byAccount=this.rows.groupBy{it.account}
    val names=byAccount.keys.toList()
    val firstDate=rows.minOfOrNull{it.stamp.toLocalDate()}
    val lastDate=rows.maxOfOrNull{it.stamp.toLocalDate()}
    val unknownCurrency=rows.any{it.currencyUnknown}
    val ordinaryCount=rows.count{!it.opening&&!it.transfer}
    val transferCount=pairs.size/2
    val total=rows.fold(0L){sum,r->checkedSum(sum,r.signed)}
    val fingerprint=registerHash("register-v2\n"+format.name+"\n"+rows.map{it.recordKey()}.sorted().joinToString(""))
    // Old books only contain the old hash. No raw source exists to re-key them.
    val legacyFingerprint=registerHash(format.name+"\n"+rows.sortedBy{it.index}.joinToString("\n"){it.toString()})
    // Invalid rows never participate in a fingerprint. A valid subset
    // matching an earlier file does not make the entire file a replay.
    val replay=problems.isEmpty() && (fingerprint in book.catalog.registerFingerprints ||
        legacyFingerprint in book.catalog.registerFingerprints)
    val full=names.size>100 || book.catalog.registerFingerprints.size>=100
    val conflict=names.map(::accountName).let{incoming->
        incoming.map{it.lowercase(Locale.ROOT)}.distinct().size!=incoming.size ||
            book.accounts.any{a->incoming.any{it.equals(a.name,true)}}
    }
    val ready=rows.isNotEmpty() && problems.isEmpty() && !replay && !full && !conflict
    // Construct the index once on the parsing worker, never per keystroke.
    private val review=if(ready)RegisterBreakdown(this) else null
    val breakdown get()=requireNotNull(review)
    fun applies(s:Session)=!s.register.inspecting && s.panel==Panel.RegisterImport && s.ledger===book && s.register.preview===this &&
        s.register.format==format && s.registerDateOrder==order && s.register.result==null
    fun accountName(source:String)=format.title+" · "+source
}
internal data class RegisterResult(val accounts:Int,val transactions:Int,val transfers:Int,val total:Long)
internal class RegisterUndo(val before:Ledger,val after:Ledger)
internal data class RegisterWizard(val format:RegisterFormat=RegisterFormat.Ynab,val preview:RegisterPreview?=null,
    val issue:CsvIssue?=null,val result:RegisterResult?=null,val undo:RegisterUndo?=null,val inspecting:Boolean=false,
    val alternate:RegisterPreview?=null,val example:RegisterDateExample?=null)
internal data class RegisterDateExample(val index:Int,val input:String,val dayFirst:LocalDate?,val monthFirst:LocalDate?)
private fun registerHash(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it)}
// Compile once per process, not once per amount in a 2,000-row file.
private val decimalIdr=Regex("[0-9]{1,12}(\\.0{1,8})?")
private val groupedEnglish=Regex("[0-9]{1,3}(,[0-9]{3}){1,3}\\.0{1,8}")
private val groupedIndonesian=Regex("[0-9]{1,3}(\\.[0-9]{3}){1,3},0{1,8}")
private val ambiguousIdr=Regex("[0-9]{1,3}[.,]000")
private val isoDay=Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val shortDay=Regex("[0-9]{1,2}[/.-][0-9]{1,2}[/.-][0-9]{4}")
private val currencySuffix=Regex("\\(([A-Za-z]{3})\\)\\s*$")
private val transferLabel=Regex("(?i)Transfer\\s*:[\\s\\S]*")
private val walletDay=DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)

private fun amountDigits(value:String)=when{
    value.startsWith("IDR")->value.removePrefix("IDR")
    else->value.removePrefix("Rp")
}.trim()
private fun ambiguousAmount(raw:String)=ambiguousIdr.matches(raw) && raw.any{it in '1'..'9'}
private fun registerAmount(input:String):Long?{
    if(input.isEmpty())return 0L
    val raw=amountDigits(input)
    // "12.000" can mean 12 or 12000. Never silently choose either.
    val plain=when{
        raw.isEmpty() || ambiguousAmount(raw)->return null
        raw.matches(decimalIdr)->raw
        raw.matches(groupedEnglish)->raw.replace(",","")
        raw.matches(groupedIndonesian)->raw.replace(".","").replace(',','.')
        else->return null
    }
    return runCatching{BigDecimal(plain).longValueExact()}.getOrNull()?.takeIf{it in 0..ACCOUNT_INPUT_LIMIT}
}
private fun registerDate(value:String,format:RegisterFormat,order:CsvDateOrder):LocalDateTime?{
    val v=value.trim()
    if(v.matches(isoDay))return runCatching{LocalDate.parse(v).atTime(12,0)}.getOrNull()
    if(format==RegisterFormat.Wallet){
        val iso=runCatching{OffsetDateTime.parse(v).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime()}.getOrNull()
        if(iso!=null)return iso
        return runCatching{LocalDateTime.parse(v,walletDay)}.getOrNull()
    }
    if(!v.matches(shortDay))return null
    if(v.filter{it in "/.-"}.toSet().size!=1)return null
    val p=v.split('/','.','-').map{it.toInt()}
    return runCatching{(if(order==CsvDateOrder.DayFirst)LocalDate.of(p[2],p[1],p[0])else LocalDate.of(p[2],p[0],p[1])).atTime(12,0)}.getOrNull()
}
private fun registerTable(text:String,format:RegisterFormat):CsvTable=if(format==RegisterFormat.Wallet)parseCsv(text,';') else parseCsv(text).also {
        require(it.delimiter==',' || it.delimiter=='\t')
    }
internal fun Ledger.previewRegister(text:String,format:RegisterFormat,order:CsvDateOrder):RegisterPreview =
    previewRegister(registerTable(text,format),format,order)

// Compute both interpretations on the parsing worker only when they differ.
// Neither a URI nor the original CSV table survives the review. Each option
// rechecks dates, opening order, transfer pairs, conflicts and duplicates.
internal fun Ledger.reviewRegister(text:String,format:RegisterFormat,order:CsvDateOrder):RegisterWizard {
    val table=registerTable(text,format)
    val active=previewRegister(table,format,order)
    val single=RegisterWizard(format,active)
    if(format!=RegisterFormat.Ynab || active.replay)return single
    val date=table.headers.indexOfFirst{it.equals("Date",true)}
    for((i,row) in table.rows.withIndex()){
        if(row.size!=table.headers.size)continue
        val input=row[date].trim()
        if(!input.matches(shortDay))continue
        val d=registerDate(input,format,CsvDateOrder.DayFirst)?.toLocalDate()
        val m=registerDate(input,format,CsvDateOrder.MonthFirst)?.toLocalDate()
        if(d==m)continue
        val other=if(order==CsvDateOrder.DayFirst)CsvDateOrder.MonthFirst else CsvDateOrder.DayFirst
        val alternative=previewRegister(table,format,other)
        // Do not offer a switch that introduces invalid rows, except for a
        // way back from a blocked input that the user explicitly corrected.
        if(!alternative.ready && !alternative.replay && alternative.problems.size>=active.problems.size)return single
        return single.copy(alternate=alternative,example=RegisterDateExample(i+1,input,d,m))
    }
    return single
}

private fun Ledger.previewRegister(t:CsvTable,format:RegisterFormat,order:CsvDateOrder):RegisterPreview {
    val cols=t.headers.withIndex().associate{it.value.lowercase(Locale.ROOT) to it.index}
    val required=if(format==RegisterFormat.Ynab)setOf("account","date","payee","outflow","inflow")else setOf("account","date","type","amount","currency","category")
    require(cols.keys.containsAll(required))
    val problems=mutableListOf<RegisterProblem>();val rows=mutableListOf<RegisterRow>()
    val earliest=months.last().month.atDay(1)
    for((i,raw) in t.rows.withIndex()){
        val index=i+1
        fun problem(issue:RegisterIssue){problems.add(RegisterProblem(index,issue))}
        if(raw.size!=t.headers.size){problem(RegisterIssue.Width);continue}
        fun cell(key:String)=cols[key]?.let{raw[it].trim()}.orEmpty()
        val account=cell("account")
        if(account.isBlank()||account.length+format.title.length+3>120){problem(RegisterIssue.Account);continue}
        val cur=if(format==RegisterFormat.Wallet)cell("currency").uppercase(Locale.ROOT)else currencySuffix.find(account)?.groupValues?.get(1)?.uppercase(Locale.ROOT).orEmpty()
        if((cur.isBlank()&&format==RegisterFormat.Wallet)||(cur.isNotEmpty()&&cur!="IDR")){problem(RegisterIssue.Currency);continue}
        val stamp=registerDate(cell("date"),format,order)
        if(stamp==null||stamp.toLocalDate() !in earliest..asOf||(stamp.toLocalDate()==asOf&&stamp.toLocalTime()>asOfTime)){problem(RegisterIssue.Date);continue}
        val payee=cell("payee")
        if(format==RegisterFormat.Ynab && payee.matches(transferLabel) &&
            (!payee.startsWith("Transfer : ",true) || payee.substringAfter(" : ").isBlank())){
            problem(RegisterIssue.Transfer);continue
        }
        val cat=if(format==RegisterFormat.Ynab)cell("category group/category").ifBlank{listOf(cell("category group"),cell("category")).filter{it.isNotBlank()}.joinToString(": ")} else cell("category")
        val opening=format==RegisterFormat.Ynab&&payee.equals("Starting Balance",true)
        val transfer=if(format==RegisterFormat.Ynab)payee.startsWith("Transfer : ",true)else cat.equals("Transfer, withdraw",true)
        val target=if(format==RegisterFormat.Ynab&&transfer)payee.substringAfter(" : ").trim()else null
        fun amountIssue(vararg cells:String)=if(cells.any{ambiguousAmount(amountDigits(it))})
            RegisterIssue.AmbiguousAmount else RegisterIssue.Amount
        val signed=if(format==RegisterFormat.Ynab){
            val out=registerAmount(cell("outflow"));val incoming=registerAmount(cell("inflow"))
            if(out==null||incoming==null||(out>0&&incoming>0)){problem(amountIssue(cell("outflow"),cell("inflow")));continue}
            incoming-out
        }else{
            val amount=registerAmount(cell("amount"))
            if(amount==null){problem(amountIssue(cell("amount")));continue}
            when(cell("type").lowercase(Locale.ROOT)){
                "income"->amount
                "expense"->-amount
                else->{problem(RegisterIssue.Direction);continue}
            }
        }
        if(!opening&&signed==0L){problem(RegisterIssue.Amount);continue}
        val note=if(format==RegisterFormat.Ynab)cell("memo") else cell("note").ifBlank{cell("notes")}
        val labels=if(format==RegisterFormat.Ynab)cell("flag")else cell("labels")
        val rawPayment=cell("payment_type")
        val metadata=listOf(note,payee,cat,labels,rawPayment).joinToString(" ")
        if(metadata.length>850){problem(RegisterIssue.Metadata);continue}
        rows.add(RegisterRow(index,account,stamp,signed,opening,transfer,target,cat,payee,note,labels,
            if(rawPayment.equals("Cash",true))"cash" else "bankTransfer",cur.isEmpty(),rawPayment))
    }
    // Keep row-level feedback even if every data row was rejected.
    require(rows.isNotEmpty() || problems.isNotEmpty())
    // An opening row is unique per account and cannot post after earlier entries.
    rows.groupBy{it.account}.values.forEach{group->
        val openings=group.filter{it.opening}
        if(openings.size>1||openings.any{o->group.any{!it.opening&&it.stamp.toLocalDate()<o.stamp.toLocalDate()}})
            openings.forEach{problems.add(RegisterProblem(it.index,RegisterIssue.Opening))}
    }
    val pairs=mutableMapOf<Int,Int>()
    val transfers=rows.filter{it.transfer}
    // Look up only opposite postings. Wallet has no explicit destination,
    // so stop at a second distinct eligible account instead of building
    // every possible pair. Confirm uniqueness in both directions.
    val indexed=transfers.groupBy{it.stamp to it.signed}.mapValues{(_,group)->
        group.groupBy{it.account to it.target}
    }
    fun opposite(r:RegisterRow):RegisterRow? {
        val accounts=indexed[r.stamp to -r.signed]?:return null
        if(format==RegisterFormat.Ynab){
            val target=r.target?:return null
            if(target==r.account)return null
            return accounts[target to r.account]?.singleOrNull()
        }
        return accounts.asSequence().filter{it.key.first!=r.account}.singleOrNull()?.value?.singleOrNull()
    }
    for(r in transfers){
        val q=opposite(r)
        if(q==null || opposite(q)?.index!=r.index)problems.add(RegisterProblem(r.index,RegisterIssue.Transfer))
        else pairs[r.index]=q.index
    }
    return RegisterPreview(this,order,format,rows,problems.distinct(),pairs)
}
internal fun Ledger.importRegister(preview:RegisterPreview,confirmUnknown:Boolean,batchId:String):Pair<Ledger,RegisterResult>{
    require(preview.book===this && preview.ready && (!preview.unknownCurrency||confirmUnknown))
    require(preview.names.size<=100&&catalog.registerFingerprints.size<100&&preview.fingerprint !in catalog.registerFingerprints)
    require(preview.rows.size<=2000&&preview.rows.map{it.index}.distinct().size==preview.rows.size)
    val byIndex=preview.rows.associateBy{it.index}
    require(preview.rows.all{r->r.account.isNotBlank()&&r.stamp.toLocalDate() in months.last().month.atDay(1)..asOf&&
        (r.stamp.toLocalDate()!=asOf||r.stamp.toLocalTime()<=asOfTime)&&r.signed in -ACCOUNT_INPUT_LIMIT..ACCOUNT_INPUT_LIMIT&&
        (r.opening||r.signed!=0L)&&(!r.transfer||!r.opening)})
    require(preview.pairs.keys==preview.rows.filter{it.transfer}.map{it.index}.toSet()&&preview.pairs.all{(a,b)->
        val left=byIndex[a];val right=byIndex[b]
        left!=null&&right!=null&&a!=b&&preview.pairs[b]==a&&left.signed== -right.signed&&left.account!=right.account&&left.stamp==right.stamp &&
            (preview.format==RegisterFormat.Wallet || (left.target==right.account && right.target==left.account))
    })
    require(batchId.matches(Regex("[A-Za-z0-9-]{1,100}")))
    val names=preview.names.associateWith{preview.accountName(it)}
    require(names.values.map{it.lowercase(Locale.ROOT)}.distinct().size==names.size)
    require(accounts.none{a->names.values.any{it.equals(a.name,true)}})
    val groups=preview.rows.groupBy{it.account}
    val newAccounts=preview.names.mapIndexed{i,name->
        val rows=groups.getValue(name)
        val opening=rows.singleOrNull{it.opening}
        val day=opening?.stamp?.toLocalDate()?:rows.minOf{it.stamp.toLocalDate()}
        Account("register-"+batchId+"-"+i,names.getValue(name),"#6687BD",name.take(2).uppercase(Locale.ROOT),opening?.signed?:0L,day)
    }
    require(newAccounts.none{a->accounts.any{it.id==a.id}})
    val byName=preview.names.zip(newAccounts).toMap()
    val transferCategory=categories.single{it.icon=="arrow-swap-20-filled"}
    val existingIds=(entries+planned+deleted.flatMap{it.entries}).map{it.id}.toSet()
    // Build lookup tables once. If two categories or payees claim the
    // same label, preserve the existing single-match-only fallback.
    val categoryIndex=java.util.TreeMap<String,MutableSet<Category>>(String.CASE_INSENSITIVE_ORDER)
    for(category in categories.filterNot{it.protected}){
        for(label in listOf(category.name,categoryPath(category.id)))
            categoryIndex.getOrPut(label){mutableSetOf()}.add(category)
    }
    val payeeIndex=mutableMapOf<String,MutableSet<Payee>>()
    for(payee in catalog.payees)for(alias in payee.aliases+payee.name){
        val label=normalizePayeeName(alias)
        if(label.isNotBlank() && label !in catalog.payeeDetection.ignored)
            payeeIndex.getOrPut(label){mutableSetOf()}.add(payee)
    }
    val entriesNew=preview.rows.filterNot{it.opening}.map{r->
        val id="register-"+batchId+"-row-"+r.index
        require(id !in existingIds)
        val matchingCategory=categoryIndex[r.category]?.singleOrNull()
        val matchingPayee=payeeIndex[normalizePayeeName(r.payee)]?.singleOrNull()
        val note=listOf(r.note,r.payee.takeIf{it.isNotBlank()}?.let{"Payee: "+it},r.category.takeIf{it.isNotBlank()}?.let{"Kategori: "+it},r.labels.takeIf{it.isNotBlank()}?.let{"Label: "+it},r.rawPayment.takeIf{it.isNotBlank()}?.let{"Pembayaran: "+it}).filterNotNull().filter{it.isNotBlank()}.joinToString(" · ")
        require(note.length<=1000)
        val pair=preview.pairs[r.index]
        require(r.transfer==(pair!=null))
        Entry(id,r.stamp.toLocalDate(),byName.getValue(r.account),if(r.transfer)transferCategory else matchingCategory?:defaultCategory,
            note,r.signed,r.payment,pair?.let{"register-"+batchId+"-transfer-"+minOf(r.index,it)},
            payeeId=if(r.transfer)null else matchingPayee?.id,time=r.stamp.toLocalTime(),importedForAutomation=false)
    }
    val info=newAccounts.associate{it.id to AccountInfo(ManualAccountKind.General.key,0,"bankTransfer")}
    val next=copy(accounts=accounts+newAccounts,entries=(entries+entriesNew).sortedByDescending{it.date},
        catalog=catalog.copy(accounts=catalog.accounts+info,registerFingerprints=catalog.registerFingerprints+preview.fingerprint)).reconcileTrackers()
    require(accounts.all{next.balances[it]==balances[it]})
    val expected=preview.rows.fold(0L){sum,r->checkedSum(sum,r.signed)}
    val calculated=newAccounts.fold(0L){sum,a->checkedSum(sum,next.balances.getValue(a))}
    require(calculated==expected && expected==preview.total)
    return next to RegisterResult(newAccounts.size,preview.ordinaryCount,preview.transferCount,calculated)
}
