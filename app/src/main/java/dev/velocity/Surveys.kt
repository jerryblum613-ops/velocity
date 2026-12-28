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

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import okhttp3.*
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

@Composable fun Stability(server:String,reduced:Boolean) {
    val c=LocalContext.current
    val haptic=LocalHapticFeedback.current
    var active by remember { mutableStateOf(false) }
    var total by rememberSaveable { mutableIntStateOf(60) }
    var readings by remember { mutableStateOf(listOf<Double?>()) }
    var dns by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val client=remember { OkHttpClient.Builder().callTimeout(3,TimeUnit.SECONDS).followRedirects(false)
        .retryOnConnectionFailure(false).build() }
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_STOP && active) {
                active=false
                status="Paused by leaving the app. Start a new run to continue."
                client.dispatcher.cancelAll()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer);client.dispatcher.cancelAll() }
    }
    LaunchedEffect(active) {
        if(!active) return@LaunchedEffect
        val net=c.manager().activeNetwork
        if(net==null) {status="Offline. Connect to a network and try again.";active=false;return@LaunchedEffect}
        dns="Resolving example.com…"
        dns=try { lookup()?.ms() ?: "No response. Check Private DNS or internet access." }
            catch(e:CancellationException){throw e} catch(_:Exception){"Lookup unavailable"}
        repeat(total) {
            val t=System.nanoTime()
            if(c.manager().activeNetwork!=net) {
                status="Network changed. Run again for a consistent comparison."
                active=false
                return@LaunchedEffect
            }
            val value=withContext(Dispatchers.IO) {
                runCatching {
                    client.newCall(Request.Builder().url("$server/__down?bytes=0&r=$t")
                        .header("Cache-Control","no-store").build()).execute().use {
                        check(it.isSuccessful && it.body!!.byteStream().read()==-1)
                    }
                    (System.nanoTime()-t)/1e6
                }.getOrNull()
            }
            readings=readings+value
            if(it<total-1) delay((1000-(System.nanoTime()-t)/1000000).coerceAtLeast(0))
        }
        status="Complete"
        active=false
        if(!reduced) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val ok=readings.filterNotNull()
    val failed=readings.size-ok.size
    HeroNumber("Median response",median(ok)?.f()?:"—","ms")
    if(ok.isNotEmpty()) Graph(ok,"Successful HTTP probes in milliseconds")
    if(active) LinearProgressIndicator({readings.size.toFloat()/total},Modifier.fillMaxWidth())
    if(readings.isNotEmpty()) {
        Line("Responses","${ok.size} of ${readings.size}")
        if(ok.isNotEmpty()) Line("95th percentile",ok.sorted()[ceil(ok.size*.95).toInt()-1].ms())
        if(failed>0) Note("$failed HTTP probes failed. Check for interruptions or an unavailable server. This does not measure packet loss.")
    }
    if(status.isNotEmpty()) Note(status)
    if(!active) Chips(listOf("60 probes","180 probes","300 probes"),"$total probes") {
        total=it.substringBefore(' ').toInt();readings=emptyList();status="";dns=""
    }
    Spacer(Modifier.height(14.dp))
    Action(if(active)"Stop test" else "Test stability",active) {
        if(active) {client.dispatcher.cancelAll();status="Stopped"} else {readings=emptyList();status=""}
        active=!active
    }
    Spacer(Modifier.height(14.dp))
    Note("Keep this view open. One HTTP probe per second to ${server.removePrefix("https://")}. Slow responses can extend the test.")
    if(dns.isNotEmpty()) Line("DNS · example.com",dns)
}

@Composable fun Coverage(link:Link,signals:List<Double>,reduced:Boolean) {
    val haptic=LocalHapticFeedback.current
    val c=LocalContext.current
    val cm=c.manager()
    val wifi=link.kind=="Wi-Fi"
    val net=cm.activeNetwork
    val dbm=link.dbm.takeIf { wifi }
    var points by rememberSaveable(net?.networkHandle) { mutableStateOf(IntArray(24)) }
    var last by rememberSaveable(net?.networkHandle) { mutableIntStateOf(-1) }
    if(!wifi) {
        Heading("Connect to Wi-Fi")
        Note("Use a Wi-Fi connection to measure coverage. If a VPN hides the radio, Android may withhold signal information.")
        return
    }
    HeroNumber(link.quality(),dbm?.toString()?:"—","dBm")
    if(signals.isNotEmpty()) Graph(signals,"Signal in dBm")
    Heading("Coverage map")
    Note("Use this grid as a floor plan. Tap where you’re standing to record the current reading. Stay on this network. Values closer to zero are stronger.")
    Spacer(Modifier.height(12.dp))
    repeat(6) { row ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            repeat(4) { column ->
                val i=row*4+column
                val value=points[i]
                val color=if(value==0)panel else tint.copy(alpha=((value+105)/80f).coerceIn(.14f,.8f))
                Box(Modifier.weight(1f).height(54.dp).background(color,RoundedCornerShape(5.dp))
                    .then(if(last==i)Modifier.border(1.dp,tint,RoundedCornerShape(5.dp)) else Modifier)
                    .semantics {contentDescription="Row ${row+1}, column ${column+1}, "+if(value==0)"unmeasured" else "$value dBm"}
                    .clickable(enabled=dbm!=null,onClickLabel="Record here") {
                        if(dbm!=null && net==cm.activeNetwork) {
                            points=points.copyOf().also {it[i]=dbm}
                            last=i
                            if(!reduced) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },contentAlignment=Alignment.Center) {
                    Text(if(value==0)"·" else "$value",fontFamily=Display,
                        color=if(value!=0 && value>=-55)MaterialTheme.colorScheme.onPrimary else ink)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
    val measured=points.filter {it!=0}
    if(measured.isNotEmpty()) {
        Line("Range","${measured.min()} to ${measured.max()} dBm")
        if(measured.min() < -75) Note("Weak spots detected. Compare the same points with a closer access point or a lower frequency band.")
        Row {
            TextButton({points=IntArray(24);last=-1}) {Text("Clear map")}
            if(last>=0) TextButton({points=points.copyOf().also {it[last]=0};last=-1}) {Text("Remove last point")}
        }
    }
    Note("Session only. Samples update about once per second. Android may reuse a radio reading. Leaving this screen clears the map.")
    Fold("Wi-Fi details") { link.info.forEach { (k,v)->Line(k,v) } }
}
