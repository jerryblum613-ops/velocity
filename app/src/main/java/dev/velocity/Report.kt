package dev.velocity

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.platform.*
import androidx.compose.animation.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import java.util.Locale
import kotlin.math.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

@Composable private fun progressOf(key:Any,delay:Int=0):State<Float>{
    val quiet=LocalMotionOff.current
    val value=remember(key,quiet){Animatable(if(quiet)1f else 0f)}
    LaunchedEffect(value){if(!quiet)value.animateTo(1f,tween(VelocityMotion.finish,delay))}
    return value.asState()
}

@Composable fun QualityPanel(r:Result){
    ScoreCard(remember(r){r.score()},r.time)
    if(r.idleLog!=null)RouteReport(r)
    if(r.probeLog?.count{it==null}==1){
        Note("One HTTP check went unanswered. It counts toward stability, but one miss cannot establish a pattern.")
        Space(8)
    }
}
@Composable fun ScoreCard(score:Score,identity:Long){
    val hue=when{score.value>=75->mint;score.value>=60->blue;score.value>=40->amber;else->errorInk}
    val tick=pulse()
    var open by rememberSaveable(identity){mutableStateOf(false)}
    val phase=progressOf(identity,VelocityMotion.touch)
    Column(Modifier.fillMaxWidth().layer(hue,20).padding(16.dp)){
        Row(Modifier.fillMaxWidth().clickable(role=Role.Button){tick();open=!open}
            .semantics{stateDescription=if(open)"Expanded" else "Collapsed"},verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(92.dp),contentAlignment=Alignment.Center){
                val base=ink.copy(.13f)
                Canvas(Modifier.fillMaxSize()){segments(phase.value*score.value/100,hue,base)}
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    Text((phase.value*score.value).roundToInt().toString(),fontFamily=Display,fontSize=29.sp,lineHeight=32.sp)
                    Tech("/ 100",size=11)
                }
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)){
                Note("Connection quality")
                Text(score.rating,fontFamily=Display,fontSize=28.sp,letterSpacing=(-1).sp)
                Text(if(score.partial)"Partial score · See why" else if(open)"Hide breakdown" else "See breakdown",color=accentText,fontSize=14.sp)
            }
            VelocityIcon(17,muted,20)
        }
        Reveal(open){
            score.dimensions().forEach { (title,value)->Line(title,value) }
            Note("Each area shows its own weighted score before overall limits. * Some measurements were missing.")
            score.factors.forEach {f->
                Space(12)
                Row {Text(f.name,Modifier.weight(1f));Tech(f.raw)}
                Space(5)
                Meter(f.points?.div(100)?:0.0,hue,0)
                Tech((f.points?.let{"${it.roundToInt()}/100  ·  ${f.weight}% weight"}?:"Excluded from score"),size=11)
            }
            Space(12)
            score.limit?.let{Note("Score capped at $it because one or more measurements crossed a quality limit.")}
            Note("Velocity estimate. Missing checks are excluded and the remaining weights are scaled up. HTTP replies describe this test only.")
            VelocityWidget("Scoring rules"){
                Note("Speed scores use log(1 + Mbps) relative to 100 down or 20 up. Delay scores fall linearly from full to zero over 20–200 ms idle, 40–300 ms busy and 5–60 ms jitter. Replies scale from 80% to 100% with at least eight checks.")
                Note("Caps of 74 / 59 / 39 apply at idle 90 / 150 / 250 ms, busy 150 / 250 / 500 ms respectively. Jitter alone never caps the score. An increase of 100 ms caps at 74. Below 97% / 90% replies with at least two misses, 5 / 2 Mbps down or 2 / 0.5 Mbps up caps at 59 / 39. Lowest cap wins.")
                Note("Excellent ≥90 · Very good ≥75 · Good ≥60 · Fair ≥40 · Poor below 40.")
            }
        }
    }
    Space(10)
}

