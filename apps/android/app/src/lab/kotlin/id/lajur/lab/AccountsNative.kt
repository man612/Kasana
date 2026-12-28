package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.time.LocalDate
import java.time.LocalTime
import java.text.Collator
import java.util.Locale

// Manual IDR subset only. Dedicated loan/vehicle sidecars are never created here.
internal enum class ManualAccountKind(val key: String, val id: String, val en: String) {
    Cash("cash", "Tunai", "Cash"),
    DigitalWallet("digital-wallet", "Dompet digital", "Digital wallet"),
    Current("current-account", "Rekening bank", "Current account"),
    Saving("saving", "Tabungan", "Savings"),
    CreditCard("credit-card", "Kartu kredit", "Credit card"),
    General("general", "Umum", "General"),
    Investment("investment", "Investasi", "Investment"),
    Crypto("crypto", "Kripto", "Crypto"),
    Bonus("bonus", "Bonus", "Bonus"),
    Insurance("insurance", "Asuransi", "Insurance"),
    Overdraft("overdraft", "Cerukan", "Overdraft")
}
internal fun Style.accountKind(key: String?) = if(key=="loan")invoke("Pinjaman","Loan") else if(key=="vehicle")invoke("Kendaraan","Vehicle") else ManualAccountKind.entries.firstOrNull { it.key == key }
    ?.let { invoke(it.id, it.en) } ?: invoke("Akun", "Account")

internal enum class AccountSort { Auto, Name, Balance }
internal class NaturalNameOrder : Comparator<String> {
    // Web name order is case-insensitive and natural (Akun 2 before Akun 10).
    private val collator = Collator.getInstance(Locale.forLanguageTag("id-ID")).apply { strength = Collator.PRIMARY }
    private val parts = Regex("[0-9]+|[^0-9]+")
    override fun compare(a: String, b: String): Int {
        val x = parts.findAll(a).map { it.value }.toList()
        val y = parts.findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(x.size,y.size)) {
            val aa=x[i]; val bb=y[i]
            val cmp=if(aa.all(Char::isDigit)&&bb.all(Char::isDigit))
                aa.toBigInteger().compareTo(bb.toBigInteger()) else collator.compare(aa,bb)
            if(cmp!=0) return cmp
        }
        return x.size.compareTo(y.size)
    }
}

internal fun Ledger.sortedAccounts(order: AccountSort,archived:Boolean=false): List<Account> =
    if (!archived && order != AccountSort.Balance) activeAccountsByName
    else orderAccounts(order, archived)

internal fun Ledger.orderAccounts(order: AccountSort, archived: Boolean): List<Account> {
    val matching = accounts.filter { isArchived(it.id) == archived && loan(it.id) == null && vehicle(it.id) == null }
    if (matching.size < 2) return matching
    val byName=NaturalNameOrder()
    return matching.sortedWith { a,b ->
        val primary = if(order==AccountSort.Balance) balances.getValue(b).compareTo(balances.getValue(a)) else 0
        if(primary!=0) primary else byName.compare(a.name,b.name).takeIf { it!=0 } ?: a.id.compareTo(b.id)
    }
}

internal sealed interface AccountChange {
    val id: String
    data class Create(override val id: String, val name: String, val color: String, val initials: String,
        val kind: ManualAccountKind, val payment: String?, val opening: Long, val creditLimit: Long, val logoKey: String? = null, val cardStyle: String? = null): AccountChange
    data class Edit(override val id: String, val name: String, val color: String, val initials: String,
        val payment: String?, val logoKey: String? = null, val cardStyle: String? = null,
        val kind: ManualAccountKind? = null, val creditLimit: Long? = null): AccountChange
    data class Adjust(override val id: String, val transactionId: String, val target: Long,
        val date: LocalDate, val time: LocalTime, val note: String): AccountChange
}
internal const val ACCOUNT_INPUT_LIMIT = 999_999_999_999L
internal fun parseAccountAmount(value: String): Long? =
    if(value.matches(Regex("-?[0-9]{1,12}"))) value.toLongOrNull() else null

