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
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.window.Popup

@Composable fun VelocityInteractiveChart(data:List<Double>,label:String,color:Color=tint,selected:Int=-1,
                      height:Int=126,second:List<Double> = emptyList(),gaps:Set<Int> = emptySet(),
                      onPick:(Int)->Unit={}) {
    var cursor by remember(label){mutableIntStateOf(-1)}
    var zoom by remember(label){mutableFloatStateOf(1f)}
    var origin by remember(label){mutableFloatStateOf(0f)}
    val n=data.size
    val span=(n/zoom).roundToInt().coerceIn(min(4,n),n)
    val start=origin.roundToInt().coerceIn(0,n-span)
    val total by rememberUpdatedState(n)
    val latest by rememberUpdatedState(Triple(start,span,onPick))
    val tap=pulse()
    val unit=LocalUnits.current
    val active=if(selected>=0)selected else cursor
    fun format(v:Double)=when {
        "dBm" in label -> v.toInt().toString()+" dBm"
        "ms" in label || label=="Latency" || label=="Jitter" -> v.ms()
        else -> v.speed(unit)+" "+unit
    }
    fun reading(i:Int)=if(i in gaps)"Interrupted" else format(data[i])+
        (second.getOrNull(i)?.let {"  /  "+format(it)}?:"")
    val gestures=Modifier.pointerInput(label,n>0) {
        if(n==0)return@pointerInput
        awaitEachGesture {
            val down=awaitFirstDown()
            var dragging=false
            var multi=false
            while(true) {
                val event=awaitPointerEvent()
                val finger=event.changes.first()
                if(finger.isConsumed) break
                val (first,count,callback)=latest
                if(count==0)break
                if(event.changes.size>1){
                    multi=true
                    val x=(event.calculateCentroid(useCurrent=false).x/size.width).coerceIn(0f,1f)
                    val factor=event.calculateZoom().takeIf {it.isFinite()}?:1f
                    zoom=(zoom*factor).coerceIn(1f,max(1f,total/4f))
                    origin=(origin+x*(count-total/zoom)-event.calculatePan().x/size.width*count)
                        .coerceIn(0f,max(0f,total-total/zoom))
                    event.changes.forEach {it.consume()}
                } else if(!multi) {
                    val delta=finger.position-down.position
                    if(!dragging && delta.getDistance()>viewConfiguration.touchSlop){
                        if(abs(delta.y)>abs(delta.x))break
                        dragging=true
                    }
                    if(dragging || !finger.pressed){
                        val next=first+((count-1)*(finger.position.x/size.width).coerceIn(0f,1f)).roundToInt()
                        if(next!=cursor){
                            tap()
                            cursor=next
                            callback(next)
                        }
                        finger.consume()
                    }
                }
                if(event.changes.none{it.pressed})break
            }
        }
    }
    Box(Modifier.fillMaxWidth()) {
        val visible=start until start+span
        VelocityWaveform(data.subList(start,start+span),label,color,if(active in visible)active-start else -1,
            height,if(second.size==n)second.subList(start,start+span) else emptyList(),
            gaps.filter { it in visible }.map {it-start}.toSet(),gestures.semantics {
                if(n>0){
                    val i=if(active in visible)active else visible.last
                    stateDescription="Sample ${i+1} of $n, "+reading(i)
                    progressBarRangeInfo=ProgressBarRangeInfo(i.toFloat(),start.toFloat()..visible.last.toFloat())
                    setProgress {cursor=it.roundToInt().coerceIn(visible);onPick(cursor);true}
                }
            })
        if(cursor in visible && active in visible){
            Popup(alignment=Alignment.TopCenter,offset=IntOffset(0,with(LocalDensity.current){(-26).dp.roundToPx()}),
                onDismissRequest={cursor=-1}) {
                Text("#${active+1}  "+reading(active),color=surface,fontFamily=mono,fontSize=12.sp,
                    modifier=Modifier.background(ink,RoundedCornerShape(6.dp)).clickable {cursor=-1}.padding(6.dp))
            }
        }
        if(zoom>1f)TextButton({zoom=1f;origin=0f;cursor=-1},Modifier.align(Alignment.BottomEnd)){
            Text("Reset zoom",color=accentText,modifier=Modifier.background(surface))
        }
    }
}

