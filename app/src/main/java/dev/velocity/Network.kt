@file:Suppress("DEPRECATION")
package dev.velocity

import android.content.Context
import android.net.*
import android.net.wifi.*
import android.telephony.*
import java.net.*

data class Link(val kind:String="Offline",val name:String=kind,val dbm:Int?=null,
                val info:Map<String,String> = emptyMap(),val validated:Boolean=false,val unmetered:Boolean=false){
    val preferFull get()=unmetered && kind in listOf("Wi-Fi","Ethernet")
}

fun Context.manager()=getSystemService(ConnectivityManager::class.java)!!
fun Context.link():Link {
    val cm=manager()
    val net=cm.activeNetwork ?: return Link()
    val caps=cm.getNetworkCapabilities(net) ?: return Link()
    val lp=cm.getLinkProperties(net)
    val kind=when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)->"VPN"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)->"Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)->"Cellular"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)->"Ethernet"
        else->"Other"
    }
    val data=linkedMapOf<String,String>()
    var name=kind
    var signal:Int?=null
    if(kind=="Wi-Fi") {
        val wifi=applicationContext.getSystemService(WifiManager::class.java)
        val w=runCatching { wifi?.connectionInfo }.getOrNull()
        if(w!=null) {
            name=w.ssid?.trim('"')?.takeUnless { it==WifiManager.UNKNOWN_SSID } ?: kind
            data["Network"]=if(name==kind) "Hidden by Android" else name
            signal=w.rssi.takeIf { it in -126..-1 }
            val f=w.frequency
            val band=when(f) {
                in 2400..2500 -> "2.4 GHz"
                in 4900..5924 -> "5 GHz"
                in 5925..7125 -> "6 GHz"
                else -> null
            }
            if(band!=null) data["Band"]="$band · $f MHz"
            data["Standard"]=when(w.wifiStandard) {
                1->"Legacy"; 4->"Wi-Fi 4"; 5->"Wi-Fi 5"; 6->if(band=="6 GHz") "Wi-Fi 6E" else "Wi-Fi 6"
                8->"Wi-Fi 7"; else->"Unavailable"
            }
            listOf("Link" to w.linkSpeed,"Transmit" to w.txLinkSpeedMbps,"Receive" to w.rxLinkSpeedMbps)
                .forEach { (k,v)-> if(v>0) data[k]="$v Mbps" }
            ScanResult.convertFrequencyMhzToChannelIfSupported(f).takeIf { it>0 }?.let { data["Channel"]="$it" }
            data["Security"]=mapOf(0 to "Open",1 to "WEP",2 to "WPA PSK",3 to "Enterprise",
                4 to "WPA3 SAE",5 to "WPA3 Enterprise",6 to "Enhanced open")[w.currentSecurityType] ?: "Unavailable"
            if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED) try { wifi?.scanResults?.firstOrNull { it.BSSID==w.bssid && it.frequency==f } } catch (_: SecurityException) { null }
                ?.let { data["Last scan width"]=listOf("20","40","80","160","80+80","320")
                    .getOrNull(it.channelWidth)?.plus(" MHz") ?: "Unavailable" }
        }
    }
    if(kind=="Cellular") {
        val tel=getSystemService(TelephonyManager::class.java)
        name=runCatching { tel?.networkOperatorName }.getOrNull()?.takeIf { it.isNotBlank() } ?: kind
        data["Operator"]=name
        val type=if(checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)==android.content.pm.PackageManager.PERMISSION_GRANTED) try { tel?.dataNetworkType } catch (_: SecurityException) { null } else null
        data["Radio"]=when(type) {
            20->"5G NR";13->"4G LTE";3,8,9,10,15->"3G";1,2->"2G";else->"Unavailable"
        }
        val cells=runCatching { tel?.signalStrength?.cellSignalStrengths }.getOrNull().orEmpty()
        val cell=cells.firstOrNull { if(type==20) it is CellSignalStrengthNr else it is CellSignalStrengthLte }
            ?: cells.firstOrNull()
        signal=cell?.dbm?.takeIf { it in -160..-1 }
        fun metric(label:String,v:Int,unit:String="dB") { if(v!=Int.MAX_VALUE) data[label]="$v $unit" }
        when(cell) {
            is CellSignalStrengthNr -> {
                metric("SS RSRP",cell.ssRsrp,"dBm"); metric("SS RSRQ",cell.ssRsrq); metric("SS SINR",cell.ssSinr)
            }
            is CellSignalStrengthLte -> {
                metric("RSRP",cell.rsrp,"dBm"); metric("RSRQ",cell.rsrq); metric("RSSNR",cell.rssnr)
            }
        }
    }
    data["VPN"]=if(kind=="VPN") "Active" else "Not detected"
    lp?.let { p ->
        val addresses=p.linkAddresses.map { it.address }
        for(v in listOf(4,6)) data["Local IPv$v"]=addresses.filter { (it is Inet4Address)==(v==4) }
            .joinToString("\n") { it.hostAddress.orEmpty() }.ifEmpty { "Unavailable" }
        data["Gateway"]=p.routes.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress ?: "Unavailable"
        data["DNS"]=p.dnsServers.joinToString("\n") { it.hostAddress.orEmpty() }.ifEmpty { "Unavailable" }
    }
    return Link(kind,name,signal,data,caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
}

fun Link.quality():String {
    val value=dbm ?: return "Signal unavailable"
    val reference=if(kind=="Wi-Fi") -67 else -95
    return when {
        value>=reference -> "Strong"
        value>=reference-10 -> "Fair"
        else -> "Weak"
    }
}
