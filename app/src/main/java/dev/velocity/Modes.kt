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

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.*
import kotlin.math.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

val modes=listOf("Speed","Gaming","Stability","Wi-Fi")
val tabs=listOf("Test","Network","History","Settings")

@Composable fun Masthead(tab:Int,link:Link) {
    Row(Modifier.fillMaxWidth().padding(top=17.dp,bottom=18.dp),verticalAlignment=Alignment.CenterVertically) {
        if(tab==0){Mark(4,tint,36);Spacer(Modifier.width(8.dp))}
        Text(if(tab==0)"Velocity" else tabs[tab],fontFamily=Display,fontSize=if(tab==0)32.sp else 37.sp,letterSpacing=(-1.9).sp)
        Spacer(Modifier.weight(1f))
        val off=LocalMotionOff.current
        Crossfade(link.kind,animationSpec=if(off)snap() else tween(200),label="connection"){kind->
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Mark(when(kind){"Wi-Fi"->7;"Cellular"->18;else->12},if(link.validated)tint else muted,19)
                Tech(kind.uppercase(),ink)
            }
        }
    }
}
@Composable fun Dock(tab:Int,select:(Int)->Unit) {
    val tap=pulse()
    val off=LocalMotionOff.current
    Column(Modifier.background(surface).navigationBarsPadding()) {
        Rule()
        Row(Modifier.fillMaxWidth().heightIn(min=75.dp),verticalAlignment=Alignment.CenterVertically) {
            tabs.forEachIndexed {i,title->
                val active=tab==i
                val color by animateColorAsState(if(active)tint else muted,if(off)snap() else tween(170),label="navigation")
                val selected=easing(if(active)1f else 0f,"indicator")
                Column(Modifier.weight(1f).selectable(active,role=Role.Tab) {if(!active)tap();select(i)}.padding(bottom=10.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.width(34.dp).height(3.dp).graphicsLayer{scaleX=selected.value}.background(color))
                    Space(9)
                    Mark(i,color,25)
                    Space(3)
                    Text(title,fontSize=13.sp,fontFamily=Display,color=if(active)ink else muted)
                }
            }
        }
    }
}
@Composable fun ModeBar(mode:String,locked:Boolean,select:(String)->Unit) {
    val icons=listOf(0,5,6,7)
    val cursor=easing(modes.indexOf(mode).toFloat(),"mode")
    val selectedColor=surface
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).padding(4.dp)) {
        Box(Modifier.matchParentSize().wrapContentWidth(Alignment.Start).fillMaxWidth(.25f)
            .graphicsLayer {translationX=size.width*cursor.value}.background(selectedColor,RoundedCornerShape(14.dp)))
        Row {
        modes.forEachIndexed { i,name ->
            val current=mode==name
            val color=if(current)ink else muted
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                .selectable(current,enabled=!locked,role=Role.Tab,onClick={if(!current)select(name)}).padding(vertical=9.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Mark(icons[i],if(current)tint else color,22)
                Space(3)
                Text(name,fontFamily=Display,fontSize=14.sp,color=color,letterSpacing=(-.25).sp)
            }
        }
    }
    }
    Space(14)
}
@Composable fun Fold(title:String,content:@Composable ColumnScope.()->Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn=easing(if(open)180f else 0f,"detail")
    val off=LocalMotionOff.current
    Rule()
    Column {
        Row(Modifier.fillMaxWidth().clickable(role=Role.Button) {open=!open}
            .semantics {stateDescription=if(open)"Expanded" else "Collapsed"}.padding(vertical=17.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f),fontFamily=Display,fontSize=17.sp)
            Box(Modifier.graphicsLayer {rotationZ=turn.value}){Mark(17,muted,20)}
        }
        AnimatedVisibility(open,enter=if(off) EnterTransition.None else expandVertically(tween(210))+fadeIn(),
            exit=if(off)ExitTransition.None else shrinkVertically(tween(170))+fadeOut()) {
            Column(Modifier.padding(bottom=14.dp),content=content)
        }
    }
}
@Composable fun Action(text:String,active:Boolean=false,enabled:Boolean=true,action:()->Unit) {
    val source=remember { MutableInteractionSource() }
    val off=LocalMotionOff.current
    val fill by animateColorAsState(if(active || !enabled)panel else tint,if(off)snap() else tween(Motion.touch),label="action")
    val tap=pulse()
    val color=if(active || !enabled)ink else Color.Black
    Row(Modifier.press(source).fillMaxWidth().heightIn(min=68.dp)
        .clip(CutCornerShape(topStart=0.dp,topEnd=16.dp,bottomEnd=0.dp,bottomStart=16.dp))
        .background(fill)
        .clickable(source,null,enabled=enabled,role=Role.Button) {tap();action()}
        .padding(horizontal=23.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically) {
        Crossfade(text,Modifier.weight(1f),animationSpec=if(off)snap() else tween(Motion.touch),label="action label"){
            Text(it,fontFamily=Display,fontSize=22.sp,letterSpacing=(-.7).sp,color=color)
        }
        Canvas(Modifier.size(36.dp,24.dp)) {
            repeat(3){i->drawLine(color.copy(.16f+.14f*i),Offset(size.width*i/4,size.height),
                Offset(size.width*(i+1)/4,0f),3.dp.toPx())}
        }
        Mark(if(active)11 else 10,if(active)tint else color,30)
    }
}
@Composable fun BigValue(value:String,unit:String,large:Int=75) {
    Row(verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        val font=if(value.length>5)large*.74f else large.toFloat()
        Text(value,fontFamily=Display,fontSize=font.sp,letterSpacing=(-font*.055f).sp,lineHeight=(font*1.13f).sp)
        Box(Modifier.padding(bottom=(font*.13f).dp)) { Tech(unit,tint,17) }
    }
}
@Composable fun HeroNumber(label:String,value:String,unit:String) {
    Space(18);Tech(label.uppercase());BigValue(value,unit);Space(12)
}
@Composable fun PairStats(left:String,a:String,right:String,b:String) {
    Row(Modifier.fillMaxWidth().padding(vertical=12.dp)) {
        listOf(left to a,right to b).forEach { (label,value)->
            Column(Modifier.weight(1f)) { Tech(label.uppercase());Space(4)
                Text(value,fontFamily=Display,fontSize=if(value.length>12)17.sp else 23.sp,letterSpacing=(-.7).sp) }
        }
    }
}
@Composable fun GamingPanel(state:Live,r:Result?,running:Boolean) {
    val idle=r?.idle ?: state.idleTiming
    val trace=r?.idle ?: state.timing
    val ping=r?.ping ?: state.ping
    val jitter=idle.zipWithNext {a,b->abs(b-a)}.takeIf {it.isNotEmpty()}?.average()
    val rating=when {
        running -> state.phase
        state.problem!=null -> state.phase
        r==null -> "Ready for 24 probes"
        r.jitter>15 -> "Uneven response"
        r.ping>60 -> "Delay likely"
        (r.penalty()?:0.0)>50 -> "Delay under load"
        else -> "Responsive"
    }
    Space(18)
    Tech("IDLE LATENCY")
    AnimatedMetric(ping,"ms",{it.f()},82)
    Row(verticalAlignment=Alignment.CenterVertically) {Mark(5,tint,23);Spacer(Modifier.width(9.dp));Text(rating,fontFamily=Display,fontSize=18.sp)}
    Space(14)
    Column(Modifier.background(panel,RoundedCornerShape(16.dp)).padding(horizontal=15.dp,vertical=12.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Tech(if(running && state.rate!=null)"IDLE + LOADED" else "RESPONSE TIME");Tech(if(trace.isEmpty())"ms" else trace.last().ms(),tint)
        }
        if(trace.isEmpty()) IdleScope("Waiting for first probe") else Graph(trace,"Round trips in ms",height=if(r==null)118 else 86)
        Rule()
        Row(Modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {Tech("JITTER");Text(jitter?.ms()?:"—",fontFamily=Display,fontSize=23.sp)}
            val color=tint
            val dim=muted.copy(.32f)
            Canvas(Modifier.weight(1.4f).height(40.dp)) {
                val steps=idle.zipWithNext {a,b->abs(b-a)}
                val max=steps.maxOrNull()?.coerceAtLeast(1.0)?:1.0
                repeat(23){ i->
                    val x=i*size.width/23
                    val h=if(i in steps.indices)max(3f,(steps[i]/max).toFloat()*size.height) else 3f
                    drawRect(if(i in steps.indices)color else dim,Offset(x,size.height-h),Size(size.width/34,h))
                }
            }
        }
    }
    if(r!=null || running) PairStats("Loaded down",r?.down?.loaded?.ms()?: "—","Loaded up",r?.up?.loaded?.ms()?: "—")
    else {PairStats("Idle target","≤ 60 ms","Jitter target","≤ 15 ms")}
    if(r==null)Note("Measures timing at rest and under load. Your game server may respond differently.")

}
@Composable fun IdleScope(label:String="Waiting for probes") {
    val grid=muted.copy(.32f)
    val focus=tint
    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.BottomEnd){
    Canvas(Modifier.fillMaxWidth().height(115.dp).padding(vertical=14.dp)) {
        repeat(9){i->repeat(37){j->drawCircle(grid,.85.dp.toPx(),Offset(j*size.width/36,i*size.height/8))}}
        drawLine(grid,Offset(0f,center.y),Offset(size.width,center.y),1.dp.toPx())
        drawCircle(focus,4.dp.toPx(),Offset(4.dp.toPx(),center.y))
    }
    Tech(label.uppercase(),size=11)
    }
}

