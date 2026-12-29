package dev.velocity

import java.net.InetAddress
import org.junit.Assert.*
import org.junit.Test

class RouteTest {
    private val first=InetAddress.getByName("192.0.2.1")
    private val second=InetAddress.getByName("192.0.2.2")
    private val six=InetAddress.getByName("2001:db8::1")
    @Test fun preferFamilyDiversity(){
        assertEquals(listOf(first,six),candidates(listOf(first,first,second,six)))
        assertEquals(listOf(six,first),candidates(listOf(six,first,second)))
        assertEquals(listOf(first,second),candidates(listOf(first,second)))
        assertEquals(listOf(first),candidates(listOf(first,first)))
    }
    @Test fun skipBrokenRoutes(){
        val broken=RouteTrial("IPv6",null,null)
        val slower=RouteTrial("IPv4",48.0,"FRA")
        val faster=RouteTrial("IPv6",8.0,"TLV")
        assertEquals(faster,choose(listOf(slower,faster)))
        assertEquals(slower,choose(listOf(slower,broken)))
        assertNull(choose(listOf(broken)))
        assertEquals(slower,choose(listOf(slower,faster.copy(medianMs=48.0))))
    }
    @Test fun echoMustMatch(){
        val request=ByteArray(24){it.toByte()}.also{it[0]=8;it[1]=0}
        val response=request.clone().also{it[0]=0;it[4]=77}
        assertTrue(matchesReply(request,response,24))
        assertFalse(matchesReply(request,response,23))
        assertFalse(matchesReply(request,request,24))
        response[7]=55
        assertFalse(matchesReply(request,response,24))
        response[7]=request[7]
        response[10]=55
        assertFalse(matchesReply(request,response,24))
    }
    @Test fun distanceDoesNotEqualVariation(){
        val local=listOf(1.0,2.0,1.0,2.0,1.0,2.0)
        val far=local.map{it+80.0}
        assertEquals(typicalJitter(local),typicalJitter(far))
        assertNull(RouterSample(listOf(null,1.0,null)).jitter)
        val r=Result(Transfer(260.0,emptyList(),28.0),Transfer(102.0,emptyList(),30.0),
            local,1,1.0,EDGE,"Test",false,idleEdge="TLV",idleLog=local)
        val other=r.copy(idleEdge="FRA",router=RouterSample(local))
        assertFalse(r.sameEndpoint(other))
        assertEquals(r.score(),other.score())
        assertTrue(other.comparable(listOf(r.copy(time=r.time-1))).isEmpty())
        assertEquals(other,gson.fromJson(gson.toJson(other),Result::class.java))
    }
}
