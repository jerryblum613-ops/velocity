package dev.velocity

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.*

import android.Manifest
import android.net.DnsResolver
import android.os.CancellationSignal
import java.net.InetAddress
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.coroutines.resume

suspend fun lookup():Double?=withTimeoutOrNull(5000L) {
    suspendCancellableCoroutine { cont ->
        val cancel=CancellationSignal()
        cont.invokeOnCancellation { cancel.cancel() }
        val t=System.nanoTime()
        DnsResolver.getInstance().query(null,"example.com",DnsResolver.FLAG_NO_CACHE_LOOKUP,
            {it.run()},cancel,object:DnsResolver.Callback<List<InetAddress>> {
                override fun onAnswer(answer:List<InetAddress>,rcode:Int) {
                    cont.resume(if(rcode==0 && answer.isNotEmpty()) (System.nanoTime()-t)/1e6 else null)
                }
                override fun onError(error:DnsResolver.DnsException) {cont.resume(null)}
            })
    }
}
@Composable fun NetworkPage(link:Link,signals:List<Double>,changes:List<String>) {
    val context=LocalContext.current
    var message by remember(link.kind) { mutableStateOf("") }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        message=if(it.isNotEmpty() && it.values.all { granted -> granted }) "Access granted. Available fields refresh automatically." else "Restricted fields remain hidden. Testing still works."
    }
    val wifi=link.kind=="Wi-Fi"
    Identity(link)
    if(link.kind=="Offline") IssueLine(Problem.OFFLINE)
    else if(!link.validated) Note("Android hasn’t confirmed internet access. Check the connection or sign in to the network.")
    if(wifi || link.kind=="Cellular") {
        if(wifi) PairStats("Standard",link.info["Standard"]?:"—","Link rate",link.info["Link"]?:"—")
        else PairStats("Operator",link.info["Operator"]?:"—","Radio",link.info["Radio"]?:"—")
        if(link.dbm==null)Note("Signal unavailable")
        if(signals.isNotEmpty()) {
            Graph(signals,"Signal in dBm")
            Note("Range ${signals.min().toInt()} to ${signals.max().toInt()} dBm • closer to zero is stronger")
        }
        if(link.quality()=="Weak") Note(if(wifi)"Move closer to your access point and compare rooms." else "Compare reception near a window or outside.")

        Fold("Permission access") {
        Note(if(wifi)"Android may require precise location and Location services for the Wi-Fi name and cached channel width."
            else "Optional phone access can reveal radio type. Dual SIM and 5G non-standalone displays can differ.")
        TextButton({ request.launch(if(wifi) arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION)
            else arrayOf(Manifest.permission.READ_PHONE_STATE)) }) { Text(if(wifi)"Allow Wi-Fi details" else "Allow radio details") }
        if(message.isNotEmpty()) Note(message)
        if(message.startsWith("Restricted")) TextButton({
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:"+context.packageName)))
        }) { Text("Review app permissions",color=accentText) }
        }
    }
    if(changes.size>1) Line("Recent paths",changes.joinToString(" → "))
    if(link.kind!="Offline") PairStats("VPN",link.info["VPN"]?:"—","Path",link.kind)
    Fold("Connection details") {
        link.info.forEach { (k,v)->Line(k,v) }
        if(wifi) Note("Link rates describe the local radio. ISP identity is unavailable without an external lookup.")
    }
    Note("Stability in Test includes a DNS check and repeated HTTP probes.")
}
