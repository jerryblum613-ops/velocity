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

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.*

val modes=listOf("Speed","Gaming","Stability","Wi-Fi")
@Composable fun ModeBar(mode:String,locked:Boolean,select:(String)->Unit) {
    Row(Modifier.fillMaxWidth()) {
        modes.forEach { name ->
            val current=mode==name
            Column(Modifier.weight(1f).selectable(current,enabled=!locked,role=Role.Tab,onClick={select(name)}),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Text(name,Modifier.padding(vertical=14.dp),fontSize=14.sp,
                    fontWeight=if(current) FontWeight.SemiBold else FontWeight.Normal,color=if(current)ink else muted)
                HorizontalDivider(thickness=2.dp,color=if(current)tint else muted.copy(.16f))
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}
@Composable fun Fold(title:String,content:@Composable ColumnScope.()->Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    HorizontalDivider(color=muted.copy(.16f))
    Column {
        Row(Modifier.fillMaxWidth().clickable(role=Role.Button) {open=!open}
            .semantics {stateDescription=if(open)"Expanded" else "Collapsed"}.padding(vertical=17.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f),fontWeight=FontWeight.Medium)
            Text(if(open)"−" else "+",fontSize=20.sp,color=muted)
        }
        if(open) content()
    }
}
@Composable fun Action(text:String,active:Boolean=false,enabled:Boolean=true,action:()->Unit) {
    Button(action,Modifier.fillMaxWidth().heightIn(min=58.dp),enabled=enabled,
        colors=ButtonDefaults.buttonColors(containerColor=if(active)panel else Color(0xff155ddb),
            contentColor=if(active)ink else Color.White)) {
        Text(text,fontFamily=Display,fontSize=18.sp)
    }
}
@Composable fun HeroNumber(label:String,value:String,unit:String) {
    Column(Modifier.fillMaxWidth().padding(vertical=22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Note(label)
        Text(value,fontFamily=Display,fontSize=62.sp,letterSpacing=(-3).sp)
        Text(unit,color=muted)
    }
}
@Composable fun Everyday(mode:String,link:Link,live:Live,result:Result?,running:Boolean,low:Boolean,
                         reduced:Boolean,model:Model,server:String,save:Boolean) {
    val gaming=mode=="Gaming"
    val haptic=LocalHapticFeedback.current
    val r=result?.takeIf {it.gaming==gaming}
    val state=if(!running && r==null && live.phase=="Complete")Live() else live
    val selected=if(server==EDGE)"Cloudflare" else server.removePrefix("https://")
    val dial:@Composable ()->Unit={
        if(gaming) {
            HeroNumber(if(running)state.phase else "Idle latency",state.ping?.f()?:"—","ms")
            if(r!=null) Graph(r.idle,"Idle latency in milliseconds")
            else if(!running) Note("24 timing probes, followed by download and upload under load. Results reflect the test server, not a specific game.")
        } else if(r==null) Gauge(state,reduced)
        else {
            HeroNumber("Download",r.down.rate.speed(LocalUnits.current),LocalUnits.current)
            Graph(r.down.samples,"Download in Mbps")
        }
    }
    val controls:@Composable ()->Unit={
        Column {
            if(!gaming && r==null) Readings(state.down?:state.rate,state.rate.takeIf {state.phase=="Uploading"})
            if(r!=null && !gaming) Line("Upload",r.up.rate.speed(LocalUnits.current)+" "+LocalUnits.current)
            if(gaming && r!=null) {
                Line("Jitter",r.jitter.ms())
                Line("Loaded ↓  /  ↑",r.down.loaded.ms()+"  /  "+r.up.loaded.ms())
                Note("Packet loss is unavailable with HTTP probes.")
            }
            if(running) {
                LinearProgressIndicator({state.progress},Modifier.fillMaxWidth().padding(vertical=12.dp))
                if(!gaming) Line("Idle latency",state.ping.ms())
                if(state.trace.isNotEmpty()) Graph(state.trace,"Live throughput in Mbps")
                Note("${(state.bytes/1e6).f()} MB transferred")
            } else if(r==null && state.phase!="Ready") Text(state.phase,color=tint)
            Spacer(Modifier.height(12.dp))
            Action(if(running)"Stop test" else if(r!=null)"Test again" else if(gaming)"Test gaming" else "Start test",running) {
                if(running) model.cancel() else {
                    if(!reduced) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    model.start(server,low,save,gaming)
                }
            }
            if(!running && r==null) Text("$selected  ·  Up to ${if(low)12 else 192} MB + overhead",
                Modifier.fillMaxWidth().padding(vertical=14.dp),fontSize=13.sp,color=muted,textAlign=TextAlign.Center)
            if(link.name!=link.kind && r==null) Line("Network",link.name)
        }
    }
    BoxWithConstraints {
        if(maxWidth>=610.dp) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f)){dial()};Column(Modifier.weight(1f)){controls()}
        } else Column {dial();controls()}
    }
    if(r!=null) Details(r)
}
