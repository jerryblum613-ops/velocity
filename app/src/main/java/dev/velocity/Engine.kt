package dev.velocity

import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.BufferedSink
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.*

const val EDGE = "https://speed.cloudflare.com"
data class Live(val phase:String="Ready", val rate:Double?=null, val trace:List<Double> = emptyList(),
                val progress:Float=0f, val down:Double?=null, val ping:Double?=null, val bytes:Long=0, val timing:List<Double> = emptyList(), val idleTiming:List<Double> = emptyList(),
                val problem:Problem?=null,val slow:Boolean=false,val gaps:Set<Int> = emptySet())
data class Transfer(val rate:Double, val samples:List<Double>, val loaded:Double?, val stats:PhaseStats?=null)
data class Result(val down:Transfer, val up:Transfer, val idle:List<Double>, val bytes:Long,
                  val seconds:Double, val server:String, val network:String, val cell:Boolean,
                  val time:Long=System.currentTimeMillis(), val transport:String=if(cell) "Cellular" else "Wi-Fi",val gaming:Boolean=false,val probeLog:List<Double?>?=null,val signal:Int?=null,val lowData:Boolean=false,
                  val idleLog:List<Double?>?=null, val idleEdge:String?=null,
                  val route:RouteChoice?=null,val router:RouterSample?=null) {
    val ping get() = median(idle)!!
    val jitter get() = median(changes(idleLog?:idle)) ?: error("Missing idle timing pairs")
}
fun median(values:List<Double>):Double? {
    if(values.isEmpty()) return null
    val sorted=values.sorted()
    return (sorted[(sorted.size-1)/2]+sorted[sorted.size/2])/2
}
fun mbps(bytes:Long, nanos:Long):Double {
    require(bytes>=0 && nanos>0)
    return bytes*8000.0/nanos
}
fun endpoint(input:String):String {
    val url=input.trim().toHttpUrl()
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty() &&
        url.query==null && url.fragment==null && url.encodedPath=="/") { "Enter an HTTPS origin only" }
    return url.toString().trimEnd('/')
}

