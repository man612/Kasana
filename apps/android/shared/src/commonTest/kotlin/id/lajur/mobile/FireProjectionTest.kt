package id.lajur.mobile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FireProjectionTest{
    private val p=FireParams(0.0,0.0,48_000_000.0,5_000_000.0,3.0,3.0,4.0,baristaMonthlyIncome=2_000_000.0)
    @Test fun exactZeroRealReturnAndTargets(){
        val r=assertNotNull(estimateFire(p))
        assertEquals(1_200_000_000.0,r.target)
        assertEquals(240,r.eta)
        assertEquals(listOf(60,120,180,240),r.milestones.map{it.hitMonth})
        assertEquals(900_000_000.0,r.targets[FireTarget.Lean])
        assertEquals(1_800_000_000.0,r.targets[FireTarget.Fat])
        assertEquals(600_000_000.0,r.baristaTarget)
        assertEquals(120,r.baristaEta)
        assertTrue(r.rangeEarly!!<240)
        assertTrue(r.rangeLate==null||r.rangeLate!!>240)
    }
    @Test fun liabilitiesAreNotCompoundedAndTargetChecksNetValue(){
        val r=assertNotNull(estimateFire(p.copy(assets=1_200_000_000.0,liabilities=100_000_000.0)))
        assertEquals(1_100_000_000.0,r.balance)
        assertEquals(20,r.eta)
        assertEquals(1_100_000_000.0,r.series.first())
    }
    @Test fun noContributionAndCoastAreExplicit(){
        val unreachable=assertNotNull(estimateFire(p.copy(monthlyContribution=0.0)))
        assertNull(unreachable.eta)
        assertEquals(5_000_000.0,unreachable.requiredMonthly20Years)
        assertNull(unreachable.coastEta)
        val coast=assertNotNull(estimateFire(p.copy(assets=800_000_000.0,nominalReturnPct=8.0,coastMonths=240)))
        assertTrue(coast.realAnnual>0)
        assertTrue(coast.coastTarget!!<coast.target)
        assertEquals(0,coast.coastEta)
    }
    @Test fun invalidInputsReturnNullAndReachedHasZeroEta(){
        assertNull(estimateFire(p.copy(withdrawalPct=0.0)))
        assertNull(estimateFire(p.copy(annualSpending=Double.NaN)))
        assertNull(estimateFire(p.copy(inflationPct=Double.POSITIVE_INFINITY)))
        assertEquals(0,assertNotNull(estimateFire(p.copy(assets=1_200_000_000.0))).eta)
    }
}
