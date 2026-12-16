package id.lajur.mobile

const val STATEMENT_MAX_BYTES=10L*1024*1024
const val MONEY_MAX_BYTES=50L*1024*1024
const val PREFLIGHT_HEADER_BYTES=1024
const val STATEMENT_LAB_MAX_FILES=8

enum class ImportSource { Statement, Money }
enum class PreflightKind { Pdf, SignedPdfContainer, Csv, Text, Jpeg, Png, Webp, Money }
enum class PreflightIssue { Extension, Empty, Size, Header, Unreadable, Limit }
data class PreflightFile(val name:String,val bytes:Long,val kind:PreflightKind)
sealed interface PreflightResult {
    data class Accepted(val file:PreflightFile):PreflightResult
    data class Rejected(val issue:PreflightIssue):PreflightResult
}
fun ImportSource.maxBytes()=if(this==ImportSource.Money)MONEY_MAX_BYTES else STATEMENT_MAX_BYTES

// Header checks are an initial triage, not document decoding or proof of safety.
// In particular, an encrypted Money database needs the real server parser.
fun checkImportFile(source:ImportSource,name:String,bytes:Long,header:ByteArray):PreflightResult{
    fun reject(issue:PreflightIssue)=PreflightResult.Rejected(issue)
    if(name.isBlank()||name.length>255||name.any{it.isISOControl()||it=='/'||it=='\\'})return reject(PreflightIssue.Extension)
    val ext=name.substringAfterLast('.', "").lowercase()
    val kindByExtension=when(ext){
        "pdf"->PreflightKind.Pdf
        "csv"->PreflightKind.Csv
        "txt"->PreflightKind.Text
        "jpg","jpeg"->PreflightKind.Jpeg
        "png"->PreflightKind.Png
        "webp"->PreflightKind.Webp
        "mny"->PreflightKind.Money
        else->return reject(PreflightIssue.Extension)
    }
    if((source==ImportSource.Money)!=(kindByExtension==PreflightKind.Money))return reject(PreflightIssue.Extension)
    if(bytes<=0||header.isEmpty())return reject(PreflightIssue.Empty)
    if(bytes>source.maxBytes())return reject(PreflightIssue.Size)
    if(header.size>minOf(bytes,PREFLIGHT_HEADER_BYTES.toLong()))return reject(PreflightIssue.Header)
    fun has(offset:Int,vararg values:Int)=offset>=0&&offset+values.size<=header.size&&
        values.indices.all{(header[offset+it].toInt() and 0xff)==values[it]}
    var kind=kindByExtension
    val valid=when(kindByExtension){
        PreflightKind.Money->true // extension + measured size only
        PreflightKind.Pdf->{
            val pdf=(0..(header.size-4)).any{has(it,0x25,0x50,0x44,0x46)}
            if(!pdf&&has(0,0x30)){kind=PreflightKind.SignedPdfContainer;true}else pdf
        }
        PreflightKind.Jpeg->has(0,0xff,0xd8,0xff)
        PreflightKind.Png->has(0,0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a)
        PreflightKind.Webp->has(0,0x52,0x49,0x46,0x46)&&has(8,0x57,0x45,0x42,0x50)
        PreflightKind.Csv,PreflightKind.Text->{
            val sample=header.take(1000)
            sample.count{val b=it.toInt() and 0xff;b>=32||b in listOf(9,10,13)}*100>sample.size*99
        }
        PreflightKind.SignedPdfContainer->false
    }
    return if(valid)PreflightResult.Accepted(PreflightFile(name,bytes,kind))else reject(PreflightIssue.Header)
}

// The upload lease exists only after a trusted server parse result. No local
// preflight may generate one or enable mapping/execution.
data class MoneyUploadLease(val uploadId:String,val expiresAt:Long,val absoluteExpiry:Long){
    fun validAt(now:Long)=uploadId.isNotBlank()&&expiresAt<=absoluteExpiry&&now<expiresAt
    fun refreshed(at:Long,newExpiry:Long):MoneyUploadLease?=
        if(validAt(at)&&newExpiry>=expiresAt&&newExpiry<=absoluteExpiry)copy(expiresAt=newExpiry)else null
}
