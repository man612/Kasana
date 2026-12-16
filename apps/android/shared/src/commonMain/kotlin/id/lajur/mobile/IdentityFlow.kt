package id.lajur.mobile

// Platform-independent route/response contract. No password, cookie, token or
// network implementation is retained here. Server authorization is still required.
enum class IdentityPage(val path: String) {
    SignIn("/sign-in"), SignUp("/sign-up"), Verify("/verify-email"),
    Forgot("/forgot-password"), Reset("/reset-password"), Welcome("/welcome"),
    Complete("/dashboard"), NotFound("")
}
enum class IdentityAccess { Guest, VerificationPending, NeedsCurrency, Ready }
enum class IdentityOperation {
    SignIn, SignUp, CheckVerification, ResendVerification, RequestReset, ResetPassword, SetCurrency
}
enum class IdentityIssue { InvalidEmail, InvalidPassword, Mismatch, Unavailable, Rejected, RateLimited, Disabled, InvalidLink, Protocol }
sealed interface IdentityReply {
    data class Session(val hasBaseCurrency: Boolean) : IdentityReply
    data object VerificationRequired : IdentityReply
    data object Dispatched : IdentityReply
    data object ResetDone : IdentityReply
    data object CurrencySaved : IdentityReply
    data class Failure(val issue: IdentityIssue) : IdentityReply
}
data class IdentityFlight(val id: Long, val operation: IdentityOperation, val email: String? = null)

fun validIdentityEmail(value: String): Boolean {
    val v = value.trim()
    return v.length in 3..254 && v.count { it == '@' } == 1 &&
        v.none { it.isWhitespace() || it.isISOControl() } &&
        v.substringBefore('@').isNotEmpty() && v.substringAfter('@').let { host ->
            host.contains('.') && host.split('.').all { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() || c == '-' } }
        }
}
fun identityPasswordIssue(password: String, confirmation: String? = null): IdentityIssue? =
    when {
        password.length !in 8..128 -> IdentityIssue.InvalidPassword
        confirmation != null && password != confirmation -> IdentityIssue.Mismatch
        else -> null
    }

/** Accept only known *internal*, query-free paths. This is not an Android deep-link handler. */
fun identityPage(path: String): IdentityPage = IdentityPage.entries.firstOrNull {
    it != IdentityPage.NotFound && it.path == path
} ?: IdentityPage.NotFound

