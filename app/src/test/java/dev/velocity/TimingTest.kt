package dev.velocity

import org.junit.Assert.*
import org.junit.Test

class TimingTest {
    @Test fun excludesOnlyDeclaredServerWork(){
        val stages="cfSpeedEdge;dur=13, cfSpeedWorker;dur=25"
        assertEquals(38.0,processingMs(listOf(stages,"cfL4;desc=ignored"),47.2)!!,0.001)
        assertEquals(7.5,processingMs(listOf(stages,"cfRequestDuration;dur=7.5"),47.2)!!,0.001)
        assertEquals(0.0,processingMs(listOf("cfReqDur;dur=0"),10.0)!!,0.0)
        assertNull(processingMs(listOf(stages),38.0))
        assertNull(processingMs(listOf("unknown;dur=42"),47.0))
        assertNull(processingMs(listOf("cfSpeedWorker;dur=-2"),47.0))
        assertNull(processingMs(listOf(stages,stages),100.0))
    }
    @Test fun neverMixTimingBases(){
        val first=ProbeTiming(45.0,40.0)
        val second=ProbeTiming(50.0,44.0)
        val series=ProbeSeries(listOf(first,null,second))
        assertTrue(series.adjusted)
        assertEquals(listOf(5.0,null,6.0),series.values())
        val incomplete=ProbeSeries(series.readings+ProbeTiming(44.0,null))
        assertFalse(incomplete.adjusted)
        assertEquals(listOf(45.0,null,50.0,44.0),incomplete.values())
    }
    @Test fun steadyWindowIncludesEveryByteAndPauseBetweenCuts(){
        val start=Cut(15_000_000,1_100_000_000L)
        val end=Cut(140_000_000,3_100_000_000L)
        val steady=steadyInterval(start,end,155_000_000,4_000_000_000L)!!
        assertEquals(500.0,steady.rate,0.0)
        assertNull(steadyInterval(start,end,130_000_000,4_000_000_000L))
        assertNull(steadyInterval(start,end,155_000_000,3_000_000_000L))
        assertNull(steadyInterval(start,end.copy(ns=3_099_999_999L),155_000_000,4_000_000_000L))
        assertNull(steadyInterval(null,end,155_000_000,4_000_000_000L))
        val slower=steadyInterval(start,end.copy(bytes=30_000_000),155_000_000,4_000_000_000L)!!
        assertEquals(60.0,slower.rate,0.0)
    }
    @Test fun quickAndFullSizing(){
        val quick=Profile(true,false,true)
        assertEquals(quick.cap,quick.workers*(quick.firstChunk(1000000,50000000,44.0)+quick.warm))
        assertTrue(quick.firstChunk(500000000,530000000,30.0)<100000)
        assertFalse(Link("Cellular",unmetered=true).preferFull)
        assertFalse(Link("Wi-Fi").preferFull)
        assertTrue(Link("Wi-Fi",unmetered=true).preferFull)
    }
}
