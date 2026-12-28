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
@Composable fun History(history:List<Result>) {
    if(history.isEmpty()) {
        Heading("Your first reading starts here")
        Note("Completed tests appear here when local history is enabled.")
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
    Heading("Trends  ·  ${rows.size} tests")
    Chips(listOf("Download","Upload","Jitter"),metric){metric=it}
    fun value(r:Result)=when(metric) {"Jitter"->r.jitter;"Upload"->r.up.rate;else->r.down.rate}
    fun format(v:Double)=if(metric=="Jitter")v.ms() else v.speed(unit)+" "+unit
    val values=rows.asReversed().map { value(it) }
    var index by remember(rows,metric) { mutableIntStateOf(values.lastIndex) }
    Box(Modifier.pointerInput(values){detectTapGestures { index=(it.x/size.width*values.lastIndex+.5f).toInt().coerceIn(values.indices) }}) {
        Graph(values,metric,selected=index)
    }
    if(values.size>1) Slider(index.toFloat(),{index=it.toInt()},valueRange=0f..values.lastIndex.toFloat())
    Line(rows.asReversed()[index].date(),format(values[index]))
    Line("Average",format(values.average()))
    Fold("Compare networks and ranges") {
    Line("Best",format(if(metric=="Jitter")values.min() else values.max()))
    Line("Worst",format(if(metric=="Jitter")values.max() else values.min()))
    Note("Stability proxy • ${rows.count { it.jitter<15 } *100/rows.size}% of saved tests below 15 ms jitter. Interrupted tests are excluded.")
    Heading("By connection")
    rows.groupBy { it.transport+" · "+it.network }.forEach { (k,v)->Line(k,format(v.map { value(it) }.average())) }
    }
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
    Row { export(false);export(true) }
    if(status.isNotEmpty()) Note(status)
    Heading("Tests")
    Note("Tap a result for details or select two to compare.")
    if(picked.size==2) Row {
        picked.forEach { r->
            Column(Modifier.weight(1f).padding(6.dp)) {
                Note(r.date())
                Text(r.network)
                Text("↓ "+r.down.rate.speed(unit)+" "+unit,color=tint)
                Text("↑ "+r.up.rate.speed(unit)+" "+unit)
                Note("Idle "+r.ping.ms())
                Note("Jitter "+r.jitter.ms())
            }
        }
    }
    var limit by remember(rows){mutableIntStateOf(30)}
    rows.take(limit).forEach { r->
        HorizontalDivider(color=muted.copy(.18f))
        Row(Modifier.fillMaxWidth().clickable { detail=r }.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Note(r.date()+" · "+r.network+if(r.gaming)" · Gaming" else "")
                Text("↓ ${r.down.rate.speed(unit)}    ↑ ${r.up.rate.speed(unit)}  $unit")
            }
            Checkbox(r in picked,{ picked=if(it)(picked+r).takeLast(2) else picked-r })
        }
    }
    if(rows.size>limit) TextButton({limit+=30}) { Text("More tests") }
}
