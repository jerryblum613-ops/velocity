package dev.velocity

import androidx.compose.foundation.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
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

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import java.util.Date
import java.text.DateFormat
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

fun Result.date():String=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(time))
fun csv(rows:List<Result>)=buildString {
    appendLine("epoch_ms,network,transport,down_mbps,up_mbps,idle_ms,jitter_ms,loaded_down_ms,loaded_up_ms,seconds,payload_bytes,server,download_jitter_ms,upload_jitter_ms,profile,down_ns,up_ns,down_bytes,up_bytes,route,edge,router_ms,router_jitter_ms,timing_basis,idle_http_ms,whole_down_mbps,steady_bytes,steady_ns")
    rows.forEach { r ->
        val safe="'"+r.network.replace("\"","\"\"")
        appendLine(listOf(r.time,"\"$safe\"",r.transport,r.down.rate,r.up.rate,r.ping,r.jitter,
            r.down.loaded?:"",r.up.loaded?:"",r.seconds,r.bytes,r.server,r.down.stats?.jitter?:"",r.up.stats?.jitter?:"",
                if(r.lowData)"quick" else "full",r.down.stats?.durationNs?:"",r.up.stats?.durationNs?:"",
                r.down.stats?.measuredBytes?:"",r.up.stats?.measuredBytes?:"",r.route?.selected?:"",r.edgeSet().joinToString("|"),
                r.router?.delay?:"",r.router?.jitter?:"",if(r.timings?.adjusted==true)"estimated_network" else "http",
                r.timings?.let{median(it.readings.take(r.idleLog?.size?:0).mapNotNull{probe->probe?.httpMs})}?:"",
                r.down.stats?.let{mbps(it.measuredBytes,it.durationNs)}?:"",
                r.down.stats?.steady?.bytes?:"",r.down.stats?.steady?.nanos?:"").joinToString(","))
    }
}
@OptIn(ExperimentalMaterial3Api::class,ExperimentalFoundationApi::class)
@Composable fun History(history:List<Result>,start:()->Unit={}) {
    if(history.isEmpty()) {
        EmptyArt(false)
        Tech("NO SAVED TESTS",tint)
        Text("Your first reading starts here",fontFamily=Display,fontSize=36.sp,lineHeight=40.sp,letterSpacing=(-1.8).sp)
        Space(12)
        Note("Run a test to see how your connection changes over time.")
        Space(24)
        Action("Go to Speed",action=start)
        return
    }
    val unit=LocalUnits.current
    val context=LocalContext.current
    val labels=context.getSharedPreferences("rooms",0)
    var network by rememberSaveable { mutableStateOf("All networks") }
    var type by rememberSaveable { mutableStateOf("All") }
    var range by rememberSaveable { mutableStateOf("All time") }
    var metric by rememberSaveable { mutableStateOf("Download") }
    var picked by remember { mutableStateOf(listOf<Result>()) }
    var detail by remember { mutableStateOf<Result?>(null) }
    if(detail!=null) {
        val r=detail!!
        ModalBottomSheet(onDismissRequest={detail=null},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
            containerColor=surface) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal=20.dp)) {
                Note(r.date()+" • "+r.network)
                Readings(r.down.rate,r.up.rate,r.down.samples to r.up.samples)
                QualityPanel(r)
                InsightBlock(r,history)
                Intelligence(r,history,true)
                Details(r)
            }
        }
    }
    val days=mapOf("Day" to 1,"Week" to 7,"Month" to 30)
    val rows=remember(history,network,type,range) {
        val since=System.currentTimeMillis()-(days[range]?:100000)*86400000L
        history.filter { (type=="All" || it.transport==type) && (network=="All networks" || it.network==network) && it.time>=since }
    }
    Chips(listOf("All time")+days.keys,range){range=it}
    VelocityWidget(if(type=="All" && network=="All networks") "Filter by network" else "$type · $network") {
    Chips(listOf("All")+history.map { it.transport }.distinct(),type){type=it}
    Chips(listOf("All networks")+history.map { it.network }.distinct(),network){network=it}
    }
    if(rows.isEmpty()) {Note("No tests match these filters.");return}
    Chips(listOf("Download","Upload","Latency","Jitter"),metric){metric=it}
    val timing=metric=="Latency" || metric=="Jitter"
    fun value(r:Result)=when(metric) {"Latency"->r.ping;"Jitter"->r.jitter;"Upload"->r.up.rate;else->r.down.rate}
    fun format(v:Double)=if(timing)v.ms() else v.speed(unit)+" "+unit
    val values=remember(rows,metric){rows.asReversed().map { value(it) }}
    val secondary=remember(rows,metric){if(timing)emptyList() else rows.asReversed().map { if(metric=="Download")it.up.rate else it.down.rate }}
    var inspected by remember(rows) {mutableStateOf(false)}
    var index by remember(rows) { mutableIntStateOf(values.lastIndex) }
    val hue=if(timing)violet else if(metric=="Upload")blue else tint
    Space(13)
    Column(Modifier.fillMaxWidth().layer(hue,28).padding(horizontal=17.dp,vertical=15.dp)){
    MeasureTitle(if(timing)21 else if(metric=="Upload")9 else 8,(if(inspected)"Selected " else "Median ")+metric.lowercase(),hue)
    VelocityAnimatedNumber(if(inspected)values[index] else median(values),if(timing)"ms" else unit,{if(timing)it.f() else it.speed(unit)},62)
    if(!timing) {
        Row(horizontalArrangement=Arrangement.spacedBy(18.dp)){
            Tech("●  "+metric.uppercase(),hue)
            Tech("○  "+if(metric=="Download")"UPLOAD" else "DOWNLOAD",if(metric=="Download")blue else tint)
        }
    }
    val quiet=LocalMotionOff.current
    key(rows) {
        Crossfade(metric,animationSpec=if(quiet)snap() else tween(VelocityMotion.change),label="metric"){m->
            val set=remember(m,rows){values}
            val overlay=remember(m,rows){secondary}
            val line=when(m){"Download"->tint;"Upload"->blue;else->violet}
            VelocityInteractiveChart(set,m,line,selected=index,height=202,second=overlay){
                inspected=true;index=it.coerceIn(values.indices)
            }
        }
    }
    if(inspected) TextButton({inspected=false;index=values.lastIndex}){Text("Show median")}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(rows.asReversed()[index].date(),Modifier.weight(1f),fontSize=14.sp,color=muted)
        Text(format(values[index]),fontSize=18.sp,fontFamily=Display)
    }
    }
    Space(12)
    Rule()
    VelocityWidget("Trends and time of day") {
        Line("Average",format(values.average()))
        Line("Personal best",format(if(timing)values.min() else values.max()))
        if(values.size>=6){
            val half=values.size/2
            val early=median(values.take(half))!!
            val late=median(values.takeLast(half))!!
            Line("Earlier $half",format(early))
            Line("Latest $half",format(late))
            Note("Median change over these groups · "+(if(late>=early)"+" else "−")+format(kotlin.math.abs(late-early)))
        } else Note("Trends need at least six tests.")
        val slots=rows.groupBy {
            java.util.Calendar.getInstance().apply{timeInMillis=it.time}.get(java.util.Calendar.HOUR_OF_DAY)/6
        }.filterValues{it.size>=3}
        if(slots.size>=2){
            Note("Local time · median for periods with at least three tests")
            slots.toSortedMap().forEach{(h,v)->Line("${h*6}–${6*h+6} h · ${v.size} tests",format(median(v.map{value(it)})!!))}
        } else Note("Time-of-day comparisons need three tests in each of two six-hour periods.")
    }
    VelocityWidget("Response history") {
        val recent=rows.take(60).asReversed()
        Note("Idle latency for the last ${recent.size} saved tests. Only completed tests are saved.")
        VelocityMosaic(recent.map{it.ping},recent.size,"Test"){"  ·  "+recent[it].date()}
    }
    PairStats("Best",format(if(timing)values.min() else values.max()),"Worst",format(if(timing)values.max() else values.min()))
    val scope=rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    @Composable fun export(json:Boolean) {
        val ext=if(json)"json" else "csv"
        val launcher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(if(json)"application/json" else "text/csv")) { uri ->
            if(uri!=null) scope.launch {
                status=withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use {
                            it.write(if(json) gson.toJson(rows) else csv(rows))
                        }
                    }.fold({"Saved ${rows.size} tests"},{"Export failed"})
                }
            }
        }
        TextButton({launcher.launch("velocity.$ext")}) { Text("Export "+ext.uppercase()) }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text("Tests",Modifier.weight(1f),fontFamily=Display,fontSize=24.sp,letterSpacing=(-1).sp)
        export(false); export(true)
    }
    if(status.isNotEmpty()) Note(status)
    Note("Tap a result for details or select two to compare.")
    if(picked.size==2){
        ModalBottomSheet(onDismissRequest={picked=emptyList()},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=surface){
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal=18.dp)){
                Heading("Compare tests")
                ComparePair(picked,unit)
                TextButton({picked=emptyList()}){Text("Done")}
            }
        }
    }
    var limit by remember(rows){mutableIntStateOf(30)}
    val tap=pulse()
    rows.take(limit).forEach { r->
        HorizontalDivider(color=muted.copy(.18f))
        Row(Modifier.fillMaxWidth().combinedClickable(onLongClickLabel="Compare",onLongClick={tap();picked=if(r in picked)picked-r else (picked+r).takeLast(2)}) { detail=r }.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(labels.getString(r.time.toString(),null)?.takeIf{it.isNotBlank()}?.let{it+" · "+r.network}?:r.network, fontFamily=Display,fontSize=18.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Tech(r.date()+if(r.gaming)"  /  GAMING" else "",size=11)
                Space(5)
                Row(verticalAlignment=Alignment.CenterVertically){
                    VelocityIcon(8,tint,18);Text(r.down.rate.speed(unit)+"  ",fontFamily=Display,fontSize=20.sp)
                    VelocityIcon(9,blue,18);Text(r.up.rate.speed(unit),fontFamily=Display,fontSize=20.sp);Tech(" "+unit)
                }
            }
            Checkbox(r in picked,{ picked=if(it)(picked+r).takeLast(2) else picked-r },Modifier.semantics {contentDescription="Compare "+r.date()})
        }
    }
    if(rows.size>limit) TextButton({limit+=30}) { Text("More tests") }
    VelocityWidget("Compare networks and ranges") {

    Note("Stability proxy • ${rows.count { it.jitter<15 } *100/rows.size}% of saved tests below 15 ms jitter. Interrupted tests are excluded.")
    Heading("By connection")
    rows.groupBy { it.transport+" · "+it.network }.forEach { (k,v)->Line(k,format(v.map { value(it) }.average())) }
    }

}
