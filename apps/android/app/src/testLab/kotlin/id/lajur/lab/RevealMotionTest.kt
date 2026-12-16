package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class RevealMotionTest {
    @Test fun revealAlphaIsMonotoneWhileGeometryHasBoundedElasticRebound(){
        (0..10).forEach{index->
            val progress=(0..1000).map{it/1000f}
            val alpha=progress.map{Motion.reveal(it,index)}
            val geometry=progress.map{Motion.revealGeometry(it,index)}
            assertEquals(0f,alpha.first(),0f);assertEquals(1f,alpha.last(),0f)
            assertEquals(0f,geometry.first(),0f);assertEquals(1f,geometry.last(),0f)
            assertTrue(alpha.zipWithNext().all{(a,b)->b>=a})
            assertTrue(geometry.max()>1.02f)
            assertTrue(geometry.max()<1.15f)
            assertTrue(geometry.min()>=0f)
        }
        assertTrue(Motion.reveal(.5f,0)>Motion.reveal(.5f,4))
        assertEquals(Motion.reveal(.5f,5),Motion.reveal(.5f,25),0f)
    }
}
