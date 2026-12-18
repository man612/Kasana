package id.lajur.lab

import java.math.BigDecimal
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal enum class OfxProblem { Correction, Currency, Structure }
internal class UnsupportedOfx(val reason:OfxProblem):IllegalArgumentException()

// Bounded single-account bank/credit-card statement reader. No XML entity expansion,
// external fetch, embedded script, securities transactions, foreign FX or fractional IDR.
internal fun parseOfx(text:String):CsvTable {
    require(text.length<=2*1024*1024)
    val src=text.removePrefix("\uFEFF")
    require(src.none{it.isISOControl()&&it !in listOf('\r','\n','\t')})
    require(!src.contains("<!")) // No declarations, external entities, CDATA or comments.
    // A correction changes an earlier transaction. Never reinterpret it
    // as another expense. Overrides of statement currency are out of scope.
    if(Regex("""(?i)<(?:CORRECTFITID|CORRECTACTION)\b""").containsMatchIn(src))
        throw UnsupportedOfx(OfxProblem.Correction)
    if(Regex("""(?i)<(?:CURRENCY|ORIGCURRENCY|CURSYM|CURRATE)\b""").containsMatchIn(src))
        throw UnsupportedOfx(OfxProblem.Currency)
    fun countTag(name:String):Int {
        val starts=Regex("(?i)<"+name+">").findAll(src).count()
        val ends=Regex("(?i)</"+name+">").findAll(src).count()
        if(starts!=ends)throw UnsupportedOfx(OfxProblem.Structure)
        return starts
    }
    if(countTag("OFX")!=1 || countTag("STMTRS")+countTag("CCSTMTRS")!=1 || countTag("BANKTRANLIST")!=1)
        throw UnsupportedOfx(OfxProblem.Structure)
    val recordCount=countTag("STMTTRN")
    if(recordCount !in 1..2000)throw UnsupportedOfx(OfxProblem.Structure)
    val root=Regex("(?is)<OFX>\\s*(.*?)</OFX>").findAll(src).toList()
    require(root.size==1&&src.substring(root.single().range.last+1).isBlank())
    val prefix=src.substring(0,root.single().range.first).trim()
    val xmlPrefix=Regex("""(?is)(?:<\?xml\s+[^<>?]{1,512}\?>\s*)?(?:<\?OFX\s+[^<>?]{1,1024}\?>)?""")
    require(prefix.isBlank()||xmlPrefix.matches(prefix)||
        prefix.lines().filter{it.isNotBlank()}.all{it.matches(Regex("[A-Z0-9]+:[^<>]*"))})
    val body=root.single().groupValues[1]
    val statements=Regex("(?is)<(STMTRS|CCSTMTRS)>(.*?)</\\1>").findAll(body).toList()
    require(statements.size==1&&!body.contains(Regex("(?i)<INVSTMTRS>")))
    val statement=statements.single().groupValues[2]
    fun field(block:String,key:String):String?{
        val hits=Regex("(?is)<"+key+">([^<]*)").findAll(block).toList()
        require(hits.size<=1)
        return hits.singleOrNull()?.groupValues?.get(1)?.trim()
    }
    if(field(statement,"CURDEF")?.uppercase()!="IDR")throw UnsupportedOfx(OfxProblem.Currency)
    val account=field(statement,"ACCTID")?.takeIf{it.isNotBlank()&&it.length<=200}?:error("Account missing")
    val bank=field(statement,"BANKID").orEmpty()
    val accountType=field(statement,"ACCTTYPE").orEmpty()
    require(bank.length<=200&&accountType.length<=64)
    val list=Regex("(?is)<BANKTRANLIST>(.*?)</BANKTRANLIST>").findAll(statement).toList()
    require(list.size==1)
    val chunk=list.single().groupValues[1]
    val records=Regex("(?is)<STMTTRN>(.*?)</STMTTRN>").findAll(chunk).toList()
    if(records.size!=recordCount)throw UnsupportedOfx(OfxProblem.Structure)
    fun safeText(value:String)=value.replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"")
        .replace("&apos;","'").replace("&amp;","&")
    fun identity(fit:String):String{
        val bytes=listOf(bank,account,accountType,fit).joinToString("\u0000").toByteArray(Charsets.UTF_8)
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
    }
    val refs=mutableListOf<String>()
    val rows=records.map{record->
        val raw=record.groupValues[1]
        val fit=field(raw,"FITID")?.takeIf{it.isNotBlank()&&it.length<=200}?:error("FITID missing")
        refs+=identity(fit)
        val date=field(raw,"DTPOSTED").orEmpty()
        // The statement's own transaction day is used; offset/time-of-day isn't imported.
        require(date.matches(Regex("[0-9]{8}(?:[0-9]{6}(?:\\.[0-9]{1,6})?(?:\\[[^\\[\\]<>]{1,30}\\])?)?")))
        if(date.length>8)java.time.LocalTime.of(date.substring(8,10).toInt(),
            date.substring(10,12).toInt(),date.substring(12,14).toInt())
        val parsedDate=LocalDate.parse(date.take(8),DateTimeFormatter.BASIC_ISO_DATE)
        val amount=field(raw,"TRNAMT").orEmpty()
        require(amount.matches(Regex("[+-]?[0-9]{1,12}(?:\\.[0-9]{1,6})?")))
        val value=BigDecimal(amount).longValueExact()
        require(value!=0L&&value in -ACCOUNT_INPUT_LIMIT..ACCOUNT_INPUT_LIMIT)
        val note=listOfNotNull(field(raw,"NAME"),field(raw,"MEMO")).filter{it.isNotBlank()}.distinct().joinToString(" · ").let(::safeText)
        require(note.length<=1000)
        listOf(parsedDate.toString(),value.toString(),note)
    }
    return CsvTable(listOf("date","amount","note"),rows,',',ImportFormat.Ofx,refs)
}