@Composable private fun VelocityWaveform(data:List<Double>,label:String,color:Color,selected:Int,
                      height:Int,second:List<Double>,gaps:Set<Int>,input:Modifier) {
    val guide=muted
    val other=if(label=="Upload")tint else blue
    val off=LocalMotionOff.current
    val reveal=remember { Animatable(if(off)1f else 0f) }
    val expanded=remember {Animatable(1f)}
    val failed=errorInk
    LaunchedEffect(selected,off){
        if(selected>=0 && !off){
            expanded.snapTo(1.55f)
            expanded.animateTo(1f,tween(VelocityMotion.touch))
        }
    }
    val beat=remember {Animatable(1f)}
    var old by remember {mutableStateOf(data)}
    LaunchedEffect(data,off){
        if(old!=data && !off && selected<0){
            old=data
            beat.snapTo(0f)
            beat.animateTo(1f,tween(VelocityMotion.finish))
        } else old=data
    }
    LaunchedEffect(off,data.isEmpty()) { if(off)reveal.snapTo(1f) else if(data.isNotEmpty())reveal.animateTo(1f,tween(420)) }
    val dots=remember {List(205){Offset((it%41)/40f,(it/41)/4f)}}
    Canvas(input.fillMaxWidth().height(height.dp).padding(vertical=9.dp,horizontal=5.dp).semantics {
        val valid=data.filterIndexed { i,_ -> i !in gaps }
        contentDescription=label+if(valid.isEmpty()) ", no valid samples" else ", range ${valid.min().f()} to ${valid.max().f()}"
    }) {
        val w=size.width
        val h=size.height
        drawPoints(dots.map {Offset(it.x*w,it.y*h)},PointMode.Points,guide.copy(.30f),1.64.dp.toPx(),StrokeCap.Round)
        if(data.isEmpty())return@Canvas
        val maxVal=max(data.max(),second.maxOrNull()?:data.max())
        val minVal=min(data.min(),second.minOrNull()?:data.min())
        val floor=if(minVal<0) minVal-3 else minVal*.80
        val range=max(.01,maxVal-floor)
        fun point(list:List<Double>,i:Int)=Offset(w*i/max(1,list.lastIndex),h*(.94f-.87f*((list[i]-floor)/range).toFloat()))
        fun series(list:List<Double>,stroke:Color,primary:Boolean) {
            val path=Path()
            list.indices.forEach { i->
                val p=point(list,i)
                if(i==0 || i in gaps || (i-1) in gaps)path.moveTo(p.x,p.y) else path.lineTo(p.x,p.y)
            }
            drawPath(path,stroke,style=Stroke((if(primary)3.2f else 2.1f).dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
            if(primary && gaps.isEmpty()){
                path.lineTo(point(list,list.lastIndex).x,h);path.lineTo(0f,h);path.close()
                drawPath(path,Brush.verticalGradient(listOf(color.copy(.31f),Color.Transparent)))
            }
            val idx=if(selected in list.indices)selected else list.lastIndex
            if(idx !in gaps){
                val p=point(list,idx)
                val x=p.x
                if(primary && selected>=0)drawLine(guide,Offset(x,0f),Offset(x,h))
                drawCircle(stroke.copy(.19f),9.dp.toPx(),p)
                drawCircle(stroke,4.dp.toPx()*expanded.value,p)
                if(primary && selected<0 && beat.value<1f) pulseRing(stroke,beat.value,p,26.dp.toPx())
            }
        }
        clipRect(right=(w+10.dp.toPx())*reveal.value,left=-10.dp.toPx()) {
            if(second.isNotEmpty()) series(second,other.copy(.86f),false)
            series(data,color,true)
            gaps.forEach { if(it in data.indices)drawCircle(failed,4.dp.toPx(),Offset(point(data,it).x,h)) }
        }
    }
}

// Decorative silk folds are confined to empty states. Live traces only use measurements.
@Composable fun Silk(color:Color,end:Color,height:Int=90) {
    Canvas(Modifier.fillMaxWidth().height(height.dp).graphicsLayer()){
        val w=size.width
        val h=size.height
        val gradient=Brush.horizontalGradient(listOf(Color.Transparent,color,end,Color.Transparent))
        repeat(23){i->
            val f=i/22f
            val p=Path().apply {
                moveTo(0f,h*(.47f+.12f*f))
                cubicTo(w*.22f,h*(1.38f-f),w*.31f,h*(-.58f+1.8f*f),w*.52f,h*.5f)
                cubicTo(w*.68f,h*(1.29f-1.7f*f),w*.78f,h*(-.24f+f),w,h*.52f)
            }
            drawPath(p,gradient,alpha=.28f+.55f*f,style=Stroke((.65f+.65f*f).dp.toPx()))
        }
    }
}
@Composable fun VelocityInstrument(live:Live,reduced:Boolean) {
    val unit=LocalUnits.current
    val ready=live.phase=="Ready" || live.problem!=null
    val up=live.phase=="Uploading"
    val rate=live.rate
    val base=ink
    val back=surface
    val night=LocalNight.current
    val main=when {
        live.problem!=null -> amber
        up -> blue
        ready || live.phase=="Downloading" -> tint
        else -> violet
    }
    val end=when {
        up -> Color(0xff56e3e6)
        main==violet -> Color(0xffee91ee)
        else -> Color(0xffffb366)
    }
    val preparing=live.phase=="Connecting"
    val lit=animateFloatAsState(if(ready)0f else 1f,if(reduced)snap() else tween(VelocityMotion.change),label="activate")
    val seek=if(preparing && !reduced) rememberInfiniteTransition(label="prepare").animateFloat(0f,1f,
        infiniteRepeatable(tween(930),RepeatMode.Reverse),label="contact") else null
    val fraction=(ln(1+(rate?:0.0))/ln(2501.0)).toFloat().coerceIn(0f,1f)
    val sweep=easing(fraction,"throughput")
    val animated=animateFloatAsState((rate?:0.0).toFloat(),if(reduced)snap() else tween(160,easing=LinearEasing),label="rate")
    BoxWithConstraints(Modifier.fillMaxWidth().wrapContentWidth().widthIn(max=444.dp).fillMaxWidth().aspectRatio(1.21f),
        contentAlignment=Alignment.Center) {
        val width=maxWidth.value
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val w=size.width
            val c=Offset(w*.5f,w*.46f)
            val radius=w*.397f
            val start=142f
            val origin=c-Offset(radius,radius)
            val bounds=Size(2*radius,2*radius)
            val gradient=Brush.horizontalGradient(listOf(main,androidx.compose.ui.graphics.lerp(main,end,.38f),end))
            drawCircle(Brush.radialGradient(listOf(main.copy(.018f),main.copy(if(night).17f else .12f),Color.Transparent),
                c,w*.5f),w*.5f,c)
            drawArc(base.copy(.085f),start,256f,false,origin,bounds,style=Stroke(.086f*w,cap=StrokeCap.Round))
            if(ready && live.problem==null){
                drawArc(gradient,start,256f,false,origin,bounds,style=Stroke(.085f*w,cap=StrokeCap.Round))
                drawArc(Color.White.copy(.27f),start,256f,false,origin-Offset(.036f*w,.036f*w),
                    Size(bounds.width+.072f*w,bounds.height+.072f*w),style=Stroke(.0035f*w,cap=StrokeCap.Round))
            }
            repeat(65){i->
                val a=(start+i*4)*PI/180.0
                val v=Offset(cos(a).toFloat(),sin(a).toFloat())
                val major=i%8==0
                drawLine(if(!ready && i/65f<lit.value)main.copy(if(major).94f else .55f) else base.copy(if(major).68f else .32f),c+v*(w*.336f),c+v*(w*if(major).305f else .323f),
                    if(major)w*.005f else w*.003f,StrokeCap.Round)
                if(major)drawCircle(main.copy(.8f),w*.004f,c+v*(w*.469f))
            }
        }
        if(seek!=null) Canvas(Modifier.fillMaxSize()){
            val a=(142+256*seek.value)*PI/180
            val w=size.width
            drawCircle(main,w*.021f,Offset(.5f,.46f)*w+Offset(cos(a).toFloat(),sin(a).toFloat())*(w*.397f))
        }
        if(!ready && (rate!=null || live.phase=="Downloading" || up)){
            Canvas(Modifier.fillMaxSize()) {
                val w=size.width
                val c=Offset(w*.5f,w*.46f)
                val radius=w*.397f
                val f=sweep.value.coerceIn(0f,1f)
                val a=(142+256*f)*PI/180.0
                val cursor=c+Offset(cos(a).toFloat(),sin(a).toFloat())*radius
                drawArc(Brush.horizontalGradient(listOf(main,end)),142f,256f*f,false,
                    c-Offset(radius,radius),Size(2*radius,2*radius),style=Stroke(.085f*w,cap=StrokeCap.Round))
                drawCircle(back,w*.034f,cursor)
                drawCircle(main,w*.02f,cursor)
            }
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.padding(top=(width*.062f).dp)){
            if(ready){
                VelocityIcon(if(live.problem==null)4 else 12,main,34)
                val font=width*if(live.problem!=null).096f else .169f
                Text(live.problem?.title?:"Ready",fontFamily=Display,fontSize=font.sp,
                    letterSpacing=(-font*.055f).sp,lineHeight=(font*1.18f).sp)
                Text(if(live.problem==null)"Internet speed" else "Speed test",color=muted,fontSize=16.sp)
            } else {
                MeasureTitle(if(rate==null && !up)21 else if(up)9 else 8,live.phase,main,live.flowDirection()>=0)
                DialDigits(rate,animated,unit,up,live,width)
                Text(if(rate!=null || up || live.phase=="Downloading")unit else if(live.phase=="Connecting")"Finding a server" else "ms",fontSize=16.sp,color=muted)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(if(ready).56f else .49f)) {
            if(ready)Silk(main,if(live.problem!=null)main else violet,(width*.176f).toInt())
            else if(live.trace.isNotEmpty())VelocityInteractiveChart(live.trace,"Live goodput in Mbps",main,height=(width*.18f).toInt())
            else if(live.timing.isNotEmpty() && live.phase=="Idle latency")VelocityInteractiveChart(live.timing,"Idle latency in ms",violet,height=(width*.18f).toInt())
        }
    }
}
@Composable fun SignalBars(dbm:Int?,wifi:Boolean=true) {
    val min=if(wifi)-96 else -132
    val max=if(wifi)-38 else -72
    val level=easing(if(dbm==null)0f else ((dbm-min).toFloat()/(max-min)).coerceIn(.02f,1f),"signal")
    val high=when {dbm==null->muted;dbm<if(wifi)-75 else -110->amber;else->mint}
    val low=ink.copy(.14f)
    Canvas(Modifier.fillMaxWidth().height(79.dp).semantics {contentDescription=dbm?.let{"$it dBm"}?:"Signal unavailable"}) {
        val step=size.width/42
        repeat(42) {i->
            val bar=size.height*(.13f+.87f*i/41)
            drawRect(if(i/42f<level.value)high else low,Offset(i*step,size.height-bar),Size(step*.68f,bar))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top=6.dp),horizontalArrangement=Arrangement.SpaceBetween){
        Tech("WEAK"); Tech("STRONG")
    }
}


@Composable private fun DialDigits(rate:Double?,animated:State<Float>,unit:String,up:Boolean,live:Live,width:Float) {
    val number=if(rate!=null)animated.value.toDouble().speed(unit)
        else if(up || live.phase=="Downloading")"···" else live.ping?.f()?:"···"
    val font=min(96f,width*min(.225f,.88f/number.length))
    Text(number,fontFamily=Display,fontSize=font.sp,lineHeight=(font*1.19f).sp,
        letterSpacing=(-font*.045f).sp,maxLines=1)
}
