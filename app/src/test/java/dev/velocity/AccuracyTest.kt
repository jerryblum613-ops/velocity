package dev.velocity

import kotlinx.coroutines.*
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.*

class AccuracyTest {
    @Test fun typicalAndWorst(){
        val ms=listOf(47.0,48.0,46.0,600.0,47.0,46.0,48.0,47.0)
        assertEquals(2.0,typicalJitter(ms)!!,0.0)
        assertEquals(554.0,changes(ms).max(),0.0)
        assertEquals(listOf(1.0,2.0),changes(listOf(4.0,5.0,null,20.0,22.0)))
        assertNull(typicalJitter(listOf(4.0,5.0,null,20.0,22.0)))
    }
    @Test fun noGlobalJitterVeto(){
        // Construct a synthetic sequence with the reported median and typical variation.
        val idle=listOf(47.2,204.6,47.2,204.6,47.2,204.6,47.2,204.6,47.2)
        val r=Result(Transfer(352.3,emptyList(),45.6),Transfer(152.4,emptyList(),58.8),
            idle,1,1.0,EDGE,"Test",false)
        assertEquals(47.2,r.ping,0.01)
        assertEquals(157.4,r.jitter,0.01)
        assertNull(r.score().limit)
        assertTrue(r.score().value in 75..89)
        assertTrue(r.score().dimensions().last().second.startsWith("Poor"))
        assertTrue(r.score().dimensions().first().second.startsWith("Excellent"))
    }
    @Test fun clockAndTrailingWindow(){
        val chart=RateWindow(10L)
        assertEquals(80.0,chart.sample(100000010L,1000000),0.0)
        assertEquals(8.0,chart.sample(1000000010L,1000000),0.0)
        assertEquals(8.0,chart.sample(2000000010L,2000000),0.0)
        assertThrows(IllegalArgumentException::class.java){mbps(50,0)}
        assertThrows(IllegalArgumentException::class.java){mbps(-1,10)}
    }
    @Test fun adaptiveLimits(){
        val full=Profile(false,false,true)
        assertEquals(4,full.workers)
        assertEquals(576000000,full.cap+Profile(false,true,true).cap)
        assertEquals(12000000,Profile(true,true,true).cap*2)
        assertEquals(4000000,Profile(false,true,false).maxChunk)
        assertEquals(256000,full.next(64000,50000000,40.0))
        assertEquals(16000,full.next(64000,5000000000,40.0))
        assertFalse(settled(listOf(1.0,2.0,3.0,5.0)))
        assertTrue(settled(listOf(1.0,75.0,77.0,73.0,74.0)))
        val budget=Budget(240)
        assertEquals(190,budget.reserve(190))
        assertEquals(50,budget.reserve(120))
        assertEquals(0,budget.reserve(1))
    }
    @Test fun rateLimitIsTerminal(){
        MockWebServer().use {s->
            s.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After","10"))
            val e=assertThrows(ServerBusy::class.java){runBlocking{
                Engine(s.url("/").toString().trimEnd('/'),true,{true}){}.run("Test",false)
            }}
            assertEquals(Problem.BUSY,failureFor(e,true,false))
            assertEquals(1,s.requestCount)
        }
    }
    @Test fun parallelAccountingAndProbeIsolation(){
        MockWebServer().use {s->
            val posts=AtomicInteger()
            val active=AtomicInteger()
            val peak=AtomicInteger()
            val concurrent=AtomicInteger()
            val fresh=AtomicInteger()
            s.dispatcher=object:Dispatcher(){
                override fun dispatch(request:RecordedRequest):MockResponse {
                    val url=request.requestUrl!!
                    if(request.sequenceNumber==0)fresh.incrementAndGet()
                    val post=request.method=="POST"
                    val n=url.queryParameter(if(post)"size" else "bytes")!!.toInt()
                    if(n==0){
                        if(active.get()>0)concurrent.incrementAndGet()
                        return MockResponse().setBody("").setHeadersDelay(8,TimeUnit.MILLISECONDS)
                    }
                    if(post)posts.addAndGet(request.bodySize.toInt())
                    peak.accumulateAndGet(active.incrementAndGet(),::max)
                    Thread.sleep(115)
                    active.decrementAndGet()
                    return MockResponse().setBody(okio.Buffer().write(ByteArray(if(post)0 else n)))
                        .setBodyDelay(if(post)0L else 125L,TimeUnit.MILLISECONDS)
                }
            }
            val r=runBlocking{Engine(s.url("/").toString().trimEnd('/'),true,{true}){}.run("Test",false)}
            assertEquals(6_000_000,posts.get())
            assertEquals(2,peak.get())
            assertEquals(3,fresh.get())
            assertTrue(concurrent.get()>0)
            for(t in listOf(r.down,r.up)){
                val m=t.stats!!
                assertTrue(m.capped)
                assertEquals(6_000_000L,m.measuredBytes+m.warmBytes)
                assertEquals(0,m.reconnects)
                assertEquals(mbps(m.measuredBytes,m.durationNs),t.rate,0.0)
                assertNotNull(m.jitter)
                assertEquals(median(m.probes.filterNotNull()),t.loaded)
            }
            assertEquals(r.idleLog!!+r.down.stats!!.probes+r.up.stats!!.probes,r.probeLog)
        }
    }
}
