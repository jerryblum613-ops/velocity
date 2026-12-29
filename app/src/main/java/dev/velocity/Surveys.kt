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
    val completion=VelocityHaptics.complete()
    var active by remember { mutableStateOf(false) }
    var total by rememberSaveable { mutableIntStateOf(60) }
    var readings by remember { mutableStateOf(listOf<Double?>()) }
    var dns by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(active) {
        if(active) {
            val started=android.os.SystemClock.elapsedRealtime()
            while(isActive){
                elapsed=(android.os.SystemClock.elapsedRealtime()-started)/1000
                delay(500)
            }
        }
    }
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
        withContext(Dispatchers.IO){cacheReliability(c,readings)}
        status=when {
            readings.all {it==null}->"No server replies. Check internet access or try a different server."
            readings.any {it==null}->"Some probes failed. Repeat on another connection to narrow down the cause."
            else->"All $total probes returned a response."
        }
        active=false
        if(!reduced) completion()
    }
    val failed=readings.count {it==null}
    if(!active && readings.size==total){
        ScoreCard(remember(readings){stabilityScore(readings)},total.toLong())
        Note("Timing and replies only. Run Speed to include throughput and busy latency.")
        Space(10)
    }
    StabilityScope(readings,total,elapsed,ready=!active && readings.isEmpty())
    if(failed>0) Note("Check for interruptions or an unavailable server. Failed HTTP probes do not measure packet loss.")
    if(status.isNotEmpty()) Note(status)
    if(!active) Chips(listOf("60 probes","180 probes","300 probes"),"$total probes") {
        elapsed=0;total=it.substringBefore(' ').toInt();readings=emptyList();status="";dns=""
    }
    Spacer(Modifier.height(14.dp))
    Action(if(active)"Stop test" else "Test stability",active) {
        if(active) {client.dispatcher.cancelAll();status="Stopped"} else {readings=emptyList();status=""}
        active=!active
    }
    Spacer(Modifier.height(14.dp))
    Note("Stay here while we check about once a second. Slow replies can extend the test.")
    if(dns.isNotEmpty()) Line("DNS · example.com",dns)
}

@Composable fun Coverage(link:Link,signals:List<Double>,reduced:Boolean) {
    val c=LocalContext.current
    val cm=c.manager()
    val wifi=link.kind=="Wi-Fi"
    val net=cm.activeNetwork
    val dbm=link.dbm.takeIf { wifi }
    val grid=rememberSaveable(net?.networkHandle) { mutableStateOf(IntArray(24)) }
    var last by rememberSaveable(net?.networkHandle) { mutableIntStateOf(-1) }
    if(!wifi) {
        EmptyArt(true)
        Tech("WI-FI  /  DISCONNECTED")
        Text("Connect to Wi-Fi",fontFamily=Display,fontSize=33.sp,letterSpacing=(-1.3).sp)
        Space(12)
        Note("Join a Wi-Fi network to find the best spots at home. A VPN may hide signal details.")
        Space(24)
        Action("Open Wi-Fi settings") {
            c.startActivity(android.content.Intent(android.provider.Settings.ACTION_WIFI_SETTINGS))
        }
        return
    }
    CoverageHero(link)
    PairStats("Generation",link.info["Standard"]?:"—","Channel",link.info["Channel"]?:"—")
    Tech(link.info["Band"]?:"Band unavailable")
    Space(10)
    if(signals.isNotEmpty()) VelocityInteractiveChart(signals,"Signal in dBm",blue,height=105)
    Rule()
    key(net?.networkHandle,link.name){ RoomSurvey(dbm){net==cm.activeNetwork} }
    VelocityWidget("Manual signal grid"){
        MapGrid(grid,dbm,last,{last=it}) { net==cm.activeNetwork }
    }
    VelocityWidget("Wi-Fi details") {
        Note("dBm measures received power. A drop of 10 dB means one tenth the power. Channel and band describe which frequencies carry your connection.")
        link.info.forEach { (k,v)->Line(k,v) }
    }
}
@Composable fun MapGrid(grid:MutableState<IntArray>,dbm:Int?,last:Int,setLast:(Int)->Unit,samePath:()->Boolean) {
    var points by grid
    val tap=pulse()
    Heading("Coverage map")
    Note("Choose your own grid positions. Tap where you’re standing to record the current reading. Stay on this network. Values closer to zero are stronger.")
    Spacer(Modifier.height(12.dp))
    repeat(6) { row ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            repeat(4) { column ->
                val i=row*4+column
                val value=points[i]
                val color=if(value==0)panel else androidx.compose.ui.graphics.lerp(panel,tint,((value+90)/52f).coerceIn(.06f,1f))
                Box(Modifier.weight(1f).height(54.dp).background(color,RoundedCornerShape(5.dp))
                    .then(if(last==i)Modifier.border(1.dp,tint,RoundedCornerShape(5.dp)) else Modifier)
                    .semantics {contentDescription="Row ${row+1}, column ${column+1}, "+if(value==0)"unmeasured" else "$value dBm"}
                    .clickable(enabled=dbm!=null,onClickLabel="Record here") {
                        if(dbm!=null && samePath()) {
                            points=points.copyOf().also {it[i]=dbm}
                            setLast(i);tap()
                        }
                    },contentAlignment=Alignment.Center) {
                    Text(if(value==0)"·" else "$value",fontFamily=Display,
                        color=if(value!=0 && LocalNight.current && value>=-55) Carbon else ink)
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
            TextButton({points=IntArray(24);setLast(-1)}) {Text("Clear map")}
            if(last>=0) TextButton({points=points.copyOf().also {it[last]=0};setLast(-1)}) {Text("Remove last point")}
        }
    }
    Note("Session only. Samples update about once per second. Android may reuse a radio reading. Leaving this screen clears the map.")
}
