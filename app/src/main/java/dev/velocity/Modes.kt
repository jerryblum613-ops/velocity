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
        if(tab==0){VelocityIcon(4,tint,36);Spacer(Modifier.width(8.dp))}
        Text(if(tab==0)"Velocity" else tabs[tab],fontFamily=Display,fontSize=if(tab==0)32.sp else 37.sp,letterSpacing=(-1.9).sp)
        Spacer(Modifier.weight(1f))
        val off=LocalMotionOff.current
        Crossfade(link.kind,animationSpec=if(off)snap() else tween(200),label="connection"){kind->
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                VelocityIcon(when(kind){"Wi-Fi"->7;"Cellular"->18;else->12},if(link.validated)mint else muted,19)
                Text(kind,color=ink,fontSize=14.sp,fontFamily=Display)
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
                val color by animateColorAsState(if(active)tint else muted,if(off)snap() else tween(VelocityMotion.touch),label="navigation")
                val selected=easing(if(active)1f else 0f,"indicator")
                Column(Modifier.weight(1f).selectable(active,role=Role.Tab) {if(!active)tap();select(i)}.padding(bottom=10.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.width(34.dp).height(3.dp).graphicsLayer{scaleX=selected.value}.background(color))
                    Space(9)
                    VelocityIcon(i,color,25,active)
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
                VelocityIcon(icons[i],if(current)listOf(tint,violet,mint,blue)[i] else color,22,current)
                Space(3)
                Text(name,fontFamily=Display,fontSize=14.sp,color=color,letterSpacing=(-.25).sp)
            }
        }
    }
    }
    Space(14)
}
@Composable fun VelocityWidget(title:String,content:@Composable ColumnScope.()->Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn=easing(if(open)180f else 0f,"detail")
    val off=LocalMotionOff.current
    val tick=pulse()
    Rule()
    Column {
        Row(Modifier.fillMaxWidth().clickable(role=Role.Button) {tick();open=!open}
            .semantics {stateDescription=if(open)"Expanded" else "Collapsed"}.padding(vertical=17.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f),fontFamily=Display,fontSize=17.sp)
            Box(Modifier.graphicsLayer {rotationZ=turn.value}){VelocityIcon(17,muted,20)}
        }
        AnimatedVisibility(open,enter=if(off) EnterTransition.None else expandVertically(tween(VelocityMotion.change))+fadeIn(),
            exit=if(off)ExitTransition.None else shrinkVertically(tween(VelocityMotion.touch))+fadeOut()) {
            Column(Modifier.padding(bottom=14.dp),content=content)
        }
    }
}
@Composable fun Action(text:String,active:Boolean=false,enabled:Boolean=true,action:()->Unit) {
    val source=remember { MutableInteractionSource() }
    val off=LocalMotionOff.current
    val fill by animateColorAsState(if(active || !enabled)panel else tint,if(off)snap() else tween(VelocityMotion.touch),label="action")
    val tap=if(!active && (text.startsWith("Test") || text.startsWith("Start") || text=="Try again")) VelocityHaptics.start() else pulse()
    val color=if(active || !enabled)ink else Color.Black
    Row(Modifier.press(source).fillMaxWidth().heightIn(min=68.dp)
        .clip(RoundedCornerShape(23.dp))
        .background(Brush.horizontalGradient(listOf(fill,if(active || !enabled)panel else Color(0xffff9560))))
        .clickable(source,null,enabled=enabled,role=Role.Button) {tap();action()}
        .padding(start=24.dp,end=12.dp,top=10.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically) {
        Crossfade(text,Modifier.weight(1f),animationSpec=if(off)snap() else tween(VelocityMotion.touch),label="action label"){
            Text(it,fontFamily=Display,fontSize=22.sp,letterSpacing=(-.7).sp,color=color)
        }
        Box(Modifier.size(46.dp).background(if(active)surface else Carbon,CircleShape),contentAlignment=Alignment.Center) {
            VelocityIcon(if(active)11 else 10,if(active)tint else Color.White,25)
        }
    }
}
@Composable fun BigValue(value:String,unit:String,large:Int=75) {
    Row(verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        val font=if(value.length>5)large*.74f else large.toFloat()
        Text(value,fontFamily=Display,fontSize=font.sp,letterSpacing=(-font*.055f).sp,lineHeight=(font*1.13f).sp)
        Box(Modifier.padding(bottom=(font*.13f).dp)) { Tech(unit,when(unit){"ms"->violet;"%"->mint;"dBm"->blue;else->tint},17) }
    }
}
@Composable fun HeroNumber(label:String,value:String,unit:String) {
    Space(18);Tech(label.uppercase());BigValue(value,unit);Space(12)
}
@Composable fun PairStats(left:String,a:String,right:String,b:String) {
    Row(Modifier.fillMaxWidth().padding(vertical=12.dp)) {
        listOf(left to a,right to b).forEach { (label,value)->
            Column(Modifier.weight(1f)) { Text(label,fontSize=15.sp,color=muted);Space(4)
                Text(value,fontFamily=Display,fontSize=if(value.length>12)17.sp else 23.sp,letterSpacing=(-.7).sp) }
        }
    }
}
@Composable fun GamingPanel(state:Live,r:Result?,running:Boolean) {
    val idle=r?.idle ?: state.idleTiming
    val log=r?.probeLog
    val trace=log?.map{it?:0.0} ?: r?.idle ?: state.timing
    val missing=if(log!=null)log.indices.filter{log[it]==null}.toSet() else if(r==null)state.gaps else emptySet()
    val ping=r?.ping ?: state.ping
    val jitter=idle.zipWithNext {a,b->abs(b-a)}.takeIf {it.isNotEmpty()}?.average()
    val rating=when {
        running -> state.phase
        state.problem!=null -> state.phase
        r==null -> "Checking your connection"
        missing.isNotEmpty() -> "Missed responses"
        r.jitter>15 -> "Uneven response"
        r.ping>60 -> "Delay likely"
        (r.penalty()?:0.0)>50 -> "Delay under load"
        else -> "Responsive"
    }
    Space(18)
    MeasureTitle(5,"Response time",violet)
    val ready=r==null && !running && state.problem==null
    if(ready) {
        Space(12)
        Text("Ready to play?",fontFamily=Display,fontSize=40.sp,letterSpacing=(-1.8).sp)
        Note("Check for lag while others stream or share files.")
    } else {
    VelocityAnimatedNumber(ping,"ms",{it.f()},82)
    Row(verticalAlignment=Alignment.CenterVertically) {Text(rating,fontFamily=Display,fontSize=18.sp)}
    }
    Space(14)
    Column(Modifier.layer(violet).padding(horizontal=17.dp,vertical=15.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Text(if(log!=null || running && state.rate!=null)"Round trips" else "Latency",fontFamily=Display,fontSize=18.sp);Tech(if(trace.isEmpty())"ms" else if(trace.lastIndex in missing)"Missed" else trace.last().ms(),violet)
        }
        if(trace.isEmpty()) Silk(violet,blue,130) else VelocityInteractiveChart(trace,"Round trips in ms",violet,height=if(r==null)135 else 90,gaps=missing)
        if(missing.isNotEmpty())Note("Missed HTTP replies · "+missing.size)
        Rule()
        if(ready) {
            Space(10)
            Note("Low latency means faster responses. Low jitter keeps them consistent.")
        } else Row(Modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {Tech("JITTER");Text(jitter?.ms()?:"—",fontFamily=Display,fontSize=23.sp)}
            val color=violet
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

    val sizeMotion=if(reduced)Modifier else Modifier.animateContentSize(tween(VelocityMotion.change))
    AnimatedContent(r,modifier=sizeMotion,transitionSpec={
        if(reduced) EnterTransition.None togetherWith ExitTransition.None
        else (fadeIn(tween(VelocityMotion.finish))+slideInVertically {it/14}) togetherWith
            (fadeOut(tween(VelocityMotion.change))+scaleOut(targetScale=.93f))
    },label="instrument resolution") { done->
        if(done==null) VelocityInstrument(state,reduced)
        else Column {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Box(Modifier.size(27.dp).background(mint.copy(.16f),CircleShape),contentAlignment=Alignment.Center){VelocityIcon(14,mint,19)}
                Text("Test complete",fontFamily=Display,fontSize=20.sp,letterSpacing=(-.6).sp)
                Spacer(Modifier.weight(1f))
                Text(done.transport,color=muted,fontSize=15.sp)
            }
            Space(12)
            Column(Modifier.fillMaxWidth().layer(tint,28).padding(horizontal=18.dp,vertical=15.dp)){
                MeasureTitle(8,"Download",tint)
                val settle=remember {Animatable(if(reduced)1f else .76f)}
                LaunchedEffect(settle){settle.animateTo(1f,spring(.92f,280f))}
                Box(Modifier.graphicsLayer{alpha=settle.value;translationY=(1-settle.value)*40.dp.toPx()}) {
                    BigValue(done.down.rate.speed(unit),unit,74)
                }
                VelocityInteractiveChart(done.down.samples,"Download Mbps",height=100)
            }
            Space(10)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                listOf(blue,violet).forEachIndexed { i,hue->
                    Column(Modifier.weight(1f).layer(hue,21).padding(13.dp)){
                        MeasureTitle(if(i==0)9 else 5,if(i==0)"Upload" else "Latency",hue)
                        Space(4)
                        val n=if(i==0)done.up.rate.speed(unit) else done.ping.f()
                        Text(n+" "+if(i==0)unit else "ms",fontFamily=Display,fontSize=if(n.length>5)20.sp else 24.sp,letterSpacing=(-.8).sp)
                        if(i==0) VelocityInteractiveChart(done.up.samples,"Upload Mbps",blue,height=56)
                        else VelocityInteractiveChart(done.idle,"Idle latency in ms",violet,height=56)
                    }
                }
            }
            Space(10)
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
            if(tall && r==null)Space(3)
        }
    }
    val controls:@Composable ()->Unit={
        Column {
            if(!gaming && r==null) Readings(state.down?:state.rate,state.rate.takeIf {state.phase=="Uploading"},flow=state.flowDirection())
            if(running) {
                LinearProgressIndicator({state.progress},Modifier.fillMaxWidth().padding(vertical=8.dp),trackColor=panel)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Tech("IDLE  "+(state.ping?.ms()?:"—"));Tech("${(state.bytes/1e6).f()} MB")
                }
                if(state.slow)Note("Still waiting for the server. You can stop at any time.")
            } else if(r==null)state.problem?.let {IssueLine(it)}
            else InsightBlock(r,model.results.collectAsStateWithLifecycle().value)
            Space(if(r==null && !running && !gaming)3 else 12)
            if(state.problem!=Problem.OFFLINE)Action(if(running)"Stop test" else if(r!=null)"Test again" else if(state.problem!=null)"Try again" else if(gaming)"Test gaming" else "Start test",running) {
                if(running) model.cancel() else {model.start(server,low,save,gaming);onStart()}
            }
            if(!running && r==null) {
                Space(17)
                Rule()
                Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    VelocityIcon(12,muted,23);Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)){
                        Text("Server",color=muted,fontSize=13.sp)
                        Text(selected,fontFamily=Display,fontSize=16.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment=Alignment.End){
                        Text("Data limit",color=muted,fontSize=13.sp)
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