@Composable fun Reveal(open:Boolean,content:@Composable ColumnScope.()->Unit){
    val off=LocalMotionOff.current
    AnimatedVisibility(open,enter=if(off)EnterTransition.None else expandVertically(tween(VelocityMotion.change)),
        exit=if(off)ExitTransition.None else shrinkVertically(tween(VelocityMotion.touch))){
        Column(Modifier.fillMaxWidth().padding(vertical=8.dp),content=content)
    }
}
@Composable fun Meter(fraction:Double,hue:Color,delay:Int=VelocityMotion.change){
    val progress=progressOf(Unit,delay)
    val value=easing(fraction.toFloat().coerceIn(0f,1f),"bar")
    val base=ink.copy(.10f)
    Canvas(Modifier.fillMaxWidth().height(7.dp)){
        drawRoundRect(base,cornerRadius=CornerRadius(3.dp.toPx()))
        drawRoundRect(hue,size=Size(size.width*progress.value*value.value.coerceIn(0f,1f),size.height),
            cornerRadius=CornerRadius(3.dp.toPx()))
    }
}
data class Comparison(val title:String,val value:Double,val note:String)
@Composable fun ComparisonBars(items:List<Comparison>,unit:String,color:Color){
    val max=items.maxOf {it.value}.coerceAtLeast(.001)
    var choice by remember(items){mutableIntStateOf(-1)}
    val tick=pulse()
    items.forEachIndexed {i,item->
        Column(Modifier.fillMaxWidth().clickable(role=Role.Button,onClickLabel="Show comparison details"){
            tick();choice=if(choice==i)-1 else i
        }.padding(vertical=9.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(item.title,Modifier.weight(1f),fontSize=15.sp,fontFamily=Display)
                Tech(item.value.speed(unit)+" "+unit,ink,13)
                VelocityIcon(17,muted,17)
            }
            Space(6)
            Meter(item.value/max,if(i==0)color else muted)
            Reveal(choice==i){Note(item.note)}
        }
    }
}
fun String.validNumber()=trim().replace(',','.').toDoubleOrNull()?.takeIf{it.isFinite() && it in .001..1000000.0}
@Composable fun Entry(label:String,value:String,numeric:Boolean=false,change:(String)->Unit){
    OutlinedTextField(value,{change(it.take(if(numeric)12 else 64))},Modifier.fillMaxWidth(),
        label={Text(label)},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(numeric)KeyboardType.Decimal else KeyboardType.Text))
}
@Composable fun LabelEditor(r:Result){
    val prefs=LocalContext.current.getSharedPreferences("rooms",0)
    val key=r.time.toString()
    var saved by remember(key){mutableStateOf(prefs.getString(key,"").orEmpty())}
    var draft by remember(saved){mutableStateOf(saved)}
    VelocityWidget(saved.ifBlank{"Add a location label"}){
        Entry("Room or nickname",draft){draft=it}
        TextButton({saved=draft.trim();prefs.edit().putString(key,saved).apply()}){
            Text(if(draft.isBlank())"Remove label" else "Save label")
        }
        Note("Stored on this device without coordinates.")
    }
}
@Composable fun PlanEditor(network:String,transport:String,changed:()->Unit={}){
    val prefs=LocalContext.current.getSharedPreferences("plans",0)
    val id="$transport/$network"
    var d by remember(id){mutableStateOf(prefs.getString("$id/down","").orEmpty())}
    var u by remember(id){mutableStateOf(prefs.getString("$id/up","").orEmpty())}
    var message by remember(id){mutableStateOf("")}
    Note(if(network==transport)"Android has hidden the network name. This plan applies to all $transport tests with hidden names." else "Advertised speeds for $network")
    Entry("Download · Mbps",d,true){d=it;message=""}
    Entry("Upload · Mbps",u,true){u=it;message=""}
    Row{
        TextButton({
            prefs.edit().putString("$id/down",d).putString("$id/up",u).apply()
            changed();message="Plan saved"
        },enabled=(d.isBlank() || d.validNumber()!=null) && (u.isBlank() || u.validNumber()!=null) &&
            (d.isNotBlank() || u.isNotBlank())){Text("Save plan")}
        TextButton({prefs.edit().remove("$id/down").remove("$id/up").apply();d="";u="";changed();message="Plan removed"}){Text("Remove")}
    }
    if(message.isNotEmpty())Note(message)
}

