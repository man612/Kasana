package id.lajur.mobile

import kotlin.test.*

class SecurityContractTest {
    private val contract=SecurityContract(
        listOf(LoginMethod("google",LoginKind.OAuth,"Google"),LoginMethod("key",LoginKind.Passkey,"Key")),
        listOf(DeviceSession("this","Phone"),DeviceSession("other","Browser"),DeviceSession("third","Tablet")),"this")
    @Test fun neverRemoveLastLoginMethodOrPassword(){
        val one=contract.remove("key")!!
        assertFalse(one.canRemove("google"))
        assertNull(one.remove("google"))
        assertNull(one.remove("missing"))
        assertNull(one.passwordConfirmed("google"))
        val password=one.passwordConfirmed("credential")!!
        assertTrue(password.hasPassword)
        assertNull(password.remove("credential"))
        assertNotNull(password.remove("google"))
    }
    @Test fun renameIsLimitedToActualPasskey(){
        assertEquals("Named key",contract.renamePasskey("key"," Named key ")!!.methods.last().label)
        assertNull(contract.renamePasskey("google","new"))
        assertNull(contract.renamePasskey("key"," "))
        assertNull(contract.renamePasskey("key","\n"))
        assertNull(contract.renamePasskey("key","x".repeat(81)))
    }
    @Test fun revocationNeverTouchesCurrentOrUnknownSession(){
        assertNull(contract.revoke("this"))
        assertNull(contract.revoke("other-missing"))
        assertEquals(listOf("this","third"),contract.revoke("other")!!.sessions.map{it.id})
        assertEquals(listOf("this"),contract.revokeOthers()!!.sessions.map{it.id})
        val unknown=contract.copy(currentId=null)
        assertNull(unknown.revoke("other"))
        assertNull(unknown.revokeOthers())
        assertTrue(unknown.otherSessions.isEmpty())
    }
    @Test fun destructiveIntentRequiresExactConfirmationAndExplicitSharingAck(){
        assertEquals(DangerDecision.InvalidConfirmation,dangerDecision(DangerOperation.WipeData,"wipe my data",null,true,false))
        assertEquals(DangerDecision.NeedSharingAcknowledgement,dangerDecision(DangerOperation.WipeData,"WIPE MY DATA",null,true,false))
        assertEquals(DangerDecision.ReadyForRequest,dangerDecision(DangerOperation.WipeData,"WIPE MY DATA",null,true,true))
        assertEquals(DangerDecision.InvalidConfirmation,dangerDecision(DangerOperation.DeleteAccount,"demo@example.invalid",null,false,false))
        assertEquals(DangerDecision.ReadyForRequest,dangerDecision(DangerOperation.DeleteAccount,"demo@example.invalid","demo@example.invalid",false,false))
    }
}