data class IdentityFlow(
    val page: IdentityPage = IdentityPage.SignIn,
    val access: IdentityAccess = IdentityAccess.Guest,
    val email: String? = null,
    val pending: IdentityFlight? = null,
    val nextId: Long = 1,
    val verificationCooldownUntil: Long = 0,
    val resetCooldownUntil: Long = 0,
    val resetDispatched: Boolean = false,
    val resetAuthorized: Boolean = false,
    val issue: IdentityIssue? = null
) {
    val canComplete: Boolean get() = page == IdentityPage.Complete && access == IdentityAccess.Ready
    fun cooldownSeconds(now: Long): Long = (((if (page == IdentityPage.Verify) verificationCooldownUntil else resetCooldownUntil) - now).coerceIn(0L, 60_000L) + 999) / 1000
    fun clearError() = if (issue == null) this else copy(issue = null)
    fun fail(reason: IdentityIssue) = copy(issue = reason)
    fun navigate(target: IdentityPage): IdentityFlow {
        val destination = when (target) {
            IdentityPage.SignIn, IdentityPage.SignUp -> when (access) {
                IdentityAccess.Ready -> IdentityPage.Complete
                IdentityAccess.NeedsCurrency -> IdentityPage.Welcome
                else -> target
            }
            IdentityPage.Verify -> if (access == IdentityAccess.VerificationPending && email != null) target else IdentityPage.SignUp
            IdentityPage.Welcome, IdentityPage.Complete -> when (access) {
                IdentityAccess.Ready -> IdentityPage.Complete
                IdentityAccess.NeedsCurrency -> IdentityPage.Welcome
                else -> IdentityPage.SignIn
            }
            // An external route/string is never a reset grant. Only the
            // intentionally separate trusted-link entry may open a reset.
            IdentityPage.Reset -> return copy(page = target, pending = null, resetAuthorized = false, issue = IdentityIssue.InvalidLink)
            IdentityPage.Forgot, IdentityPage.NotFound -> target
        }
        return copy(page = destination, pending = null, issue = null, resetAuthorized = false,
            resetDispatched = if (destination == IdentityPage.Forgot) resetDispatched else false)
    }
    // Caller must have validated a *trusted* password-reset link. In the
    // isolated fixture, the caller can only open an explicitly issued sample link.
    // In production the server will still validate the one-time credential on submit.
    fun trustedResetEntry() = copy(page = IdentityPage.Reset, pending = null, resetDispatched = false, resetAuthorized = true, issue = null)
    fun begin(op: IdentityOperation, address: String? = null, now: Long): IdentityFlow {
        if (pending != null) return this
        val allowed = when (op) {
            IdentityOperation.SignIn -> page == IdentityPage.SignIn && access !in listOf(IdentityAccess.Ready, IdentityAccess.NeedsCurrency)
            IdentityOperation.SignUp -> page == IdentityPage.SignUp && access !in listOf(IdentityAccess.Ready, IdentityAccess.NeedsCurrency)
            IdentityOperation.CheckVerification, IdentityOperation.ResendVerification -> page == IdentityPage.Verify && access == IdentityAccess.VerificationPending && email != null
            IdentityOperation.RequestReset -> page == IdentityPage.Forgot
            IdentityOperation.ResetPassword -> page == IdentityPage.Reset && resetAuthorized
            IdentityOperation.SetCurrency -> page == IdentityPage.Welcome && access == IdentityAccess.NeedsCurrency
        }
        if (!allowed) return fail(IdentityIssue.Protocol)
        if (op in listOf(IdentityOperation.ResendVerification, IdentityOperation.RequestReset) && cooldownSeconds(now) > 0) return this
        val mail = when(op) {
            IdentityOperation.SignIn, IdentityOperation.SignUp, IdentityOperation.RequestReset -> address?.trim()?.takeIf(::validIdentityEmail)
                ?: return fail(IdentityIssue.InvalidEmail)
            IdentityOperation.CheckVerification, IdentityOperation.ResendVerification -> email
            else -> null
        }
        return copy(pending = IdentityFlight(nextId, op, mail), nextId = nextId + 1, issue = null)
    }
    fun complete(id: Long, reply: IdentityReply, now: Long): IdentityFlow {
        val request = pending?.takeIf { it.id == id } ?: return this
        val done = copy(pending = null)
        if (reply is IdentityReply.Failure) {
            val invalid = reply.issue == IdentityIssue.InvalidLink && request.operation == IdentityOperation.ResetPassword
            return done.copy(issue = reply.issue,
                verificationCooldownUntil = if (reply.issue == IdentityIssue.RateLimited && request.operation == IdentityOperation.ResendVerification) now + 60_000 else verificationCooldownUntil,
                resetCooldownUntil = if (reply.issue == IdentityIssue.RateLimited && request.operation == IdentityOperation.RequestReset) now + 60_000 else resetCooldownUntil,
                resetDispatched = if (invalid) false else resetDispatched, resetAuthorized = if (invalid) false else resetAuthorized)
        }
        return when (request.operation) {
            IdentityOperation.SignIn, IdentityOperation.SignUp, IdentityOperation.CheckVerification -> when (reply) {
                is IdentityReply.Session -> done.copy(page = if (reply.hasBaseCurrency) IdentityPage.Complete else IdentityPage.Welcome,
                    access = if (reply.hasBaseCurrency) IdentityAccess.Ready else IdentityAccess.NeedsCurrency,
                    email = request.email, verificationCooldownUntil = 0, resetDispatched = false, resetAuthorized = false)
                IdentityReply.VerificationRequired -> done.copy(page = IdentityPage.Verify, access = IdentityAccess.VerificationPending,
                    email = request.email, verificationCooldownUntil = if(request.operation == IdentityOperation.SignUp) now + 60_000 else verificationCooldownUntil)
                else -> done.fail(IdentityIssue.Protocol)
            }
            IdentityOperation.ResendVerification -> if(reply == IdentityReply.Dispatched)
                done.copy(verificationCooldownUntil = now + 60_000) else done.fail(IdentityIssue.Protocol)
            IdentityOperation.RequestReset -> if(reply == IdentityReply.Dispatched)
                done.copy(resetCooldownUntil = now + 60_000, resetDispatched = true) else done.fail(IdentityIssue.Protocol)
            IdentityOperation.ResetPassword -> if(reply == IdentityReply.ResetDone)
                IdentityFlow(nextId = nextId) else done.fail(IdentityIssue.Protocol)
            IdentityOperation.SetCurrency -> if(reply == IdentityReply.CurrencySaved)
                done.copy(page = IdentityPage.Complete, access = IdentityAccess.Ready, verificationCooldownUntil = 0) else done.fail(IdentityIssue.Protocol)
        }
    }
}