@Composable fun Benchmarks(r:Result,history:List<Result>){
    val unit=LocalUnits.current
    val prior=remember(history,r){r.comparable(history)}
    val prefs=LocalContext.current.getSharedPreferences("plans",0)
    val id=r.transport+"/"+r.network
    var revision by remember{mutableIntStateOf(0)}
    var metric by rememberSaveable {mutableStateOf("Download")}
    val up=metric=="Upload"
    val color=if(up)blue else tint
    val direction=if(up)"up" else "down"
    var code by remember{mutableStateOf(prefs.getString("country",Locale.getDefault().country).orEmpty())}
    val ref=references.find{it.code==code}
    val national=benchmark(code,r.transport,up)
    val category=if(r.transport=="Cellular")"mobile" else "fixed"
    val source=if(ref==null)"" else "DataReportal · Digital 2026 · "+ref.published
    val uri=LocalUriHandler.current
    val plan=remember(revision,id,direction){prefs.getString("$id/$direction",null)?.validNumber()}
    fun speed(v:Result)=if(up)v.up.rate else v.down.rate
    val v=speed(r)
    val usual=r.typical(prior,up)
    val count=prior.count {r.time-it.time<=30L*86400000}
    val caption=if(usual!=null && usual>0){
        val delta=((v/usual-1)*100).roundToInt()
        if(delta==0)"In line with your median" else "${abs(delta)}% "+(if(delta>0)"above" else "below")+" your median"
    }else "How you compare"
    Heading(caption)
    Chips(listOf("Download","Upload"),metric){metric=it}
    val items=buildList {
        add(Comparison("This test",v,r.date()+" · "+r.network))
        if(plan!=null)add(Comparison("Your plan",plan,"Advertised $direction speed. Change it under Internet plan."))
        if(national!=null && ref!=null)add(Comparison(ref.name+" · "+category,national,
            "$source. National median of Ookla download tests. Methods and dates differ from this test."))
        if(usual!=null)add(Comparison("30-day median",usual,"Middle value of $count earlier tests. Half the results are at or below this speed."))
        prior.firstOrNull()?.let{add(Comparison("Previous",speed(it),it.date()+" · "+it.network))}
        prior.maxByOrNull{speed(it)}?.let{add(Comparison("Prior best",speed(it),it.date()+" · Best earlier matching test."))}
    }
    if(national!=null){
        val delta=((v/national-1)*100).roundToInt()
        Space(10)
        Text((if(delta==0)"Close to" else "${abs(delta)}% "+if(delta>0)"above" else "below")+
            " the $category median in ${ref?.name}",fontFamily=Display,fontSize=18.sp)
    }
    ComparisonBars(items,unit,color)
    if(national!=null)Note(source)
    VelocityWidget(if(ref==null)"Choose a country" else "Reference country · "+ref.name){
        Note("Choose a comparison manually. Your device region is the initial suggestion. No GPS is used.")
        Chips(listOf("Personal only")+references.map{it.name},ref?.name?:"Personal only"){ name->
            code=references.find{it.name==name}?.code.orEmpty()
            prefs.edit().putString("country",code).apply()
        }
        if(ref!=null && national!=null){
            Note("Historical median of Ookla $category internet download tests reported in Digital 2026. Different sampling and servers make this approximate. A national median cannot tell you a percentile.")
            if(r.transport=="Wi-Fi")Note("Fixed broadband is a reference for home Wi-Fi. A hotspot may use cellular service instead.")
            TextButton({runCatching { uri.openUri(ref.source) }}){Text("Read "+ref.name+" report")}
        }else Note("No matching national median available. Showing personal comparisons.")
    }
    if(plan!=null){
        Text("${(100*v/plan).roundToInt()}% of advertised ${metric.lowercase()}",fontFamily=Display,fontSize=20.sp)
        Note("Wi-Fi, your device, congestion and server conditions can all affect this result.")
    }
    if(count<3)Note("The 30-day median needs three earlier matching tests. You have $count.")
    VelocityWidget("Internet plan"){PlanEditor(r.network,r.transport){revision++}}
    VelocityWidget("Which tests count?"){
        Note("Earlier tests using the same visible network, server, reported edge, IP family, timing method, mode and data limit. If Android hides network names, different connections of the same type may be grouped.")
        if(national==null)Note("No verified national comparison selected for this metric and connection type.")
    }
}