@Composable fun SpeedPanel(state:Live,r:Result?,reduced:Boolean) {
    val unit=LocalUnits.current
    // Keep the outgoing instrument on its last measured phase during the handoff.
    val last=remember {mutableStateOf(state)}
    val current by rememberUpdatedState(if(r==null)state else last.value)
    if(r==null)SideEffect {last.value=state}
    AnimatedContent(r,transitionSpec={
        if(reduced) EnterTransition.None togetherWith ExitTransition.None
        else (fadeIn(tween(250))+slideInVertically{it/9}) togetherWith fadeOut(tween(120))
    },label="summary") { done->
        if(done==null) Gauge(current,reduced)
        else Column {
            Space(12)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Mark(14,tint,19);Spacer(Modifier.width(8.dp));Tech("COMPLETE  /  DOWNLOAD",tint)
            }
            val settle=remember {Animatable(if(reduced)1f else .78f)}
            LaunchedEffect(settle){settle.animateTo(1f,spring(.92f,280f))}
            Box(Modifier.graphicsLayer {
                alpha=settle.value
                translationY=(1-settle.value)*40.dp.toPx()
            }) {BigValue(done.down.rate.speed(unit),unit,84)}
            Graph(done.down.samples,"Download Mbps",height=110)
            PairStats("Upload",done.up.rate.speed(unit)+" "+unit,"Latency",done.ping.ms())
        }
    }
}
@Composable fun Everyday(mode:String,link:Link,live:Live,result:Result?,running:Boolean,low:Boolean,
                         reduced:Boolean,model:Model,server:String,save:Boolean,onStart:()->Unit={}) {
    val gaming=mode=="Gaming"
    val wasGaming by model.gaming.collectAsStateWithLifecycle()
    val r=result?.takeIf {it.gaming==gaming}
    val state=when {
        running && (live.phase=="Ready" || live.phase=="Complete" || live.problem!=null) -> Live("Connecting")
        !running && r==null && link.kind=="Offline" -> Live("Offline",problem=Problem.OFFLINE)
        !running && r==null && (live.phase=="Complete" || live.problem==Problem.OFFLINE || wasGaming!=gaming) -> Live()
        else -> live
    }
    val selected=if(server==EDGE)"Cloudflare" else server.removePrefix("https://")
    val dial:@Composable ()->Unit={
        if(gaming) GamingPanel(state,r,running) else {
            val tall=LocalConfiguration.current.screenHeightDp>=875
            if(tall && r==null)Space(10)
            SpeedPanel(state,r,reduced)
            if(tall && r==null)Space(12)
        }
    }
    val controls:@Composable ()->Unit={
        Column {
            if(!gaming && r==null) Readings(state.down?:state.rate,state.rate.takeIf {state.phase=="Uploading"})
            if(running) {
                LinearProgressIndicator({state.progress},Modifier.fillMaxWidth().padding(vertical=8.dp),trackColor=panel)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Tech("IDLE  "+(state.ping?.ms()?:"—"));Tech("${(state.bytes/1e6).f()} MB")
                }
                if(state.slow)Note("Still waiting for the server. You can stop at any time.")
            } else if(r==null)state.problem?.let {IssueLine(it)}
            else InsightBlock(r,model.results.collectAsStateWithLifecycle().value)
            Space(12)
            if(state.problem!=Problem.OFFLINE)Action(if(running)"Stop test" else if(r!=null)"Test again" else if(state.problem!=null)"Try again" else if(gaming)"Test gaming" else "Start test",running) {
                if(running) model.cancel() else {model.start(server,low,save,gaming);onStart()}
            }
            if(!running && r==null) {
                Space(17)
                Rule()
                Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Mark(12,tint,23);Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)){
                        Tech("SERVER",size=11)
                        Text(selected,fontFamily=Display,fontSize=16.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment=Alignment.End){
                        Tech("DATA LIMIT",size=11)
                        Text("${if(low)12 else 192} MB + overhead",fontFamily=Display,fontSize=16.sp)
                    }
                }
            }
            if(r==null && !running && link.name!=link.kind)Line("Network",link.name)

        }
    }
    BoxWithConstraints {
        if(maxWidth>=610.dp) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f)){dial()};Column(Modifier.weight(1f)){controls()}
        } else Column {dial();controls()}
    }
    if(r!=null) {
        if(gaming){Space(12);Note("Gaming target ≤60 ms idle and ≤15 ms jitter. HTTP cannot measure packet loss.")}
        Details(r,showTiming=!gaming)
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp=412,heightDp=890)
@Composable private fun InstrumentPreview(){
    MaterialTheme(colorScheme=palette("Dark")){
        Surface {
            Column(Modifier.fillMaxSize().padding(20.dp)){
                Masthead(0,Link("Checking"))
                ModeBar("Speed",false){}
                SpeedPanel(Live(),null,true)
                Readings(null,null)
                Action("Start test"){}
            }
        }
    }
}
