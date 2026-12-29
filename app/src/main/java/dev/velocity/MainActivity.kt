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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.selection.toggleable
import kotlinx.coroutines.flow.drop
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.selection.selectable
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
    var theme by remember { mutableStateOf(prefs.getString("theme","Dark")!!.replace("OLED","Dark")) }
    var unit by remember { pref("unit","Mbps") }
    var server by remember { pref("server",EDGE) }
    var link by remember { mutableStateOf(Link("Checking")) }
    // Keep metered choices separate so a home Wi-Fi preference never opts a mobile line into Full.
    val profileKey=if(link.preferFull)"quick_home" else "quick_limited"
    var low by remember(profileKey){mutableStateOf(prefs.getBoolean(profileKey,!link.preferFull))}
    val changeProfile:(Boolean)->Unit={quick->
        low=quick
        prefs.edit().putBoolean(profileKey,quick).apply()
    }
    var reduced by remember { mutableStateOf(prefs.getBoolean("motion",false)) }
    var save by remember { mutableStateOf(prefs.getBoolean("save",true)) }
    var monitor by remember { mutableStateOf(prefs.getBoolean("monitor",false)) }
    LaunchedEffect(theme,unit,server,low,reduced,save,monitor) {
        prefs.edit().putString("theme",theme).putString("unit",unit).putString("server",server)
            .putBoolean("motion",reduced).putBoolean("save",save)
            .putBoolean("monitor",monitor).apply()
    }
    val dark=theme=="Dark" || (theme=="Dynamic" && isSystemInDarkTheme())
    val off=systemReduced() || reduced
    val colors=animatedPalette(palette(theme),off)
    LaunchedEffect(context,dark) {
        val window=(context as? android.app.Activity)?.window
        if(window!=null) androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
            isAppearanceLightStatusBars=!dark
            isAppearanceLightNavigationBars=!dark
        }
    }
    var tab by rememberSaveable(home) { mutableIntStateOf(0) }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var signals by remember { mutableStateOf(listOf<Double>()) }
    var changes by remember { mutableStateOf(listOf<String>()) }
    var mode by rememberSaveable(home) { mutableStateOf("Speed") }
    val walking=tab==0 && mode=="Wi-Fi"
    val running by model.running.collectAsStateWithLifecycle()
    val result by model.result.collectAsStateWithLifecycle()
    val completion=VelocityHaptics.complete(off)
    val tick=VelocityHaptics.tick(off)
    val snackbar=remember {SnackbarHostState()}
    val scope=rememberCoroutineScope()
    ObserveConnection(tab,walking,monitor,model) { fresh ->
        if(fresh.name!=link.name || fresh.kind!=link.kind) signals=emptyList()
        link=fresh
        val radio=fresh.info["Radio"] ?: fresh.kind
        if(changes.lastOrNull()!=radio) changes=(changes+radio).takeLast(8)
        if(tab==1 || monitor || walking) fresh.dbm?.let { signals=(signals+it.toDouble()).takeLast(120) }
    }
    LaunchedEffect(model) {
        launch {model.result.drop(1).collect { if(it!=null) completion() }}
        model.notice.collect { if(it.isNotEmpty()){snackbar.showSnackbar(it);model.notice.compareAndSet(it,"")} }
    }
    LaunchedEffect(home) {if(running) mode=if(model.gaming.value)"Gaming" else "Speed"}
    val scrolls=List(4) { rememberScrollState() }
    fun top(i:Int){scope.launch { if(off)scrolls[i].scrollTo(0) else scrolls[i].animateScrollTo(0) }}
    BackHandler(tab!=0 || running || result!=null || mode!="Speed" || scrolls[0].value>0) {
        when {
            tab!=0 -> tab=0
            running -> model.cancel()
            scrolls[0].value>0 -> top(0)
            result!=null && mode in modes.take(2) -> {model.result.value=null;model.live.value=Live()}
            else -> mode="Speed"
        }
    }

    MaterialTheme(colorScheme=colors) {
        CompositionLocalProvider(LocalUnits provides unit,LocalMotionOff provides off,LocalNight provides dark) {
            Scaffold(snackbarHost={SnackbarHost(snackbar)},bottomBar={ Dock(tab){if(tab==it)top(it);tab=it} }) { insets ->
                val previous=remember {mutableIntStateOf(tab)}
                val direction=remember(tab){(tab-previous.intValue).coerceIn(-1,1)}
                SideEffect {previous.intValue=tab}
                val enter=remember(tab,off){Animatable(if(off)1f else .8f)}
                LaunchedEffect(enter){enter.animateTo(1f,tween(170))}
                Column(Modifier.padding(insets).fillMaxSize().wrapContentWidth().widthIn(max=850.dp)
                    .fillMaxWidth().verticalScroll(scrolls[tab]).padding(horizontal=20.dp).padding(bottom=24.dp)) {
                    Masthead(tab,link)
                    Column(Modifier.graphicsLayer { alpha=enter.value;translationX=direction*(1-enter.value)*48.dp.toPx();compositingStrategy=androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }) {
                    when(tab) {
                        0->{
                            ModeBar(mode,running) {
                                mode=it
                                top(0)
                                tick()
                            }
                            when(mode) {
                                "Wi-Fi" -> Coverage(link,signals,off)
                                "Stability" -> Stability(server,off)
                                else -> key(mode) {
                                    val live by model.live.collectAsStateWithLifecycle()
                                    Everyday(mode,link,live,result,running,low,off,model,server,save,changeProfile){ top(0) }
                                }
                            }
                        }
                        1->{
                            val activity by model.live.collectAsStateWithLifecycle()
                            CompositionLocalProvider(LocalFlow provides if(running)activity.flowDirection() else -1){
                                NetworkPage(link,signals,changes)
                            }
                        }
                        2->History(model.results.collectAsStateWithLifecycle().value) {if(!running)mode="Speed";tab=0;top(0)}
                        3->{
                            Heading("Appearance")
                            Appearance(theme){theme=it}
                            Section(0,"Speed units")
                            Chips(listOf("Mbps","MB/s","Gbps"),unit){unit=it}
                            Toggle("Reduce motion & haptics",reduced){reduced=it}
                            Section(0,"Test profile")
                            Chips(listOf("Quick test","Full accuracy test"),if(low)"Quick test" else "Full accuracy test"){changeProfile(it=="Quick test")}
                            Note(if(link.preferFull)"For unmetered Wi-Fi and Ethernet" else "For mobile, metered and other connections")
                            Note(if(low)"Up to 12 MB plus overhead. Fast connections can finish before enough timing samples arrive."
                                else "Up to 576 MB plus overhead. Longer measurements for fast connections. Watch your mobile data allowance.")
                            Toggle("Monitor signal while open",monitor){monitor=it}
                            if(link.kind in listOf("Wi-Fi","Cellular","Ethernet")){
                                VelocityWidget("Internet plan"){PlanEditor(link.name,link.kind)}
                            }
                            Server(server){server=it}
                            Section(16,"Privacy")
                            Toggle("Save results on this device",save){save=it}
                            Note("Saving includes widget readings. Clear saved results to erase both.")
                            VelocityWidget("What gets shared?"){
                                Note("Exports include visible network names. Shared images omit them. On Wi-Fi, local echo checks use your default gateway. Test servers see your IP address and test traffic. Cloudflare may collect measurements. LibreSpeed directory requests and server checks reveal your IP to their operators. No analytics SDK or background monitoring.")
                            }
                            var confirm by remember { mutableStateOf(false) }
                            TextButton({confirm=true}) { Text("Clear saved results") }
                            if(confirm) AlertDialog({confirm=false},title={Text("Erase all saved tests?")},
                                confirmButton={TextButton({model.clear();confirm=false}){Text("Erase")}},
                                dismissButton={TextButton({confirm=false}){Text("Cancel")}})
                            VelocityWidget("Download time calculator") { Calculator(result?.down?.rate?:model.latest.collectAsStateWithLifecycle().value?.down?.rate) }
                            VelocityWidget("Typeface license") { Note(remember { context.resources.openRawResource(R.raw.manrope_license).bufferedReader().use { it.readText() } }) }
                            Space();Tech("VELOCITY   5.4.0    /    ANDROID 12+")
                        }
                        }
                    }
                }
            }
        }
    }
}
@Composable fun Toggle(title:String,on:Boolean,change:(Boolean)->Unit) {
    val tap=pulse()
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).toggleable(on,role=Role.Switch,onValueChange={tap();change(it)}),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),fontFamily=Display,fontSize=16.sp)
        VelocitySwitch(on)
    }
}
@Composable fun Server(server:String,select:(String)->Unit) {
    val current=when{
        server.startsWith(LIBRE)->"LibreSpeed"
        server==EDGE->"Automatic"
        else->"Custom"
    }
    var page by rememberSaveable(server){mutableStateOf(current)}
    var draft by rememberSaveable { mutableStateOf(if(current=="Custom")server else "") }
    Section(12,"Test server")
    Chips(listOf("Automatic","LibreSpeed","Custom"),page) {
        page=it
        if(it=="Automatic")select(EDGE)
    }
    Note("Active · "+serverLabel(server))
    if(page=="Automatic")Note("Cloudflare checks up to two routes. For a regional comparison, choose LibreSpeed.")
    if(page=="LibreSpeed")LibrePicker(server,select)
    if(page=="Custom") {
        OutlinedTextField(draft,{draft=it},label={Text("Authorized HTTPS origin")},singleLine=true)
        val valid=runCatching { endpoint(draft) }.getOrNull()
        if(valid==null && draft.isNotBlank())Note("Enter an HTTPS origin without a path or query.")
        if(valid!=null && valid!=EDGE)key(valid){RouteCheck(valid)}
        TextButton({valid?.let(select)},enabled=valid!=null) { Text("Use compatible server") }
    }
}