@Composable fun Practical(r:Result){
    val reveal=progressOf(r.time,VelocityMotion.finish)
    Column(Modifier.graphicsLayer {alpha=.65f+.35f*reveal.value;translationY=8.dp.toPx()*(1-reveal.value)}){
        Heading("What you can do")
        Note("Estimates for this test. Tap an activity for its targets.")
        r.activities().forEach { fit->
            val hue=when(fit.rating){"Good fit"->mint;"Limited"->errorInk;else->amber}
            var open by rememberSaveable(r.time,fit.title){mutableStateOf(false)}
            val tick=pulse()
            Row(Modifier.fillMaxWidth().clickable(role=Role.Button){open=!open;tick()}.heightIn(min=54.dp),
                verticalAlignment=Alignment.CenterVertically){
                VelocityIcon(fit.icon,ink,21)
                Spacer(Modifier.width(10.dp))
                Text(fit.title,Modifier.weight(1f),fontFamily=Display,fontSize=16.sp)
                Text(fit.rating,color=hue,fontSize=14.sp)
                VelocityIcon(17,muted,18)
            }
            Reveal(open){Note(fit.explanation)}
            Rule()
        }
    }
}
@Composable fun DownloadTime(r:Result){
    var size by rememberSaveable {mutableStateOf("10")}
    val gb=size.validNumber()
    val target=gb?.let{8000*it/r.down.rate}?.takeIf{it.isFinite()}
    val seconds by animateFloatAsState(target?.toFloat()?:0f,if(LocalMotionOff.current)snap() else tween(VelocityMotion.touch),label="download duration")
    Text(if(target==null)"Enter a size" else durationLabel(if(seconds==target.toFloat())target else seconds.toDouble()),
        fontFamily=Display,fontSize=32.sp)
    val options=listOf("1 GB video","10 GB update","50 GB game","100 GB game","200 GB custom")
    Chips(options,options.firstOrNull{it.substringBefore(' ')==size}.orEmpty()){size=it.substringBefore(' ')}
    Slider((gb?:1.0).toFloat().coerceIn(1f,200f),{size=it.roundToInt().toString()},valueRange=1f..200f,steps=198,
        modifier=Modifier.semantics{contentDescription="File size in GB"})
    Entry("Custom size · GB",size,true){size=it}
    Note("Theoretical time at ${r.down.rate.f()} Mbps using decimal GB. Server limits, overhead and shared use can make it longer.")
}
@Composable fun Intelligence(r:Result,history:List<Result>,saved:Boolean){
    Benchmarks(r,history)
    Practical(r)
    if(saved)LabelEditor(r)
    VelocityWidget("How long to download?"){DownloadTime(r)}
}

@Composable fun RoomSurvey(dbm:Int?,initial:Map<String,Int> = emptyMap(),samePath:()->Boolean){
    var points by remember {mutableStateOf(initial)}
    var name by rememberSaveable {mutableStateOf("")}
    val tick=pulse()
    Heading("Room survey")
    Note("Record a signal reading where you stand. Closer to zero is stronger. Leaving Wi-Fi ends this survey.")
    Entry("Room name",name){name=it}
    Chips(listOf("Bedroom","Kitchen","Living room"),name){name=it}
    Space(8)
    val key=name.trim()
    Action(if(dbm==null)"Signal unavailable" else (if(key in points)"Update" else "Record")+" · $dbm dBm",enabled=dbm!=null && key.isNotBlank()){
        if(dbm!=null && samePath()){points=points+(key to dbm);name=""}
    }
    if(points.isNotEmpty()){
        Space(12)
        val sorted=points.entries.sortedByDescending{it.value}
        if(sorted.first().value==sorted.last().value && sorted.size>1) Note("All readings are equal.")
        sorted.forEach{(room,level)->
            val tag=when{
                sorted.first().value==sorted.last().value->""
                level==sorted.first().value->" · Strongest"
                level==sorted.last().value->" · Weakest"
                else->""
            }
            Row(Modifier.fillMaxWidth().clickable{tick();name=room}.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                VelocityIcon(7,if(level< -75)amber else blue,21)
                Spacer(Modifier.width(10.dp))
                Text(room+tag,Modifier.weight(1f),fontFamily=Display)
                Tech("$level dBm")
            }
            Meter(((level+100)/65.0).coerceIn(.02,1.0),if(level< -75)amber else blue,0)
        }
        TextButton({points=emptyMap()}){Text("Clear survey")}
    }
}

