package dev.velocity

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.system.Os
import android.system.OsConstants.*
import android.system.StructTimeval
import kotlinx.coroutines.*
import java.net.Inet4Address
import kotlin.random.Random

// Only the active Wi-Fi default gateway. Never infer the address from a subnet,
// contact arbitrary hosts, fall back to TCP, or treat blocked echo as packet loss.
internal suspend fun routerSample(cm:ConnectivityManager,net:Network):RouterSample?=withContext(Dispatchers.IO) {
    try {
        val caps=cm.getNetworkCapabilities(net)?:return@withContext null
        if(!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return@withContext null
        val address=cm.getLinkProperties(net)?.routes?.firstOrNull{
            it.isDefaultRoute && it.gateway is Inet4Address
        }?.gateway?:return@withContext null
        val fd=Os.socket(AF_INET,SOCK_DGRAM,IPPROTO_ICMP)
        try {
            net.bindSocket(fd)
            Os.connect(fd,address,0)
            Os.setsockoptTimeval(fd,SOL_SOCKET,SO_RCVTIMEO,StructTimeval.fromMillis(180))
            val response=ByteArray(64)
            val times=mutableListOf<Double?>()
            for(seq in 0..8){
                ensureActive()
                if(cm.activeNetwork!=net)return@withContext null
                val packet=ByteArray(24)
                packet[0]=8
                packet[7]=seq.toByte()
                Random.nextBytes(packet,8,packet.size)
                val start=System.nanoTime()
                val ms=try{
                    if(Os.write(fd,packet,0,packet.size)!=packet.size)return@withContext null
                    val count=Os.read(fd,response,0,response.size)
                    val elapsed=System.nanoTime()-start
                    if(matchesReply(packet,response,count))elapsed/1e6 else null
                }catch(e:android.system.ErrnoException){
                    if(e.errno!=EAGAIN)throw e
                    null
                }
                if(seq>0)times.add(ms)
                if(seq==2 && times.all{it==null})return@withContext null
                if(seq<8)delay(75)
            }
            RouterSample(times).takeIf{it.delay!=null}
        }finally{Os.close(fd)}
    } catch(e:CancellationException){throw e}
      catch(_:Exception){null}
}
