package dev.velocity

import org.junit.Test
import org.junit.Assert.*
import kotlinx.coroutines.*
import okhttp3.mockwebserver.*
import java.io.IOException

class EngineTest {
    @Test fun measurementStates(){
        assertEquals(-1,Live("Downloading",trace=listOf(0.0)).flowDirection())
        assertEquals(0,Live("Downloading",trace=listOf(3.5)).flowDirection())
        assertEquals(1,Live("Uploading",trace=listOf(3.5)).flowDirection())
        assertEquals(2,probeGrade(null))
        assertEquals(1,probeGrade(150.0))
        assertEquals(0,probeGrade(149.99))
    }
    @Test fun ratesAndTiming() {
        assertEquals(8.0,mbps(1000000,1000000000),0.0)
        assertEquals(4.0,median(listOf(8.0,1.0,3.0,5.0))!!,0.0)
        assertNull(median(emptyList()))
    }
    @Test fun rejectUnsafeOrigins() {
        listOf("http://example.org","https://user:pass@example.org","https://example.org/?key=x").forEach {
            assertThrows(IllegalArgumentException::class.java) {endpoint(it)}
        }
    }
    @Test fun offline() {
        assertThrows(IOException::class.java) { runBlocking {Engine(EDGE,true,{false}){}.run("offline",false)} }
    }
    @Test fun deniedSignal() {
        assertEquals("Signal unavailable",Link("Wi-Fi").quality())
    }
    private fun fixture(action:(String)->Unit) {
        MockWebServer().use { s ->
            s.dispatcher=object:Dispatcher() {
                override fun dispatch(request:RecordedRequest):MockResponse {
                    val url=request.requestUrl!!
                    if(request.getHeader("Cache-Control")==null || url.queryParameter("r")==null)
                        return MockResponse().setResponseCode(400)
                    if(request.method=="POST") return MockResponse().setResponseCode(
                        if(url.queryParameter("size")!!.toLong()==request.bodySize) 200 else 400)
                    val n=url.queryParameter("bytes")!!.toInt()
                    return MockResponse().setBody(okio.Buffer().write(ByteArray(n)))
                        .setBodyDelay(35,java.util.concurrent.TimeUnit.MILLISECONDS)
                }
            }
            s.start()
            action(s.url("/").toString().trimEnd('/'))
        }
    }
    @Test fun lowDataRoundTrip()=fixture { url ->
        val states=mutableListOf<Live>()
        val r=runBlocking {Engine(url,true,{true}) {states.add(it)}.run("local",false)}
        assertEquals(12000000L,r.bytes)
        assertTrue(r.down.rate>0 && r.up.rate>0)
        assertEquals(12,r.idle.size)
        assertTrue(states.any { it.phase=="Uploading" })
        assertEquals(r,gson.fromJson(gson.toJson(r),Result::class.java))
        assertTrue(csv(listOf(r.copy(network="=cmd"))).contains("'=cmd"))
    }
    @Test fun interrupted()=fixture { url ->
        var online=true
        assertThrows(IOException::class.java) {
            runBlocking {Engine(url,true,{online}) { if(it.phase=="Downloading") online=false }.run("local",false)}
        }
    }
    @Test fun gamingProfile()=fixture { url ->
        val r=runBlocking {Engine(url,true,{true},true){}.run("local",false)}
        assertEquals(24,r.idle.size)
        assertEquals(r.idle,r.probeLog!!.take(24))
        assertTrue(r.jitter.isFinite())
        assertEquals(12000000L,r.bytes)
    }
    @Test fun cancellationStopsTraffic()=fixture { url ->
        lateinit var engine:Engine
        engine=Engine(url,true,{true}) {if(it.phase=="Idle latency") engine.stop()}
        assertThrows(CancellationException::class.java) {runBlocking {engine.run("local",false)}}
    }
    @Test fun rejectedPayload() {
        MockWebServer().use { s ->
            s.enqueue(MockResponse().setBody("portal"))
            val url=s.url("/").toString().trimEnd('/')
            assertThrows(IOException::class.java) {runBlocking {Engine(url,true,{true}){}.run("local",false)}}
        }
    }
}
