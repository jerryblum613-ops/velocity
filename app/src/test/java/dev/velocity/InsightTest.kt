package dev.velocity

import org.junit.Assert.*
import org.junit.Test

class InsightTest {
    private val r=Result(Transfer(42.0,emptyList(),19.0),Transfer(10.0,emptyList(),null),
        listOf(11.0,12.0,13.0),100,3.0,EDGE,"Home",false)
    private val prior=(1..25).map {r.copy(time=r.time-it*1000L,down=r.down.copy(rate=25.0))}
    @Test fun comparisonsRequireEvidence(){
        fun record(items:List<Result>)=r.insight(items).title.startsWith("Fastest")
        assertTrue(record(prior))
        assertFalse(record(prior.take(2)+r))
        assertFalse(record(prior.map {it.copy(network="Elsewhere")}))
        assertFalse(record(prior.map {it.copy(gaming=true)}))
        assertFalse(record(prior.map {it.copy(server="https://example.org")}))
        assertFalse(record(prior+prior.last().copy(down=r.down.copy(rate=60.0))))
        assertFalse(record(prior.map {it.copy(time=it.time-31L*86400000)}))
    }
    @Test fun loadTakesPriority(){
        assertEquals("Delay rises during uploads",r.copy(up=r.up.copy(loaded=123.0)).insight(prior).title)
    }
    @Test fun errorsAreActionable(){
        val timeout=java.net.SocketTimeoutException()
        assertEquals(Problem.OFFLINE,failureFor(timeout,false,true))
        assertEquals(Problem.SWITCHED,failureFor(timeout,true,true))
        assertEquals(Problem.TIMEOUT,failureFor(timeout,true,false))
        assertEquals(Problem.LOOKUP,failureFor(java.net.UnknownHostException(),true,false))
    }
}
