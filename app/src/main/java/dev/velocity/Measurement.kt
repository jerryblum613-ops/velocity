package dev.velocity

import java.io.IOException
import kotlin.math.*

class ServerBusy(val status:Int):IOException("Server limit or unavailable ($status)")

// Keep gaps in chronological order. Never connect samples across a timeout.
fun changes(log:List<Double?>)=log.zipWithNext().mapNotNull { (a,b) ->
    if(a!=null && b!=null) abs(b-a) else null
}
fun typicalJitter(log:List<Double?>)=changes(log).takeIf{it.size>=3}?.let(::median)

data class PhaseStats(
    val probes:List<Double?>, val measuredBytes:Long, val durationNs:Long,
    val workers:Int, val requests:Int, val reconnects:Int, val capped:Boolean,
    val warmBytes:Long, val edgeCodes:List<String>, val limitAdvertised:Boolean,
    val steady:RateInterval?=null
) {
    val seconds get()=durationNs/1e9
    val short get()=seconds<2.0 || (steady==null && requests<workers*2)
    val jitter get()=typicalJitter(probes)
}

data class Profile(val quick:Boolean,val upload:Boolean,val cloud:Boolean,val libre:Boolean=false) {
    val workers=if(quick)2 else 4
    val cap=if(libre && !upload)(if(quick)5 else 366)*MIB else if(quick)6_000_000 else if(upload)192_000_000 else 384_000_000
    val warm=if(libre && !upload)MIB else if(quick)32_000 else if(upload)64_000 else 256_000
    val maxChunk=when {
        libre && upload -> MIB
        libre -> if(quick)2*MIB else 32*MIB
        quick -> if(upload)1_000_000 else (cap/workers-warm)
        !cloud -> 4_000_000
        upload -> 10_000_000
        else -> 50_000_000
    }
    fun chunk(size:Int)=if(libre && !upload)(size/MIB).coerceIn(1,maxChunk/MIB)*MIB else size
    fun firstChunk(headersToEndNs:Long,totalNs:Long,httpMs:Double):Int {
        if(upload)return next(warm,totalNs,httpMs)
        // A small warm transfer can arrive as a single buffered read.
        // Bound the resulting estimate, then resize from whole calls.
        val seconds=headersToEndNs.coerceAtLeast(1_000_000L)/1e9
        val predicted=(warm*(if(quick).32 else .75)/seconds).toInt()
        return predicted.coerceIn(32_000,if(quick)maxChunk else 4_000_000)
    }
    val minSeconds=if(quick)3 else 6
    val maxSeconds=if(quick)5 else 10
    // Increase the chunk as a lane ramps up. Keep time for the server ACK.
    fun next(size:Int,elapsedNs:Long,idleMs:Double):Int {
        val payloadMs=max(8.0,elapsedNs/1e6-idleMs)
        val target=if(quick)350 else 800
        return (size*(target/payloadMs).coerceIn(.25,4.0)).roundToInt().coerceIn(16_000,maxChunk)
    }
}

// Shared reservations prevent slow connections from stranding part of the allowance.
class Budget(bytes:Int) {
    private var left=bytes
    @Synchronized fun reserve(wanted:Int):Int {
        val n=min(wanted,left)
        left-=n
        return n
    }
}

fun settled(totals:List<Double>):Boolean {
    if(totals.size<4)return false
    val recent=totals.takeLast(4)
    return recent.min()>0 && recent.max()<=recent.min()*1.12
}

// Trailing one-second chart average. Do not extrapolate the final few milliseconds.
class RateWindow(start:Long) {
    private val snapshots=ArrayDeque<Pair<Long,Long>>().apply{add(start to 0L)}
    fun sample(now:Long,bytes:Long):Double {
        while(snapshots.size>1 && now-snapshots[1].first>=1_000_000_000L)snapshots.removeFirst()
        val (then,prior)=snapshots.first()
        snapshots.add(now to bytes)
        return mbps(bytes-prior,now-then)
    }
}