// One engine per run. Separate HTTP/1.1 sockets keep probes independent of bulk transfers.
class Engine(private val server:String, private val low:Boolean, private val connected:()->Boolean,
             private val gaming:Boolean=false, private val emit:(Live)->Unit) {
    private class Timing:EventListener() {
        var sent=0L
        var headers=0L
        var opened=false
        var edge:String?=null
        override fun connectStart(call:Call, inetSocketAddress:java.net.InetSocketAddress, proxy:java.net.Proxy){opened=true}
        override fun requestHeadersStart(call:Call){sent=System.nanoTime()}
        override fun responseHeadersEnd(call:Call,response:Response){headers=System.nanoTime()}
    }
    @Volatile private var pinned:java.net.InetAddress?=null
    private fun useAddress(address:()->java.net.InetAddress?)=object:Dns{
        override fun lookup(hostname:String):List<java.net.InetAddress> {
            if(hostname==server.toHttpUrl().host)address()?.let{return listOf(it)}
            return Dns.SYSTEM.lookup(hostname)
        }
    }
    private val base=OkHttpClient.Builder().dns(useAddress{pinned}).protocols(listOf(Protocol.HTTP_1_1))
        .followRedirects(false).retryOnConnectionFailure(false)
        .eventListenerFactory { it.request().tag(Timing::class.java)!! }
        .callTimeout(12,TimeUnit.SECONDS).connectTimeout(5,TimeUnit.SECONDS).build()
    // Same dispatcher for cancellation, independent pools so a worker cannot take the probe socket.
    private fun lane()=base.newBuilder().connectionPool(ConnectionPool(1,30,TimeUnit.SECONDS)).build()
    private val timer=lane().newBuilder().callTimeout(3,TimeUnit.SECONDS).build()
    private val lanes=List(Profile(low,false,server==EDGE).workers){lane()}
    private val total=AtomicLong()
    private val log=java.util.concurrent.CopyOnWriteArrayList<Double?>()
    @Volatile private var stopped=false
    @Volatile private var activeProbe:Call?=null
    @Volatile private var limited=false
    private val edges=java.util.concurrent.ConcurrentSkipListSet<String>()
    private val edgePattern=Regex("[A-Z]{3}")
    private val reconnects=java.util.concurrent.atomic.AtomicInteger()
    private val cloud=server==EDGE
    fun stop() {
        stopped=true
        // stop() also runs from Compose and lifecycle callbacks. Conscrypt can
        // write a TLS close alert even on an idle socket. Teardown must outlive
        // the cancelling UI scope and must always run on an IO worker.
        Dispatchers.IO.dispatch(kotlin.coroutines.EmptyCoroutineContext, Runnable {
            base.dispatcher.cancelAll()
            (lanes+timer).forEach {it.connectionPool.evictAll()}
        })
    }
    private fun checkLink() {
        if(stopped) throw CancellationException()
        if(!connected()) throw IOException("Connection lost or changed. Start a new test.")
    }
    // Reuse a random block to bound allocations, streaming exactly size bytes.
    private class Payload(val size:Int,val block:ByteArray):RequestBody(){
        override fun contentType():MediaType?=null
        override fun contentLength()=size.toLong()
        override fun writeTo(sink:BufferedSink){
            var left=size
            while(left>0){
                val n=min(left,block.size)
                sink.write(block,0,n)
                left-=n
            }
        }
    }
    private fun exchange(client:OkHttpClient,size:Int,block:ByteArray?=null,count:AtomicLong?=null):Timing {
        if(stopped)throw CancellationException()
        val path=if(block==null) "__down?bytes=$size" else "__up?size=$size"
        val timing=Timing()
        val request=Request.Builder().url("$server/$path&r=${System.nanoTime()}")
            .tag(Timing::class.java,timing)
            .header("Cache-Control","no-store, no-cache").header("Accept-Encoding","identity")
        if(block!=null)request.post(Payload(size,block))
        val call=client.newCall(request.build())
        if(size==0)activeProbe=call
        if(stopped)throw CancellationException()
        call.execute().use { response ->
            if(response.code==429 || response.code==503 || response.header("Retry-After")!=null)
                throw ServerBusy(response.code)
            if(!response.isSuccessful || (response.header("Age")?.toLongOrNull()?:0)>0 ||
                response.header("CF-Cache-Status").equals("HIT",true) ||
                !(response.header("Content-Encoding")?:"identity").equals("identity",true))
                throw IOException("Unexpected test response ${response.code}")
            if(response.header("RateLimit")!=null || response.header("X-RateLimit-Limit")!=null)limited=true
            if(cloud)response.header("CF-Ray")?.substringAfterLast('-')?.takeIf{edgePattern.matches(it)}?.let{timing.edge=it;edges.add(it)}
            if(count!=null && timing.opened)reconnects.incrementAndGet()
            val source=response.body!!.source()
            if(block!=null){
                // Drain the small acknowledgement for reuse. Never count unconfirmed writes.
                if(source.request(65537))throw IOException("Oversized acknowledgement")
                source.skip(source.buffer.size)
                count?.addAndGet(size.toLong())
                total.addAndGet(size.toLong())
            }else{
                var received=0L
                val buffer=okio.Buffer()
                while(true){
                    val n=source.read(buffer,65536)
                    if(n<0)break
                    buffer.clear()
                    received+=n
                    if(received>size)throw IOException("Unexpected test payload")
                    count?.addAndGet(n)
                    total.addAndGet(n)
                }
                if(received!=size.toLong())throw IOException("Incomplete download")
            }
        }
        return timing
    }
    // Resolve normally through Android. TLS still uses the original host.
    // A proxy controls its own route, so do not resolve its destination locally.
    internal suspend fun selectRoute():RouteChoice?=withContext(Dispatchers.IO) {
        checkLink()
        if(!cloud || base.proxySelector.select(java.net.URI(server)).any{it.type()!=java.net.Proxy.Type.DIRECT})
            return@withContext null
        val addresses=candidates(Dns.SYSTEM.lookup(server.toHttpUrl().host))
        val trials=addresses.mapIndexed { index,address->async {
            val family=if(address is java.net.Inet6Address)"IPv6" else "IPv4"
            val label=if(addresses.size>1 && addresses[0].javaClass==addresses[1].javaClass)
                "$family ${index+1}" else family
            if(addresses.size==1)return@async RouteTrial(label,null,null)
            val test=lane().newBuilder().dns(useAddress{address})
                .callTimeout(1600,TimeUnit.MILLISECONDS).build()
            try {
                exchange(test,0)
                val samples=List(3){
                    delay(60)
                    checkLink()
                    exchange(test,0)
                }
                RouteTrial(label,median(samples.map{(it.headers-it.sent)/1e6}),samples.last().edge)
            }catch(e:IOException){
                if(e is ServerBusy)throw e
                checkLink()
                RouteTrial(label,null,null)
            }finally{test.connectionPool.evictAll()}
        }}.awaitAll()
        val fastest=trials.singleOrNull()?:choose(trials)?:throw IOException("No usable test route")
        pinned=addresses[trials.indexOf(fastest)]
        edges.clear()
        RouteChoice(fastest.label,trials)
    }
    private fun probe():Double {
        checkLink()
        val timing=exchange(timer,0)
        if(timing.headers<=timing.sent)throw IOException("Invalid probe timing")
        return (timing.headers-timing.sent)/1e6
    }
    internal fun attempt():Double?=try{probe()}catch(e:IOException){
        if(e is ServerBusy)throw e
        checkLink()
        null
    }
    suspend fun previewRoute():Pair<Double,String?> = withContext(Dispatchers.IO) {
        try {
            selectRoute()
            probe()
            val times=List(5){ensureActive(); delay(100);probe()}
            median(times)!! to edges.firstOrNull()
        }finally{stop()}
    }
    suspend fun run(network:String,cell:Boolean,local:(suspend ()->RouterSample?)?=null):Result=withContext(Dispatchers.IO) {
        val start=System.nanoTime()
        try {
            emit(Live("Connecting"))
            val route=selectRoute()
            repeat(2){probe()}
            val home=local?.let { sample->async{sample()} }
            val rounds=if(gaming)24 else if(low)12 else 16
            val idle=mutableListOf<Double>()
            repeat(rounds) { i ->
                val ms=attempt()
                log.add(ms)
                if(ms!=null)idle.add(ms)
                emit(Live("Idle latency",progress=(i+1)*.16f/rounds,ping=ms,timing=log.map{it?:0.0},idleTiming=idle.toList(),gaps=log.indices.filter{log[it]==null}.toSet()))
                if(log.size-idle.size>rounds/4)throw IOException("Too few responses")
                delay(if(gaming)125 else 90)
            }
            val router=home?.await()
            val baseline=log.toList()
            val edge=edges.joinToString().ifEmpty{null}
            val ping=median(idle)!!
            emit(Live("Downloading",progress=.16f,ping=ping,timing=log.map{it?:0.0},idleTiming=idle,gaps=log.indices.filter{log[it]==null}.toSet()))
            val down=transfer(false,ping,null,idle)
            emit(Live("Uploading",progress=.58f,down=down.rate,ping=ping,bytes=total.get(),timing=log.map{it?:0.0},idleTiming=idle,gaps=log.indices.filter{log[it]==null}.toSet()))
            val up=transfer(true,ping,down.rate,idle)
            checkLink()
            Result(down,up,idle,total.get(),(System.nanoTime()-start)/1e9,server,network,cell,
                gaming=gaming,probeLog=log.toList(),lowData=low,idleLog=baseline,idleEdge=edge,route=route,router=router)
        } finally { stop() }
    }
    private suspend fun transfer(upload:Boolean,ping:Double,down:Double?,idle:List<Double>):Transfer=coroutineScope {
        checkLink()
        val profile=Profile(low,upload,cloud)
        val count=AtomicLong()
        val trace=mutableListOf<Double>()
        val probes=mutableListOf<Double?>()
        val warmBytes=(profile.workers*profile.warm).toLong()
        val allowance=profile.cap-warmBytes
        val budget=Budget(allowance.toInt())
        val block=if(upload)kotlin.random.Random.nextBytes(256_000) else null
        edges.clear()
        limited=false
        val sizes=lanes.map { client-> async {
            val timing=exchange(client,profile.warm,block)
            profile.next(profile.warm,System.nanoTime()-timing.sent,ping)
        }}.awaitAll()
        reconnects.set(0)
        val requests=java.util.concurrent.atomic.AtomicInteger()
        val active=java.util.concurrent.atomic.AtomicInteger()
        val closing=java.util.concurrent.atomic.AtomicBoolean()
        val start=System.nanoTime()
        val workers=lanes.mapIndexed { i,client -> async {
            var size=sizes[i]
            var end=start
            while(!closing.get() && System.nanoTime()-start<profile.maxSeconds*1_000_000_000L){
                ensureActive()
                val n=budget.reserve(size)
                if(n==0)break
                val t=System.nanoTime()
                active.incrementAndGet()
                try {
                    exchange(client,n,block,count)
                    end=System.nanoTime()
                    requests.incrementAndGet()
                } finally {active.decrementAndGet()}
                size=profile.next(n,end-t,ping)
            }
            end
        }}
        val monitor=launch {
            while(workers.any{it.isActive}){
                if(active.get()==0){delay(10);continue}
                val ms=attempt()
                ensureActive()
                if(active.get()>0){
                    probes.add(ms)
                    log.add(ms)
                }
                delay(if(gaming)100 else 125)
            }
        }
        val rates=mutableListOf<Double>()
        var last=start
        val chart=RateWindow(start)
        var nextCheck=500_000_000L
        do {
            delay(200)
            checkLink()
            val bytes=count.get()
            val now=System.nanoTime()
            val elapsed=now-start
            val rate=mbps(bytes,elapsed)
            if(elapsed>=nextCheck){
                rates.add(rate)
                nextCheck+=500_000_000L
                if(elapsed>=profile.minSeconds*1_000_000_000L && settled(rates))closing.set(true)
            }
            if(workers.none{it.isActive})break
            trace.add(chart.sample(now,bytes))
            last=now
            val fraction=max(bytes.toFloat()/allowance,elapsed/1e9f/profile.maxSeconds).coerceAtMost(1f)
            val samples=log.toList()
            emit(Live(if(upload)"Uploading" else "Downloading",rate,trace.toList(),
                (if(upload).58f else .16f)+.42f*fraction,down,ping,total.get(),samples.map{it?:0.0},idle,
                gaps=samples.indices.filter{samples[it]==null}.toSet()))
        }while(true)
        val end=workers.awaitAll().max()
        monitor.cancel()
        activeProbe?.cancel()
        monitor.join()
        val bytes=count.get()
        if(bytes<=0L || end<=start)throw IOException("Insufficient transfer data")
        if(end>last)trace.add(chart.sample(end,bytes))
        val stats=PhaseStats(probes.toList(),bytes,end-start,lanes.size,requests.get(),reconnects.get(),
            bytes==allowance,warmBytes,edges.toList(),limited)
        Transfer(mbps(bytes,end-start),trace,median(probes.filterNotNull().takeIf{it.size>=3}?:emptyList()),stats)
    }
}
