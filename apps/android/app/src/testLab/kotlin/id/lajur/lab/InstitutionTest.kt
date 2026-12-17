package id.lajur.lab

import java.io.File
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test

class InstitutionTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }

    @Test fun allMarksAreDistinctAndAliasesResolveWithoutGuessingSubstrings() {
        val all = Institution.entries
        assertEquals(34, all.map { it.key }.distinct().size)
        assertEquals(all.size, all.map { it.art }.distinct().size)
        assertEquals(5, all.count { it.wallet })
        all.forEach { brand ->
            brand.aliases.forEach { assertEquals(it, brand.key, detectAccountMark(it)) }
        }
        assertEquals("bca", detectAccountMark("  BcA · Gaji"))
        assertEquals("mandiri", detectAccountMark("Mandiri - Operasional"))
        assertEquals("jago", detectAccountMark("Jago · Dana darurat"))
        assertEquals("bca-digital", detectAccountMark("blu by BCA Digital"))
        assertEquals("bpd-diy", detectAccountMark("BPD   DIY"))
        assertEquals("gopay", detectAccountMark("Go Pay • Harian"))
        assertEquals(CASH_MARK, detectAccountMark("Dompet tunai"))
        listOf("Dana darurat","Bank Mandiri Taspen","OVOide","BCA · BRI","Kirim ke BCA","").forEach {
            assertNull(it, detectAccountMark(it))
        }
    }

    @Test fun pinnedLogoSurvivesEncryptedReopenAndNeverChangesPostings() {
        val a = ledger.manualAccounts().first { account -> ledger.entries.any { it.account.id == account.id } }
        fun edit(key: String?) = AccountChange.Edit(a.id,"Cadangan",a.color,a.initials,null,key)
        assertThrows(IllegalArgumentException::class.java) { ledger.changeAccount(edit("unknown")) }
        assertThrows(IllegalArgumentException::class.java) { ledger.changeAccount(edit("gopay").copy(cardStyle="unknown")) }
        val after = ledger.changeAccount(edit("gopay").copy(cardStyle="silk"))
        val secret = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val state = Session(ledger = after).committedBook()!!
        val restored = BookCodec.open(BookCodec.seal(state, secret),secret).session().ledger!!
        val revised = restored.accounts.single { it.id == a.id }
        assertEquals(Institution.Gopay, revised.institution())
        assertEquals("silk",revised.cardStyle)
        assertEquals("GoPay · Rp0", revised.withProvider("Rp0"))
        assertEquals("Rp0", revised.copy(name="GoPay - Pribadi").withProvider("Rp0"))
        assertEquals("DANA", revised.copy(logoKey="dana", name="Dana darurat").providerCaption())
        assertTrue(revised.matchesAccount("go pay"))
        assertTrue(revised.matchesAccount("dompet digital"))
        assertEquals(ledger.balances.mapKeys { it.key.id },restored.balances.mapKeys { it.key.id })
        assertEquals(ledger.entries.map { it.id to it.signed },restored.entries.map { it.id to it.signed })
        assertTrue(restored.entries.filter { it.account.id == a.id }.all { it.account == revised })
        assertNull(restored.changeAccount(edit(null)).accounts.single { it.id == a.id }.markKey())
    }
}
