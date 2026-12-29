package dev.velocity

// Cloudflare's speed test reports either the whole request processing time
// or its named stages. Never add both, guessed overhead, or TCP statistics.
private val durationField=Regex("""(?i)^(cfReq(?:uest)?Dur(?:ation)?|cfSpeed[a-z]*)\s*;\s*dur=([0-9]+(?:\.[0-9]+)?)\s*(?:;.*)?$""")
fun processingMs(headers:List<String>,elapsedMs:Double):Double? {
    val stages=mutableMapOf<String,Double>()
    for(header in headers)for(entry in header.split(',')){
        val groups=durationField.matchEntire(entry.trim())?.groupValues?:continue
        val name=groups[1].lowercase().let{if(it.startsWith("cfreq"))"total" else it}
        val value=groups[2].toDoubleOrNull()?:return null
        if(stages.put(name,value)!=null)return null
    }
    if(stages.isEmpty())return null
    return (stages["total"]?:stages.values.sum()).takeIf{it>=0 && it<elapsedMs}
}

data class ProbeTiming(val httpMs:Double,val processingMs:Double?) {
    val estimate get()=httpMs-(processingMs?:0.0)
}

data class ProbeSeries(val readings:List<ProbeTiming?>){
    val adjusted get()=readings.any{it!=null} && readings.all{it==null || it.processingMs!=null}
    fun values():List<Double?> {
        val useEstimate=adjusted
        return readings.map { if(useEstimate)it?.estimate else it?.httpMs }
    }
}

// End the sustained interval when the first worker runs out of budget or
// scheduling stops. Never choose the best portion of a throughput graph.
data class Cut(val bytes:Long,val ns:Long)
data class RateInterval(val from:Cut,val until:Cut) {
    val bytes get()=until.bytes-from.bytes
    val nanos get()=until.ns-from.ns
    val rate get()=mbps(bytes,nanos)
}
fun steadyInterval(from:Cut?,until:Cut?,bytes:Long,durationNs:Long):RateInterval? {
    if(from==null || until==null || from.ns<1_000_000_000L || until.ns>durationNs ||
        until.ns-from.ns<2_000_000_000L || from.bytes<0 || until.bytes>bytes ||
        until.bytes<=from.bytes)return null
    return RateInterval(from,until)
}
