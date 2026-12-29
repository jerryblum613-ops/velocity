package dev.velocity

import java.net.InetAddress
import java.net.Inet6Address

data class RouteTrial(val label:String, val medianMs:Double?, val edge:String?)
data class RouteChoice(val selected:String, val trials:List<RouteTrial>)

// Keep the system's preferred address first. Avoid repeating near-identical
// checks across all answers in a large DNS pool.
fun candidates(answers:List<InetAddress>):List<InetAddress> {
    val unique=answers.distinct()
    val first=unique.firstOrNull()?:return emptyList()
    val other=unique.firstOrNull{(it is Inet6Address)!=(first is Inet6Address)}
    return if(other!=null)listOf(first,other) else unique.take(2)
}
fun choose(trials:List<RouteTrial>)=trials.filter{it.medianMs?.let{ms->ms.isFinite() && ms>0}==true}
    .minByOrNull{it.medianMs!!}

fun Result.edgeSet()=(idleEdge?.split(", ").orEmpty()+down.stats?.edgeCodes.orEmpty()+
    up.stats?.edgeCodes.orEmpty()).toSet()
fun Result.sameEndpoint(other:Result)=server==other.server && timings?.adjusted==other.timings?.adjusted && edgeSet()==other.edgeSet() &&
    edgeSet().size<=1 && route?.selected?.substringBefore(" ")==other.route?.selected?.substringBefore(" ")

data class RouterSample(val times:List<Double?>) {
    val delay get()=median(times.filterNotNull().takeIf{it.size>=4}?:emptyList())
    val jitter get()=typicalJitter(times)
}

// Linux datagram ping sockets supply the identifier and checksum. Validate echo
// type, code, sequence and the complete random payload before accepting a reply.
internal fun matchesReply(request:ByteArray,reply:ByteArray,count:Int)=
    count==request.size && count>=16 && reply.size>=count &&
    reply[0].toInt()==0 && reply[1].toInt()==0 &&
    (6 until count).all{reply[it]==request[it]}