@Composable fun Section(icon:Int,label:String) {
    Space(21);Rule();Space(16)
    Row(verticalAlignment=Alignment.CenterVertically){
        VelocityIcon(icon,tint,21);Spacer(Modifier.width(10.dp))
        Text(label,fontFamily=Display,fontSize=20.sp,letterSpacing=(-.7).sp)
    }
    Space(12)
}
@Composable fun Appearance(theme:String,select:(String)->Unit) {
    val tap=pulse()
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        listOf("Dark","Light","Dynamic").forEach { name->
            val active=theme==name
            val scheme=palette(name)
            val bg=scheme.background
            val fg=scheme.onSurface
            val accent=scheme.primary
            val style=RoundedCornerShape(21.dp)
            Column(Modifier.weight(1f).clip(style).background(bg)
                .border(if(active)2.dp else 1.dp,if(active)tint else hair,style)
                .selectable(active,role=Role.RadioButton){tap();select(name)}.padding(10.dp)) {
                Canvas(Modifier.fillMaxWidth().height(113.dp)){
                    val r=minOf(size.width*.39f,size.height*.31f)
                    val pos=Offset(center.x,size.height*.41f)
                    val a=if(name=="Dynamic")scheme.tertiary else accent
                    repeat(34){i-> drawArc(if(i<21)a else fg.copy(.24f),142f+i*7.6f,5f,false,
                        pos-Offset(r,r),Size(2*r,2*r),style=Stroke(r*.16f)) }
                    drawLine(fg,pos-Offset(.34f*r,0f),pos+Offset(.34f*r,0f),r*.15f,StrokeCap.Round)
                    repeat(2){i->
                        val x=size.width*(.06f+i*.46f)
                        drawRoundRect(fg.copy(.09f),Offset(x,size.height*.73f),Size(size.width*.42f,size.height*.18f),CornerRadius(5.dp.toPx()))
                        drawCircle(if(i==0)a else Color(0xff579df8),size.width*.042f,Offset(x+size.width*.115f,size.height*.82f))
                    }
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(name,Modifier.weight(1f),fontFamily=Display,fontSize=14.sp,color=fg)
                    if(active)VelocityIcon(14,accent,16)
                }
            }
        }
    }
}

