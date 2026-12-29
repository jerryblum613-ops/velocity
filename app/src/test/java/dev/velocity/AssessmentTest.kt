package dev.velocity

import org.junit.Assert.*
import org.junit.Test

class AssessmentTest {
    private val r=Result(Transfer(800.0,emptyList(),30.0),Transfer(80.0,emptyList(),30.0),
        List(8){12.0},1,1.0,EDGE,"Home",false,probeLog=List(10){12.0})
    @Test fun scoring(){
        assertEquals(100,r.score().value)
        assertFalse(r.score().partial)
        assertTrue(r.copy(probeLog=null).score().partial)
        assertTrue(r.copy(down=r.down.copy(loaded=null)).score().partial)
        assertTrue(r.copy(up=r.up.copy(loaded=420.0)).score().value<=59)
        assertTrue(r.copy(idle=List(8){500.0}).score().value<=39)
        assertTrue(r.copy(idle=List(12){if(it%2==0)1.0 else 92.0}).score().value>39)
    }
    @Test fun timingOnly(){
        val score=stabilityScore(List(60){14.0})
        assertTrue(score.partial)
        assertEquals(100,score.value)
        assertEquals(0,stabilityScore(List(60){null}).value)
    }
    @Test fun unreliableGaming(){
        val misses=r.copy(probeLog=List(8){12.0}+listOf(null,null))
        assertEquals(39,misses.score().value)
        assertEquals("Limited",misses.activities().first().rating)
        assertEquals("Good fit",misses.activities()[1].rating)
        assertEquals(6,misses.activities().size)
    }
    @Test fun oneMissDoesNotOverrideScore(){
        val complete=r.copy(probeLog=List(31){12.0}).score()
        val one=r.copy(probeLog=List(30){12.0}+listOf(null)).score()
        assertNull(one.limit)
        assertTrue(one.value in 90 until complete.value)
        assertEquals(59,r.copy(probeLog=List(29){12.0}+listOf(null,null)).score().limit)
        assertNull(stabilityScore(List(8){12.0}+listOf(null)).limit)
    }
    @Test fun personalMedians(){
        val prior=listOf(50.0,999.0,60.0).mapIndexed {i,d->r.copy(time=r.time-i-1,down=r.down.copy(rate=d))}
        assertEquals(60.0,r.typical(r.comparable(prior+r))!!,0.0)
        assertNull(r.typical(prior.take(2)))
        assertTrue(r.comparable(prior.map{it.copy(lowData=true)}).isEmpty())
        assertTrue(r.comparable(prior.map{it.copy(network="Other")}).isEmpty())
    }
    @Test fun categoryAndFallback(){
        assertEquals(256.99,benchmark("IL","Wi-Fi",false)!!,0.0)
        assertEquals(60.38,benchmark("IL","Cellular",false)!!,0.0)
        assertNull(benchmark("IL","VPN",false))
        assertNull(benchmark("IL","Wi-Fi",true))
        assertNull(benchmark("ZZ","Cellular",false))
    }
    @Test fun fileSize(){
        assertEquals("1 min 20 s",durationLabel(8000.0/100))
        assertEquals("Unavailable",durationLabel(Double.POSITIVE_INFINITY))
        assertNull("NaN".validNumber())
        assertNull("-1".validNumber())
        assertEquals(1.25,"1,25".validNumber()!!,.00001)
    }
}