@Composable fun ComparePair(picked:List<Result>,unit:String){
    val labels=LocalContext.current.getSharedPreferences("rooms",0)
    val a=picked.first()
    val b=picked.last()
    val colors=listOf(tint,blue)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
        picked.forEachIndexed{i,r->
            Column(Modifier.weight(1f)){
                Tech(if(i==0)"A" else "B",colors[i])
                Text(labels.getString(r.time.toString(),"").orEmpty().ifBlank{r.network},fontFamily=Display,fontSize=20.sp)
                Note(r.transport)
                Tech(r.date(),size=11)
                VelocityInteractiveChart(r.down.samples,"Download Mbps",colors[i],height=74)
            }
        }
    }
    if(a.gaming!=b.gaming || a.lowData!=b.lowData || !a.sameEndpoint(b))Note("These tests used different settings or servers.")
    @Composable fun row(title:String,x:Double?,y:Double?,suffix:String,higher:Boolean=true){
        fun fmt(v:Double?)=when{
            v==null->"Unavailable"
            suffix=="dBm"->v.toInt().toString()+" dBm"
            suffix=="ms"->v.ms()
            else->v.speed(unit)+" "+unit
        }
        Space(16)
        Text(title,fontFamily=Display,fontSize=17.sp)
        Space(8)
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            listOf(x,y).forEachIndexed{i,v->
                Column(Modifier.weight(1f)){
                    Text(fmt(v),fontFamily=Display,fontSize=19.sp)
                    val f=when{
                        v==null->0.0
                        suffix=="dBm"->(v+160)/160
                        else ->v/max(.001,max(x?:0.0,y?:0.0))
                    }
                    Meter(f,colors[i])
                }
            }
        }
        Space(6)
        if(x!=null && y!=null){
            val diff=abs(x-y)
            val winner=if((y>x)==higher)"B" else "A"
            val delta=if(suffix=="dBm")"${diff.toInt()} dB" else fmt(diff)
            Note(when{
                x==y->"Same reading"
                suffix=="dBm" && (a.transport!=b.transport || a.transport!="Wi-Fi")->"Radio signal scales may differ."
                suffix=="dBm"->"$winner is stronger by $delta"
                higher->"$winner is faster by $delta"
                else->"$winner is lower by $delta"
            })
        }
    }
    row("Download",a.down.rate,b.down.rate,unit)
    row("Upload",a.up.rate,b.up.rate,unit)
    row("Idle latency",a.ping,b.ping,"ms",false)
    row("Jitter",a.jitter,b.jitter,"ms",false)
    row("Signal at start",a.signal?.toDouble(),b.signal?.toDouble(),"dBm")
    Space()
}

@Composable private fun RouteReport(r:Result){
    val wifi=r.transport=="Wi-Fi"
    val edges=r.edgeSet()
    val server=r.stations?.name?:if(r.server==EDGE)"Cloudflare" else r.server.removePrefix("https://")
    val edge=edges.joinToString(" / ")
    val heading=if(edge.isEmpty())server else "$server · $edge"
    if(r.timings!=null){
        val raw=median(r.timings.readings.take(r.idleLog?.size?:0).mapNotNull{it?.httpMs})
        if(r.timings.adjusted)PairStats("Est. network delay",r.ping.ms(),"HTTP response",raw.ms())
        else Line("Idle HTTP delay",r.ping.ms())
    }
    if(wifi){
        PairStats("Router jitter",r.router?.jitter.ms(),"Server jitter",r.jitter.ms())
    }
    if(edges.size>1)Note("The serving edge changed. Repeat before comparing these timings.")
    if(r.stations!=null && r.stations.name==null)Note("Used Cloudflare because no selected LibreSpeed server passed the checks.")
    VelocityWidget("Test route · $heading"){
        r.stations?.let { report->
            if(report.name!=null)Note("LibreSpeed · ${r.server}")
            report.trials.forEach { Line(it.label,it.medianMs?.ms()?:"Unavailable") }
            Note("Three warm HTTP checks per available server. Lower delay can help responsiveness, but doesn’t guarantee more bandwidth.")
            Space(10)
        }
        if(wifi){
            PairStats("Router delay",r.router?.delay.ms(),"Server delay",r.ping.ms())
            if(r.router==null)Note("No reliable router reading. Some devices and routers block local echo, and IPv6-only networks have no IPv4 gateway.")
            else{
                Note("Local echo · ${r.router.times.filterNotNull().size} of ${r.router.times.size} replies. The router may give echo a lower priority than ordinary traffic.")
                Note("Router times in ms · "+r.router.times.joinToString { it?.f()?:"miss" })
            }
            Space(10)
        }
        r.tcpSetup?.takeIf{it.size>=3}?.let{
            Line("TCP connect",median(it).ms())
            Note("Median of ${it.size} actual socket connections before TLS. This includes local scheduling and excludes HTTP processing.")
        }
        if(r.timings?.adjusted==true)Note("Estimated network delay excludes the processing time Cloudflare reported for each reply. HTTP response includes it.")
        else Note("No complete set of server timings. These HTTP readings include server work.")
        Note("Delay is the time for a round trip. Jitter is how much it varies. The score uses the server path, including the network beyond your router.")
        r.route?.let { route->
            Line("Selected route",route.selected)
            if(route.trials.size>1){
                route.trials.forEach{trial->Line(listOfNotNull(trial.label,trial.edge).joinToString(" · "),trial.medianMs.ms())}
                Note("Selection used the lowest available median of three warm checks. The test then took fresh readings. Different addresses may reach the same edge.")
            }else Note("Only one address was returned. A closer server may exist on another network.")
        }?:Note(if(r.server==EDGE)"The system controls this route." else "Using your chosen server.")
        if(r.server==EDGE)Note("Cloudflare routes traffic automatically. An edge code identifies a serving location, without measuring geographic distance.")
    }
    Space(8)
}
