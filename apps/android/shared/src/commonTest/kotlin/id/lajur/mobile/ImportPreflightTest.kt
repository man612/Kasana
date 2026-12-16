package id.lajur.mobile

import kotlin.test.*

class ImportPreflightTest{
    private fun statement(name:String,header:ByteArray,size:Long=header.size.toLong())=checkImportFile(ImportSource.Statement,name,size,header)
    @Test fun pdfAndImageChecksDoNotTrustExtension(){
        val pdf="prefix%PDF-1.7".encodeToByteArray()
        assertEquals(PreflightKind.Pdf,assertIs<PreflightResult.Accepted>(statement("sample.PDF",pdf)).file.kind)
        assertEquals(PreflightIssue.Header,assertIs<PreflightResult.Rejected>(statement("sample.pdf","MZ".encodeToByteArray())).issue)
        assertEquals(PreflightKind.SignedPdfContainer,assertIs<PreflightResult.Accepted>(statement("signed.pdf",byteArrayOf(0x30,1,2))).file.kind)
        val png=byteArrayOf(0x89.toByte(),0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a)
        assertIs<PreflightResult.Accepted>(statement("sample.png",png))
        assertIs<PreflightResult.Rejected>(statement("sample.jpg",png))
        assertIs<PreflightResult.Accepted>(statement("sample.webp","RIFF1234WEBP".encodeToByteArray()))
    }
    @Test fun plainTextSizeAndNameAreBounded(){
        assertIs<PreflightResult.Accepted>(statement("sample.csv","Tanggal,Catatan\n2026-12-01,Kopi".encodeToByteArray()))
        assertEquals(PreflightIssue.Header,assertIs<PreflightResult.Rejected>(statement("sample.txt",byteArrayOf(0,1,2))).issue)
        assertEquals(PreflightIssue.Size,assertIs<PreflightResult.Rejected>(statement("sample.txt",byteArrayOf(65),STATEMENT_MAX_BYTES+1)).issue)
        assertEquals(PreflightIssue.Empty,assertIs<PreflightResult.Rejected>(statement("sample.txt",byteArrayOf())).issue)
        assertEquals(PreflightIssue.Extension,assertIs<PreflightResult.Rejected>(statement("../sample.txt",byteArrayOf(65))).issue)
    }
    @Test fun moneyOnlyChecksMetadataAndLeaseFailsClosed(){
        assertEquals(PreflightKind.Money,assertIs<PreflightResult.Accepted>(
            checkImportFile(ImportSource.Money,"sample.mny",20,byteArrayOf(1,2))).file.kind)
        assertEquals(PreflightIssue.Size,assertIs<PreflightResult.Rejected>(
            checkImportFile(ImportSource.Money,"sample.mny",MONEY_MAX_BYTES+1,byteArrayOf(1))).issue)
        assertIs<PreflightResult.Rejected>(checkImportFile(ImportSource.Money,"sample.csv",2,byteArrayOf(1,2)))
        val lease=MoneyUploadLease("server-test",1000,4000)
        assertTrue(lease.validAt(999))
        assertFalse(lease.validAt(1000))
        assertNull(lease.refreshed(1000,2000))
        assertNull(lease.refreshed(500,4001))
        assertEquals(2000L,lease.refreshed(500,2000)!!.expiresAt)
    }
}