private val adjustmentCategory = Category("lab-balance-adjustment", "Penyesuaian saldo", "#888888", "arrow-swap-balance-adjustment")
internal fun Ledger.changeAccount(change: AccountChange): Ledger {
    fun validMeta(name: String, color: String, initials: String, payment: String?) {
        require(name.trim().isNotEmpty() && name.trim().length <= 120)
        require(color.matches(Regex("#[0-9A-Fa-f]{6}")) && initials.trim().length<=8)
        require(payment==null || payment in payments)
    }
    return when(change) {
        is AccountChange.Create -> {
            validMeta(change.name,change.color,change.initials,change.payment)
            require(validAccountMark(change.logoKey) && validCardStyle(change.cardStyle))
            require(accounts.none { it.id==change.id } && change.id.isNotBlank())
            require(change.opening in -ACCOUNT_INPUT_LIMIT..ACCOUNT_INPUT_LIMIT && change.creditLimit in 0..ACCOUNT_INPUT_LIMIT)
            val account=Account(change.id,change.name.trim(),change.color,change.initials.trim().ifEmpty { change.name.trim().take(2).uppercase() },change.opening,asOf,change.logoKey,change.cardStyle)
            copy(accounts=accounts+account,catalog=catalog.copy(accounts=catalog.accounts+
                (account.id to AccountInfo(change.kind.key,change.creditLimit,change.payment))))
        }
        is AccountChange.Edit -> {
            validMeta(change.name,change.color,change.initials,change.payment)
            require(validAccountMark(change.logoKey) && validCardStyle(change.cardStyle))
            val old=manualAccounts().single { it.id==change.id }
            val info=catalog.accounts.getValue(old.id)
            val limit=change.creditLimit ?: info.creditLimit
            require(limit in 0..ACCOUNT_INPUT_LIMIT)
            val revised=old.copy(name=change.name.trim(), color=change.color, logoKey=change.logoKey, cardStyle=change.cardStyle,
                initials=change.initials.trim().ifEmpty { change.name.trim().take(2).uppercase() })
            fun remap(row: Entry)=if(row.account.id==old.id) row.copy(account=revised) else row
            copy(accounts=accounts.map { if(it.id==old.id) revised else it },
                entries=entries.map(::remap),planned=planned.map(::remap),
                deleted=deleted.map { batch -> batch.copy(entries=batch.entries.map(::remap)) },
                catalog=catalog.copy(accounts=catalog.accounts+(old.id to info.copy(defaultPayment=change.payment,kind=change.kind?.key ?: info.kind,creditLimit=limit))))
        }
        is AccountChange.Adjust -> {
            val account=accounts.single { it.id==change.id }
            // Web system-account adjustment is target minus *current* balance,
            // even when its effective date is backdated. Never rewrite opening.
            require(catalog.accounts[account.id]?.kind in ManualAccountKind.entries.map { it.key })
            require(change.target in -ACCOUNT_INPUT_LIMIT..ACCOUNT_INPUT_LIMIT && change.note.length<=1000)
            val start=maxOf(months.last().month.atDay(1),account.openingDate ?: months.last().month.atDay(1))
            require(change.date in start..asOf && (change.date!=asOf || change.time<=asOfTime))
            require(change.transactionId.isNotBlank() && (entries+planned+deleted.flatMap { it.entries }).none { it.id==change.transactionId })
            val delta=checkedSum(change.target,-balances.getValue(account))
            if(delta==0L) return this
            require(delta in -ACCOUNT_INPUT_LIMIT..ACCOUNT_INPUT_LIMIT)
            val row=Entry(change.transactionId,change.date,account,adjustmentCategory,
                change.note.trim().ifEmpty { "Penyesuaian saldo" },delta,"bankTransfer",null,
                time=change.time,balanceAdjustment=true)
            copy(categories=if(adjustmentCategory in categories) categories else categories+adjustmentCategory,
                entries=(listOf(row)+entries).sortedByDescending { it.date })
        }
    }
}
