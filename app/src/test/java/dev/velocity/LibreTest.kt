package dev.velocity

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test

class LibreTest {
    @Test fun directoryValidation(){
        val row="""{"name":"Station","server":"https://sample.example","dlURL":"backend/garbage.php","ulURL":"backend/empty.php","pingURL":"backend/empty.php"}"""
        val rows= listOf(row,row,row.replace("https:","http:"),row.replace("backend/empty.php","https://other.example"),row.replace("sample.example","127.0.0.1"),"{}")
        val options=parseStations(rows.joinToString(",","[","]"))
        assertEquals(listOf(Station("Station","https://sample.example/backend")),options)
        assertEquals(options,pool(pack(options)))
        assertThrows(IllegalArgumentException::class.java){backend("https://user:pass@example.org/backend")}
    }
    private fun fixture(delay:Long=0):MockWebServer=MockWebServer().apply{
        dispatcher=object:Dispatcher(){
            override fun dispatch(request:RecordedRequest):MockResponse{
                val url=request.requestUrl!!
                if(url.queryParameter("r")==null)return MockResponse().setResponseCode(400)
                return when(url.encodedPath){
                    "/backend/empty.php"->MockResponse().setHeadersDelay(delay,TimeUnit.MILLISECONDS)
                    "/backend/garbage.php"->MockResponse().setBody(okio.Buffer().write(ByteArray(MIB*url.queryParameter("ckSize")!!.toInt())))
                    else->MockResponse().setResponseCode(404)
                }
            }
        }
        start()
    }
    @Test fun lowestWarmRouteCarriesBothTransfers(){
        fixture(125).use { slow->fixture().use {fast->
            val a=Station("A",slow.url("/backend").toString(),false)
            val b=Station("B",fast.url("/backend").toString(),false)
            val result=runBlocking {Engine(pack(listOf(a,b)),true,{true}){}.run("test",false)}
            assertEquals(b.base,result.server)
            assertEquals("B",result.stations?.name)
            assertEquals(4,slow.requestCount)
            assertEquals(5L*MIB+6000000,result.bytes)
            assertEquals(3L*MIB,result.down.stats!!.measuredBytes)
            assertEquals(12,result.idle.size)
            assertTrue(result.timings?.adjusted==false)
            assertEquals(result,gson.fromJson(gson.toJson(result),Result::class.java))
        }}
    }
    @Test fun skipsRemovedHostsAndHonorsBusy(){
        MockWebServer().use {s->
            s.enqueue(MockResponse().setResponseCode(429))
            val base=s.url("/backend").toString()
            val engine=Engine(EDGE,true,{true}){}
            runBlocking {engine.selectStations(listOf(Station("Removed",base),Station("Busy",base,false)),emptyList())}
            assertEquals(1,s.requestCount)
            assertEquals("Cloudflare",engine.routeLabel())
            engine.stop()
        }
    }
    @Test fun chunksRespectBothLimits(){
        for(quick in listOf(false,true)){
            val p=Profile(quick,false,false,true)
            assertEquals(0,p.cap%MIB)
            assertTrue(p.cap<=Profile(quick,false,true).cap)
            for(n in listOf(1,2*MIB,50*MIB)){
                assertEquals(0,p.chunk(n)%MIB)
                assertTrue(p.chunk(n) in MIB..p.maxChunk)
            }
        }
    }
}
