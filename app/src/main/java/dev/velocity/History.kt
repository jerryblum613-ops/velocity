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

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import java.util.Date
import java.text.DateFormat
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

fun Result.date():String=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(time))
fun csv(rows:List<Result>)=buildString {
    appendLine("epoch_ms,network,transport,down_mbps,up_mbps,idle_ms,jitter_ms,loaded_down_ms,loaded_up_ms,seconds,payload_bytes,server")
    rows.forEach { r ->
        val safe="'"+r.network.replace("\"","\"\"")
        appendLine(listOf(r.time,"\"$safe\"",r.transport,r.down.rate,r.up.rate,r.ping,r.jitter,
            r.down.loaded?:"",r.up.loaded?:"",r.seconds,r.bytes,r.server).joinToString(","))
    }
}
@Composable fun History(history:List<Result>,start:()->Unit={}) {
    if(history.isEmpty()) {
        EmptyArt(false)
        Tech("NO SAVED TESTS",tint)
        Text("Your first reading starts here",fontFamily=Display,fontSize=36.sp,lineHeight=40.sp,letterSpacing=(-1.8).sp)
        Space(12)
        Note("Completed tests appear here when local history is enabled.")
        Space(24)
        Action("Go to Speed",action=start)
        return
    }
    val unit=LocalUnits.current
    val context=LocalContext.current
    var network by rememberSaveable { mutableStateOf("All networks") }
    var type by rememberSaveable { mutableStateOf("All") }
    var range by rememberSaveable { mutableStateOf("All time") }
    var metric by rememberSaveable { mutableStateOf("Download") }
    var picked by remember { mutableStateOf(listOf<Result>()) }
    var detail by remember { mutableStateOf<Result?>(null) }
    if(detail!=null) {
        BackHandler {detail=null}
        TextButton({detail=null}) {Text("‹  All tests")}
        val r=detail!!
        Note(r.date()+" • "+r.network)
        Readings(r.down.rate,r.up.rate)
        Details(r)
        return
    }
    val days=mapOf("Day" to 1,"Week" to 7,"Month" to 30)
    val rows=remember(history,network,type,range) {
        val since=System.currentTimeMillis()-(days[range]?:100000)*86400000L
        history.filter { (type=="All" || it.transport==type) && (network=="All networks" || it.network==network) && it.time>=since }
    }
    Chips(listOf("All time")+days.keys,range){range=it}
    Fold(if(type=="All" && network=="All networks") "Filter by network" else "$type · $network") {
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
    var index by remember(rows,metric) { mutableIntStateOf(values.lastIndex) }
    Space(19)
    Tech("AVERAGE "+metric.uppercase()+"   /   "+values.size+" TESTS")
    BigValue(if(timing)values.average().f() else values.average().speed(unit),if(timing)"ms" else unit,62)
    if(!timing) {
        Row(horizontalArrangement=Arrangement.spacedBy(18.dp)){
            Tech("●  "+metric.uppercase(),tint)
            Tech("○  "+if(metric=="Download")"UPLOAD" else "DOWNLOAD")
        }
    }
    fun pick(x:Float,w:Int) { index=(x/w*values.lastIndex+.5f).toInt().coerceIn(values.indices) }
    Box(Modifier.pointerInput(values){detectTapGestures {pick(it.x,size.width)}}
        .pointerInput(values){detectHorizontalDragGestures { change,_ ->pick(change.position.x,size.width);change.consume() }}
        .semantics {
            stateDescription="Test ${index+1} of ${values.size}, "+format(values[index])
            progressBarRangeInfo=ProgressBarRangeInfo(index.toFloat(),0f..values.lastIndex.toFloat())
            setProgress {index=it.toInt().coerceIn(values.indices);true}
        }) {
        Graph(values,metric,selected=index,height=152,second=secondary)
    }
    Line(rows.asReversed()[index].date(),format(values[index]))
    Rule()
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
    if(picked.size==2) ComparePair(picked,unit)
    var limit by remember(rows){mutableIntStateOf(30)}
    rows.take(limit).forEach { r->
        HorizontalDivider(color=muted.copy(.18f))
        Row(Modifier.fillMaxWidth().clickable { detail=r }.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.network, fontFamily=Display,fontSize=18.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Tech(r.date()+if(r.gaming)"  /  GAMING" else "",size=11)
                Space(5)
                Row(verticalAlignment=Alignment.CenterVertically){
                    Mark(8,tint,18);Text(r.down.rate.speed(unit)+"  ",fontFamily=Display,fontSize=20.sp)
                    Mark(9,ink,18);Text(r.up.rate.speed(unit),fontFamily=Display,fontSize=20.sp);Tech(" "+unit)
                }
            }
            Checkbox(r in picked,{ picked=if(it)(picked+r).takeLast(2) else picked-r },Modifier.semantics {contentDescription="Compare "+r.date()})
        }
    }
    if(rows.size>limit) TextButton({limit+=30}) { Text("More tests") }
    Fold("Compare networks and ranges") {

    Note("Stability proxy • ${rows.count { it.jitter<15 } *100/rows.size}% of saved tests below 15 ms jitter. Interrupted tests are excluded.")
    Heading("By connection")
    rows.groupBy { it.transport+" · "+it.network }.forEach { (k,v)->Line(k,format(v.map { value(it) }.average())) }
    }

}

@Composable fun ComparePair(picked:List<Result>,unit:String) {
    Space()
    Row(Modifier.fillMaxWidth().background(panel,androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(15.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp)){
        picked.forEach { r->
            Column(Modifier.weight(1f)) {
                Tech(r.date(),size=11)
                Text(r.network,fontFamily=Display,fontSize=18.sp)
                Space(10)
                Tech("DOWN / "+unit,tint)
                Text(r.down.rate.speed(unit),fontFamily=Display,fontSize=32.sp,letterSpacing=(-1.3).sp)
                Graph(r.down.samples,"Download Mbps",height=62)
                Tech("UP / "+unit)
                Text(r.up.rate.speed(unit),fontFamily=Display,fontSize=23.sp)
                Space(8)
                Note("Idle "+r.ping.ms())
                Note("Jitter "+r.jitter.ms())
            }
        }
    }
    Space()
}