@Composable private fun RouteCheck(origin:String){
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    var pending by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf("") }
    TextButton(enabled=!pending,onClick={
        pending=true
        scope.launch {
            try {
                val net=context.manager().activeNetwork
                report=listOf(EDGE,origin).map { target->
                    val name=if(target==EDGE)"Cloudflare" else "Custom"
                    try {
                        val test=Engine(target,true,{net!=null && context.manager().activeNetwork==net}){}
                        val (ms,edge)=test.previewRoute()
                        "$name ${edge.orEmpty()} · ${ms.ms()}"
                    }catch(e:java.io.IOException){"$name · Unavailable"}
                }.joinToString("\n")
            }finally{pending=false}
        }
    }){Text(if(pending)"Checking routes…" else "Compare Cloudflare and custom delay")}
    if(report.isNotEmpty()){
        Note(report)
        Note("Median of five warm requests each. A shorter delay can help gaming. It does not predict server capacity or distance.")
    }
}

@Composable private fun LibrePicker(server:String,select:(String)->Unit){
    var selected by remember(server){mutableStateOf(pool(server))}
    var choices by remember{mutableStateOf(emptyList<Station>())}
    var address by rememberSaveable{mutableStateOf("")}
    var loading by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    Note("Pick up to three servers you’re allowed to use. Each test checks their warm delay and uses the fastest responder. If none qualify, Cloudflare handles the test.")
    Note("Loading the public directory contacts LibreSpeed. Selected operators see your IP and test traffic. No results are posted to the directory.")
    selected.forEach { station->
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(station.name,Modifier.weight(1f))
            TextButton({selected=selected-station}){Text("Remove")}
        }
    }
    val config=selected.takeIf{it.isNotEmpty()}?.let(::pack)
    if(config!=null){
        Button({select(config)},enabled=config!=server,modifier=Modifier.fillMaxWidth()){
            Text(if(config==server)"LibreSpeed active" else "Use ${selected.size} "+if(selected.size==1)"server" else "servers")
        }
    }
    if(selected.size<3){
        TextButton(enabled=!loading,onClick={
            if(choices.isNotEmpty())choices=emptyList() else scope.launch {
                loading=true
                error=false
                try { choices=directory() } catch(_:java.io.IOException){error=true} finally {loading=false}
            }
        }){Text(if(loading)"Loading…" else if(choices.isEmpty())"Browse community servers" else "Hide directory")}
        if(error)Note("Directory unavailable. Retry or add an authorized backend below.")
        choices.filter{item->selected.none{it.base==item.base}}.forEach { item->
            Column(Modifier.fillMaxWidth().clickable{selected=selected+item}.padding(vertical=10.dp)){
                Text("+  "+item.name,fontFamily=Display)
                Note(item.base.removePrefix("https://"))
            }
        }
        OutlinedTextField(address,{address=it},label={Text("Your HTTPS backend folder")},singleLine=true)
        Note("For your own server, enter the folder containing garbage.php and empty.php, usually ending in /backend.")
        val valid=runCatching{backend(address)}.getOrNull()
        TextButton({valid?.let{selected=selected+Station(it.removePrefix("https://"),it,false);address=""}},
            enabled=valid!=null && selected.none{it.base==valid}){Text("Add backend")}
    }
    if(selected.isEmpty() && server.startsWith(LIBRE))Note("Select Automatic above to switch back to Cloudflare.")
}
