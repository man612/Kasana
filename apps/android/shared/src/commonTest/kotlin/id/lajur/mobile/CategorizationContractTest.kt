package id.lajur.mobile

import kotlin.test.*

class CategorizationContractTest{
    private fun row(id:String)=CategorizationFacts(id,true,true,false,false,false,false)
    @Test fun onlyOwnerDefaultCategoryAndNotAlreadyCategorizedAreEligible(){
        val base=row("ok")
        val rows=listOf(base,row("other").copy(ownedAccount=false),row("categorized").copy(hasCategorizationMeta=true),
            row("other-category").copy(defaultCategory=false),row("transfer").copy(transfer=true),
            row("payment-child").copy(paymentChild=true),row("planned").copy(planned=true),
            row("protected").copy(locallyProtected=true))
        assertEquals(listOf("ok"),planCategorization(rows,CategorizationPick.All)!!.ids)
        assertNull(planCategorization(rows,CategorizationPick.Selected(setOf("other"))))
    }
    @Test fun emptyOrStaleSelectionCannotExpandScope(){
        val rows=listOf(row("a"),row("b"))
        assertNull(planCategorization(rows,CategorizationPick.Selected(emptySet())))
        assertNull(planCategorization(rows,CategorizationPick.Selected(setOf("a","gone"))))
        assertNull(planCategorization(rows+row("a"),CategorizationPick.All))
        assertEquals(listOf("b"),planCategorization(rows,CategorizationPick.Selected(setOf("b")))!!.ids)
    }
    @Test fun allCapsNewestOrderButExplicitOversizeRejected(){
        val rows=(0..5000).map{row("row-$it")}
        val plan=planCategorization(rows,CategorizationPick.All)!!
        assertEquals(5001,plan.available)
        assertEquals(5000,plan.count)
        assertTrue(plan.truncated)
        assertEquals("row-4999",plan.ids.last())
        assertNull(planCategorization(rows,CategorizationPick.Selected(rows.map{it.id}.toSet())))
    }
}
