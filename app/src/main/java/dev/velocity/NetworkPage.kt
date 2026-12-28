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
@Composable fun NetworkPage(link:Link,signals:List<Double>,changes:List<String>,walking:Boolean,
                            walk:(Boolean)->Unit,server:String,running:Boolean) {
    var message by remember { mutableStateOf("") }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        message=if(it.values.all { granted -> granted }) "Updating details…" else "Restricted fields remain hidden. Testing still works."
    }
    val wifi=link.kind=="Wi-Fi"
    Heading(link.name)
    if(!link.validated) Note("Android hasn’t confirmed internet access. Check the connection or sign in to the network.")
    if(wifi || link.kind=="Cellular") {
        Line(link.quality(),link.dbm?.let { "$it dBm" } ?: "Unavailable")
        if(signals.isNotEmpty()) {
            Graph(signals,"Signal in dBm")
            Note("Range ${signals.min().toInt()} to ${signals.max().toInt()} dBm • closer to zero is stronger")
        }
        if(link.quality()=="Weak") Note(if(wifi)"Move closer to your access point and compare rooms." else "Compare reception near a window or outside.")
        Toggle("Walk test • sample every second",walking,walk)
        Note(if(wifi)"Android may require precise location and Location services for the Wi-Fi name and cached channel width."
            else "Optional phone access can reveal radio type. Dual SIM and 5G non-standalone displays can differ.")
        TextButton({ request.launch(if(wifi) arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION)
            else arrayOf(Manifest.permission.READ_PHONE_STATE)) }) { Text(if(wifi)"Allow Wi-Fi details" else "Allow radio details") }
        if(message.isNotEmpty()) Note(message)
    }
    if(changes.size>1) Line("Recent paths",changes.joinToString(" → "))
    Heading("Diagnostics")
    var mode by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    var samples by remember { mutableStateOf(listOf<Double>()) }
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP) mode=0
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(mode,running) {
        if(running) {mode=0;return@LaunchedEffect}
        if(mode==0) return@LaunchedEffect
        samples=emptyList()
        status="Checking…"
        if(mode==1) {
            val latency=runCatching { lookup() }.getOrNull()
            status=if(latency==null)"Lookup failed. Check internet access and Private DNS settings." else "example.com • "+latency.ms()
        } else {
            val http=OkHttpClient.Builder().callTimeout(3,java.util.concurrent.TimeUnit.SECONDS).build()
            var failures=0
            repeat(20) { i->
                val value=withContext(Dispatchers.IO) {
                    runCatching {
                        val t=System.nanoTime()
                        http.newCall(Request.Builder().url("$server/__down?bytes=0&r=$t").header("Cache-Control","no-cache").build())
                            .execute().use { check(it.isSuccessful) }
                        (System.nanoTime()-t)/1e6
                    }.getOrNull()
                }
                if(value==null) failures++ else samples=samples+value
                status="${i+1}/20 probes • $failures failed • median ${median(samples).ms()}"
                delay(1000)
            }
            if(failures>0) status+=". Check for interruptions or server unavailability."
        }
        mode=0
    }
    if(mode==0) Row {
        TextButton({mode=1},enabled=!running) { Text("DNS latency") }
        TextButton({mode=2},enabled=!running) { Text("Test stability") }
    } else TextButton({mode=0;status="Stopped"}) { Text("Stop diagnostic") }
    Note(status.ifEmpty { "Run a DNS lookup or 20 HTTP probes to the selected test server." })
    if(samples.isNotEmpty()) Graph(samples,"HTTP latency in milliseconds")
    Heading("Connection details")
    link.info.forEach { (k,v)->Line(k,v) }
    if(wifi) Note("Link rates describe the local radio. ISP identity is unavailable without an external lookup.")
}
