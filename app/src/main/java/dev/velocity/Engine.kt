package dev.velocity

import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.*

const val EDGE = "https://speed.cloudflare.com"
data class Live(val phase:String="Ready", val rate:Double?=null, val trace:List<Double> = emptyList(),
                val progress:Float=0f, val down:Double?=null, val ping:Double?=null, val bytes:Long=0, val timing:List<Double> = emptyList(), val idleTiming:List<Double> = emptyList(),
                val problem:Problem?=null,val slow:Boolean=false,val gaps:Set<Int> = emptySet())
data class Transfer(val rate:Double, val samples:List<Double>, val loaded:Double?)
data class Result(val down:Transfer, val up:Transfer, val idle:List<Double>, val bytes:Long,
                  val seconds:Double, val server:String, val network:String, val cell:Boolean,
                  val time:Long=System.currentTimeMillis(), val transport:String=if(cell) "Cellular" else "Wi-Fi",val gaming:Boolean=false,val probeLog:List<Double?>?=null,val signal:Int?=null,val lowData:Boolean=false) {
    val ping get() = median(idle)!!
    val jitter get() = idle.zipWithNext { a,b -> abs(a-b) }.average()
}
fun median(values:List<Double>):Double? {
    if(values.isEmpty()) return null
    val sorted=values.sorted()
    return (sorted[(sorted.size-1)/2]+sorted[sorted.size/2])/2
}
fun mbps(bytes:Long, nanos:Long)=bytes*8000.0/nanos.coerceAtLeast(1)
fun endpoint(input:String):String {
    val url=input.trim().toHttpUrl()
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty() &&
        url.query==null && url.fragment==null && url.encodedPath=="/") { "Enter an HTTPS origin only" }
    return url.toString().trimEnd('/')
}

