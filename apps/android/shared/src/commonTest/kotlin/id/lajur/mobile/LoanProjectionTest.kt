package id.lajur.mobile

import kotlin.test.*

class LoanProjectionTest {
    @Test fun fixedRateProjectionsAreMonotoneAndBounded(){
        val zero=requireNotNull(projectLoan(1_200_000,1_200_000,0.0,100_000))
        assertEquals(12,zero.monthsRemaining)
        assertEquals(0.0,zero.estimatedInterest)
        val plan=requireNotNull(projectLoan(1_000_000,1_250_000,12.0,100_000))
        assertEquals(LoanTrajectory.Amortizing,plan.trajectory)
        assertEquals(11,plan.monthsRemaining)
        assertEquals(20.0,plan.paidPercent)
        assertEquals(10_000.0,plan.monthlyInterest)
        assertTrue(plan.points.zipWithNext().all{(a,b)->a.outstanding>b.outstanding&&a.cumulativeInterest<b.cumulativeInterest})
        assertEquals(0.0,plan.points.last().outstanding)
        assertTrue(requireNotNull(plan.estimatedInterest)>0)
    }
    @Test fun edgeStatesDoNotClaimPayoff(){
        assertEquals(LoanTrajectory.Settled,projectLoan(0,100,12.0,0)!!.trajectory)
        assertEquals(LoanTrajectory.NoPayment,projectLoan(100,100,12.0,null)!!.trajectory)
        assertEquals(LoanTrajectory.BelowInterest,projectLoan(1_000_000,1_000_000,12.0,10_000)!!.trajectory)
        assertEquals(LoanTrajectory.BeyondHorizon,projectLoan(1_000_000,1_000_000,0.0,1)!!.trajectory)
        assertEquals(0.0,projectLoan(200,100,0.0,100)!!.paidPercent)
        assertNull(projectLoan(100,100,-0.1,100))
        assertNull(projectLoan(100,100,Double.NaN,100))
        assertEquals(100_000.0,estimateLoanPayment(1_200_000.0,0.0,12))
        assertEquals(88_848.79,estimateLoanPayment(1_000_000.0,12.0,12)!!,0.01)
        assertNull(estimateLoanPayment(0.0,12.0,12))
    }
}
