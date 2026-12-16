package id.lajur.mobile

import kotlin.test.*

class ConsentContractTest {
    private val offer=ConsentOffer("sample","Test","example.invalid",listOf(
        "finance:read","finance:delete","finance:write","toolset:investments","claudeai","toolset:imports"),
        listOf(ConsentToolset("core",null,45),ConsentToolset("investments","toolset:investments",60),
            ConsentToolset("imports","toolset:imports",40),ConsentToolset("ventures","toolset:ventures",20)),true)
    @Test fun mandatoryScopesAndCoreOnlyByDefault(){
        val draft=ConsentSelection(offer)
        assertEquals(listOf("finance:read","claudeai"),draft.approvedScopes())
        assertEquals(45,draft.selectedCount)
        assertEquals(145,draft.totalCount)
        assertFalse(draft.overCap)
    }
    @Test fun selectionCannotGrantUnrequestedAndWarnsAtClientToolCap(){
        val selection=ConsentSelection(offer).mutation("finance:delete",true).tool("toolset:ventures",true).allTools()
        assertEquals(listOf("finance:read","finance:delete","toolset:investments","claudeai","toolset:imports"),selection.approvedScopes())
        assertTrue(selection.overCap)
        assertEquals(145,selection.selectedCount)
        assertEquals(45,selection.coreOnly().selectedCount)
        assertFalse(ConsentSelection(offer).copy(selectedTools=setOf("toolset:ventures")).approvedScopes()!!.contains("toolset:ventures"))
    }
    @Test fun offerMustBeVerifiedAndKnownWithoutMalformedToolsets(){
        assertNull(ConsentSelection(offer.copy(verified=false)).approvedScopes())
        assertNull(ConsentSelection(offer.copy(requested=offer.requested+"unknown")).approvedScopes())
        assertNull(ConsentSelection(offer.copy(destinationHost="https://evil.invalid")).approvedScopes())
        assertNull(ConsentSelection(offer.copy(tools=listOf(ConsentToolset("core",null,1),ConsentToolset("core",null,1)))).approvedScopes())
    }
    @Test fun callbackCorrelatesAndNeverAcceptsArbitraryDestination(){
        val pending=OAuthPending(17,OAuthOrigin.SignUp)
        assertNull(pending.resolve(18,OAuthOutcome.VerifiedReady))
        assertEquals(OAuthDestination.SignUp,pending.resolve(17,OAuthOutcome.Denied))
        assertEquals(OAuthDestination.Welcome,pending.resolve(17,OAuthOutcome.VerifiedNeedsCurrency))
        assertEquals(OAuthDestination.SignIn,pending.resolve(17,OAuthOutcome.InvalidSession))
        assertEquals(OAuthDestination.Retry,pending.resolve(17,OAuthOutcome.Unavailable))
        assertEquals(OAuthDestination.Security,OAuthPending(18,OAuthOrigin.Link).resolve(18,OAuthOutcome.VerifiedReady))
    }
}
