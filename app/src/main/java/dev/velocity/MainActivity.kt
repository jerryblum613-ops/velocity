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
import androidx.compose.ui.semantics.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.*

import android.os.Bundle
import androidx.activity.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

class MainActivity:ComponentActivity() {
    private val home=mutableIntStateOf(0)
    override fun onNewIntent(intent:android.content.Intent) {
        super.onNewIntent(intent)
        home.intValue++
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        setContent { Velocity(viewModel(),home.intValue) }
    }
    override fun onStop() {
        if(!isChangingConfigurations) androidx.lifecycle.ViewModelProvider(this)[Model::class.java].cancel()
        super.onStop()
    }
}

@Composable fun Velocity(model:Model,home:Int) {
    val context=LocalContext.current
    val prefs=model.prefs
    fun pref(key:String,default:String)=mutableStateOf(prefs.getString(key,default)!!)
    var theme by remember { pref("theme","OLED") }
    var unit by remember { pref("unit","Mbps") }
    var server by remember { pref("server",EDGE) }
    var low by remember { mutableStateOf(prefs.getBoolean("low",false)) }
    var reduced by remember { mutableStateOf(prefs.getBoolean("motion",false)) }
    var save by remember { mutableStateOf(prefs.getBoolean("save",true)) }
    var monitor by remember { mutableStateOf(prefs.getBoolean("monitor",false)) }
    LaunchedEffect(theme,unit,server,low,reduced,save,monitor) {
        prefs.edit().putString("theme",theme).putString("unit",unit).putString("server",server)
            .putBoolean("low",low).putBoolean("motion",reduced).putBoolean("save",save)
            .putBoolean("monitor",monitor).apply()
    }
    val dark=theme=="OLED" || (theme=="Dynamic" && isSystemInDarkTheme())
    val colors=when(theme) {
        "Dynamic"->if(dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        "Light"->lightColorScheme(primary=Color(0xff0059cb),background=Color(0xfff7f9fe),surfaceContainer=Color(0xffe9eff9))
        else->darkColorScheme(primary=Color(0xff62dfff),background=Color.Black,surface=Color.Black,
            surfaceContainer=Color(0xff0e151f),onSurface=Color(0xfff4f8ff),onSurfaceVariant=Color(0xffa1afc2))
    }
    SideEffect {
        val window=(context as? android.app.Activity)?.window
        if(window!=null) androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
            isAppearanceLightStatusBars=!dark
            isAppearanceLightNavigationBars=!dark
        }
    }
    var tab by rememberSaveable(home) { mutableIntStateOf(0) }
    var link by remember { mutableStateOf(Link()) }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var signals by remember { mutableStateOf(listOf<Double>()) }
    var changes by remember { mutableStateOf(listOf<String>()) }
    var walking by rememberSaveable { mutableStateOf(false) }
    val running by model.running.collectAsState()
    val result by model.result.collectAsState()
    val live by model.live.collectAsState()
    val history by model.results.collectAsState()
    val haptics=LocalHapticFeedback.current
    LaunchedEffect(tab,monitor,walking,lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while(isActive) {
                val fresh=withContext(Dispatchers.IO) { runCatching { context.link() }.getOrDefault(Link()) }
                if(fresh.name!=link.name || fresh.kind!=link.kind) signals=emptyList()
                link=fresh
                val radio=fresh.info["Radio"] ?: fresh.kind
                if(changes.lastOrNull()!=radio) changes=(changes+radio).takeLast(8)
                if(tab==1 || monitor) fresh.dbm?.let { signals=(signals+it.toDouble()).takeLast(120) }
                delay(if(tab==1 && walking) 1000L else if(tab==1 || monitor) 3000L else 8000L)
            }
        }
    }
    LaunchedEffect(result) { if(result!=null && !reduced) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    val tabs=listOf("Speed Test","Network","History","Settings")
    BackHandler(tab!=0) { tab=0 }
    val scrolls=List(4) { rememberScrollState() }
    val scope=rememberCoroutineScope()
    MaterialTheme(colorScheme=colors) {
        CompositionLocalProvider(Units provides unit) {
            Scaffold(bottomBar={
                NavigationBar(containerColor=colors.background) {
                    tabs.forEachIndexed { i,title ->
                        NavigationBarItem(tab==i,{ tab=i },{Mark(i,if(tab==i)tint else muted)},
                            label={Text(title,fontSize=12.sp)},colors=NavigationBarItemDefaults.colors(indicatorColor=panel))
                    }
                }
            }) { insets ->
                Column(Modifier.padding(insets).fillMaxSize().wrapContentWidth().widthIn(max=800.dp)
                    .fillMaxWidth().verticalScroll(scrolls[tab]).padding(horizontal=20.dp).padding(bottom=24.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical=16.dp),verticalAlignment=Alignment.CenterVertically) {
                        Mark(4,tint)
                        Spacer(Modifier.width(9.dp))
                        Text(if(tab==0)"Velocity" else tabs[tab],fontSize=26.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
                        Spacer(Modifier.weight(1f))
                        Text("●  "+link.kind,color=if(link.validated)tint else muted,fontSize=14.sp)
                    }
                    when(tab) {
                        0->{
                            BoxWithConstraints {
                                val wide=maxWidth>=610.dp
                                val dial:@Composable ()->Unit={Gauge(live,reduced)}
                                val controls:@Composable ()->Unit={
                                    Column {
                                        Readings(live.down?:live.rate,result?.up?.rate?:live.rate.takeIf { live.phase=="Uploading" })
                                        Spacer(Modifier.height(14.dp))
                                        Button({
                                            if(running) model.cancel() else {
                                                if(!reduced) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                model.start(server,low,save)
                                            }
                                        },Modifier.fillMaxWidth().heightIn(min=62.dp),colors=ButtonDefaults.buttonColors(
                                            containerColor=if(running)panel else Color(0xff1061e8),contentColor=if(running)ink else Color.White)) {
                                            Text(if(running)"Stop test" else if(result!=null)"Test again" else "Start Test",
                                                fontWeight=FontWeight.SemiBold,fontSize=20.sp)
                                        }
                                    }
                                }
                                if(wide) Row(verticalAlignment=Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)){dial()};Box(Modifier.weight(1f)){controls()}
                                } else Column {dial();controls()}
                            }
                            if(running) {
                                LinearProgressIndicator({live.progress},Modifier.fillMaxWidth().padding(top=14.dp))
                                Line("Idle latency",live.ping.ms())
                                Graph(live.trace,"Transfer Mbps")
                                Note("${(live.bytes/1e6).f()} MB payload")
                            } else if(result!=null) Details(result!!)
                            else {
                                if(live.phase!="Ready") Text(live.phase,color=tint,modifier=Modifier.padding(top=12.dp))
                                Line("Connection",link.name)
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Note("Up to ${if(low)12 else 192} MB + overhead")
                                    Spacer(Modifier.weight(1f))
                                    TextButton({tab=3}) { Text(if(low)"Low data" else "Standard") }
                                }
                                Server(server) {server=it}
                            }
                        }
                        1->NetworkPage(link,signals,changes,walking,{walking=it;signals=emptyList()},server,running)
                        2->History(history)
                        3->{
                            Heading("Appearance")
                            Chips(listOf("OLED","Light","Dynamic"),theme){theme=it}
                            Heading("Speed units")
                            Chips(listOf("Mbps","MB/s","Gbps"),unit){unit=it}
                            Toggle("Reduce motion & haptics",reduced){reduced=it}
                            Toggle("Low data • 12 MB payload",low){low=it}
                            Toggle("Monitor signal while open",monitor){monitor=it}
                            Server(server){server=it}
                            Heading("Privacy")
                            Toggle("Save results on this device",save){save=it}
                            Note("History includes visible network names. Exports include these names. Shared images omit them. Tests send random data to the selected server, which sees your IP address. Cloudflare may collect measurements. No analytics SDK or background monitoring.")
                            var confirm by remember { mutableStateOf(false) }
                            TextButton({confirm=true}) { Text("Clear saved results") }
                            if(confirm) AlertDialog({confirm=false},title={Text("Erase all saved tests?")},
                                confirmButton={TextButton({model.clear();confirm=false}){Text("Erase")}},
                                dismissButton={TextButton({confirm=false}){Text("Cancel")}})
                            Calculator(result?.down?.rate?:history.firstOrNull()?.down?.rate)
                            Note("Velocity  1.0.0   /   Android 12+")
                        }
                    }
                }
            }
        }
    }
}
@Composable fun Toggle(title:String,on:Boolean,change:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f))
        Switch(on,change,Modifier.semantics { contentDescription=title })
    }
}
@Composable fun Server(server:String,select:(String)->Unit) {
    var custom by remember(server) { mutableStateOf(server!=EDGE) }
    var draft by rememberSaveable { mutableStateOf(if(server==EDGE) "" else server) }
    Heading("Test server")
    Chips(listOf("Automatic","Custom"),if(custom)"Custom" else "Automatic") {
        custom=it=="Custom"
        if(!custom) select(EDGE)
    }
    Note(if(server==EDGE) "Cloudflare • automatic edge routing" else server)
    if(custom) {
        OutlinedTextField(draft,{draft=it},label={Text("Authorized HTTPS origin")},singleLine=true)
        val valid=runCatching { endpoint(draft) }.getOrNull()
        TextButton({valid?.let(select)},enabled=valid!=null) { Text("Use compatible server") }
    }
}