// One engine per run. Separate HTTP/1.1 sockets keep probes independent of bulk transfers.
class Engine(private val server:String, private val low:Boolean, private val connected:()->Boolean,
             private val gaming:Boolean=false, private val emit:(Live)->Unit) {
    private val client=OkHttpClient.Builder().protocols(listOf(Protocol.HTTP_1_1))
        .followRedirects(false).retryOnConnectionFailure(false)
        .callTimeout(12,TimeUnit.SECONDS).connectTimeout(5,TimeUnit.SECONDS).build()
    private val total=AtomicLong()
    @Volatile private var stopped=false
    fun stop() { stopped=true; client.dispatcher.cancelAll(); client.connectionPool.evictAll() }
    private fun checkLink() {
        if(stopped) throw CancellationException()
        if(!connected()) throw IOException("Connection lost or changed. Start a new test.")
    }
    private fun exchange(size:Int, body:ByteArray?=null, count:AtomicLong?=null) {
        checkLink()
        val path=if(body==null) "__down?bytes=$size" else "__up?size=$size"
        val request=Request.Builder().url("$server/$path&r=${System.nanoTime()}")
            .header("Cache-Control","no-store, no-cache").header("Accept-Encoding","identity")
        if(body!=null) request.post(body.toRequestBody(null,0,size))
        client.newCall(request.build()).execute().use { response ->
            if(!response.isSuccessful || (response.header("Age")?.toIntOrNull()?:0)>0)
                throw IOException("Server response ${response.code} or cached payload")
            val stream=response.body!!.byteStream()
            if(body!=null) {
                // Credit only requests acknowledged by the server.
                count!!.addAndGet(size.toLong())
                total.addAndGet(size.toLong())
                return
            }
            val buf=ByteArray(if(size==0)1 else 32768)
            var received=0
            while(true) {
                val n=stream.read(buf)
                if(n<0) break
                received+=n
                if(received>size) throw IOException("Unexpected test payload")
                count?.addAndGet(n.toLong())
                total.addAndGet(n.toLong())
            }
            if(received!=size) throw IOException("Incomplete download")
        }
    }
    private val log=java.util.concurrent.CopyOnWriteArrayList<Double?>()
    private fun probe():Double {
        val start=System.nanoTime()
        exchange(0)
        return (System.nanoTime()-start)/1e6
    }
    suspend fun run(network:String,cell:Boolean):Result=withContext(Dispatchers.IO) {
        val start=System.nanoTime()
        try {
            emit(Live("Connecting"))
            probe()
            val rounds=if(gaming) 24 else 8
            val idle=mutableListOf<Double>()
            repeat(rounds) { i ->
                val ms=try {probe()} catch(e:IOException) {
                    if(!gaming)throw e
                    checkLink()
                    null
                }
                log.add(ms)
                if(ms!=null)idle.add(ms)
                emit(Live("Idle latency",progress=(i+1)*.16f/rounds,ping=ms,timing=log.map{it?:0.0},idleTiming=idle.toList(),gaps=log.indices.filter{log[it]==null}.toSet()))
                delay(if(gaming) 125 else 90)
            }
            if(idle.size<rounds*3/4)throw IOException("Too few responses")
            val ping=median(idle)!!
            emit(Live("Downloading",progress=.16f,ping=ping,timing=log.map{it?:0.0},idleTiming=idle,gaps=log.indices.filter{log[it]==null}.toSet()))
            val down=transfer(false,ping,null,idle)
            emit(Live("Uploading",progress=.58f,down=down.rate,ping=ping,bytes=total.get(),timing=log.map{it?:0.0},idleTiming=idle,gaps=log.indices.filter{log[it]==null}.toSet()))
            val up=transfer(true,ping,down.rate,idle)
            checkLink()
            Result(down,up,idle,total.get(),(System.nanoTime()-start)/1e9,server,network,cell,probeLog=log.toList())
        } finally { stop() }
    }
    private suspend fun transfer(upload:Boolean,ping:Double,down:Double?,idle:List<Double>):Transfer=coroutineScope {
        val count=AtomicLong()
        val trace=mutableListOf<Double>()
        val probes=java.util.concurrent.CopyOnWriteArrayList<Double>()
        val start=System.nanoTime()
        val cap=if(low) 6_000_000 else 96_000_000
        val streams=if(low) 2 else 4
        val workers=List(streams) {
            async {
                var remaining=cap/streams
                var size=if(low) 64000 else 128000
                val max=if(low) 500000 else 4000000
                val data=if(upload) ByteArray(max).also { kotlin.random.Random.nextBytes(it) } else null
                while(remaining>0 && (remaining==cap/streams || System.nanoTime()-start<6_000_000_000L)) {
                    ensureActive()
                    val t=System.nanoTime()
                    val amount=min(remaining,size)
                    exchange(amount,data,count)
                    remaining-=amount
                    size=when {
                        System.nanoTime()-t<400_000_000 -> min(size*2,max)
                        System.nanoTime()-t>1_500_000_000 -> max(size/2,16000)
                        else -> size
                    }
                }
                System.nanoTime()
            }
        }
        val monitor=launch {
            while(workers.any { it.isActive }) {
                val ms=try { probe() } catch(_:IOException) { null }
                if(workers.any { it.isActive }) {log.add(ms);if(ms!=null)probes.add(ms)}
                delay(if(gaming) 125 else 220)
            }
        }
        var last=start
        var previous=0L
        do {
            delay(200)
            checkLink()
            val now=System.nanoTime()
            val bytes=count.get()
            trace.add(mbps(bytes-previous,now-last))
            previous=bytes
            last=now
            val fraction=max(bytes.toFloat()/cap,(now-start)/6e9f).coerceAtMost(1f)
            val samples=log.toList()
            emit(Live(if(upload) "Uploading" else "Downloading",mbps(bytes,now-start),
                trace.toList(),(if(upload) .58f else .16f)+.42f*fraction,down,ping,total.get(),samples.map{it?:0.0},idle,gaps=samples.indices.filter{samples[it]==null}.toSet()))
        } while(workers.any { it.isActive })
        val end=workers.awaitAll().max()
        monitor.cancelAndJoin()
        Transfer(mbps(count.get(),end-start),trace,median(probes))
    }
}
