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

@Composable fun Graph(data:List<Double>,label:String,color:Color=tint,selected:Int=-1,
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
                            if(!dragging || cursor<0)tap()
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
        Plot(data.subList(start,start+span),label,color,if(active in visible)active-start else -1,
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

@Composable private fun Plot(data:List<Double>,label:String,color:Color,selected:Int,
                      height:Int,second:List<Double>,gaps:Set<Int>,input:Modifier) {
    val guide=muted
    val other=ink
    val off=LocalMotionOff.current
    val reveal=remember { Animatable(if(off)1f else 0f) }
    val marker=easing(max(0,selected).toFloat(),"sample")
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
            drawPath(path,stroke,style=Stroke((if(primary)2.5f else 1.6f).dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
            if(primary && gaps.isEmpty()){
                path.lineTo(point(list,list.lastIndex).x,h);path.lineTo(0f,h);path.close()
                drawPath(path,Brush.verticalGradient(listOf(color.copy(.17f),Color.Transparent)))
            }
            val idx=if(selected in list.indices)selected else list.lastIndex
            if(idx !in gaps){
                val p=point(list,idx)
                val x=w*marker.value/max(1,list.lastIndex)
                if(primary && selected>=0)drawLine(guide,Offset(x,0f),Offset(x,h))
                drawCircle(stroke.copy(.19f),9.dp.toPx(),p)
                drawCircle(stroke,4.dp.toPx(),p)
            }
        }
        clipRect(right=(w+10.dp.toPx())*reveal.value,left=-10.dp.toPx()) {
            if(second.isNotEmpty()) series(second,other.copy(.65f),false)
            series(data,color,true)
            gaps.forEach { if(it in data.indices)drawCircle(guide,3.dp.toPx(),Offset(point(data,it).x,h)) }
        }
    }
}

private val angles=Array(137) {
    val a=(137+it*266.0/136)*PI/180
    Offset(cos(a).toFloat(),sin(a).toFloat())
}
@Composable fun Gauge(live:Live,reduced:Boolean) {
    val unit=LocalUnits.current
    val ready=live.phase=="Ready" || live.problem!=null
    val up=live.phase=="Uploading"
    val rate=live.rate
    val base=ink
    val guide=muted
    val accent=tint
    val back=surface
    val night=LocalNight.current
    val fraction=(ln(1+(rate?:0.0))/ln(2501.0)).toFloat().coerceIn(0f,1f)
    val sweep=key(up){easing(if(ready)0f else fraction,"sweep")}
    val animated=key(live.phase){animateFloatAsState((rate?:0.0).toFloat(),if(reduced)snap() else tween(185,easing=LinearEasing),label="rate")}
    val paint=remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign=android.graphics.Paint.Align.CENTER
        typeface=android.graphics.Typeface.MONOSPACE
    } }
    BoxWithConstraints(Modifier.fillMaxWidth().wrapContentWidth().widthIn(max=444.dp).fillMaxWidth().aspectRatio(1.14f),
        contentAlignment=Alignment.Center) {
        val width=maxWidth.value
        @Composable fun Rim(dynamic:Boolean) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val w=size.width
            val c=Offset(w*.5f,w*.495f)
            val start=137f
            val ticks=angles
            fun pos(t:Float,r:Float):Offset {
                val angle=(start+t*266f)*PI/180
                return c+Offset(cos(angle).toFloat(),sin(angle).toFloat())*w*r
            }
            val f=if(dynamic)sweep.value else 0f
            val active=if(up)base else accent
            val rim=if(night)Color(0xff36373b) else Color(0xffd0ccc7)
            // Stippled inner field with a clear center for the readout.
            if(!dynamic)for(y in -15..15) for(x in -16..16) {
                val r2=x*x+y*y
                if(r2 in 155..243 && abs(y)>5) {
                    drawCircle(base.copy(if(night).16f else .18f),w*.0021f,c+Offset(x*w*.021f,y*w*.021f))
                }
            }
            val radius=w*.432f
            val bounds=Size(radius*2,radius*2)
            val corner=c-Offset(radius,radius)
            repeat(if(dynamic)ceil(f*68).toInt().coerceIn(0,68) else 68) { i->
                val t=i/68f
                val lit=t<f
                val strength=if(i%4==0).96f else .76f
                drawArc(if(lit)active else rim.copy(strength),start+t*266,3.16f,false,
                    corner,bounds,style=Stroke(w*.073f))
            }
            if(f>0) {
                val r=w*.386f
                drawArc(active,start,266*f,false,c-Offset(r,r),Size(2*r,2*r),style=Stroke(w*.006f))
            }
            repeat(if(dynamic)(f*136+1).toInt().coerceIn(0,137) else 137) { i->
                val t=i/136f
                drawLine(if(t<=f)active else guide.copy(if(i%8==0) .9f else .52f),
                    c+ticks[i]*(w*.477f),c+ticks[i]*(w*if(i%8==0).497f else .485f),if(i%8==0)w*.004f else w*.002f)
            }
            if(!dynamic){
            paint.textSize=w*.032f
            paint.color=guide.toArgb()
            (if(unit=="Mbps")listOf(0,1,10,50,250,1000,2500) else listOf(0,10,50,250,1000,2500)).forEach { speed->
                val t=(ln(speed+1.0)/ln(2501.0)).toFloat()
                val p=pos(t,.352f)
                val label=when(unit){
                    "Gbps"->(speed/1000.0).toString().removeSuffix(".0")
                    "MB/s"->(speed/8.0).toString().removeSuffix(".0")
                    else->speed.toString()
                }
                drawContext.canvas.nativeCanvas.drawText(label,p.x,p.y+paint.textSize*.33f,paint)
            }
            } else {
            drawLine(back,pos(f,.393f),pos(f,.493f),w*.017f)
            drawLine(active,pos(f,.387f),pos(f,.494f),w*.010f)
            drawCircle(active,w*.009f,pos(f,.38f))
            }
        }
        }
        Rim(false)
        Rim(true)
        Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.padding(top=(width*.077f).dp)) {
            if(ready) {
                Mark(4,accent,38)
                Text(live.problem?.title?:"Ready",fontFamily=Display,fontSize=(width*if(live.problem!=null).105f else .176f).coerceAtMost(78f).sp,
                    letterSpacing=if(live.problem!=null)(-1.55).sp else (-3.8).sp,lineHeight=(width*.214f).sp)
                Tech("SPEED  /  $unit",guide)
            } else {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Mark(if(rate==null)5 else if(up)9 else 8,accent,17)
                    Crossfade(live.phase,animationSpec=if(reduced)snap() else tween(Motion.touch),label="stage") {
                        Tech(it.uppercase(),accent)
                    }
                }
                DialDigits(rate,animated,unit,up,live,width)
                Tech(if(rate!=null || up || live.phase=="Downloading")unit else if(live.phase=="Connecting")"SERVER" else "ms",base,15)
            }
        }
        if(!ready) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.375f)) {
            if(live.trace.isNotEmpty())Graph(live.trace,"Live goodput in Mbps",if(up)ink else tint,height=59)
            else if(live.timing.isNotEmpty())Graph(live.timing,"Idle latency in ms",height=59)
        }
    }
}

@Composable fun SignalBars(dbm:Int?,wifi:Boolean=true) {
    val min=if(wifi)-96 else -132
    val max=if(wifi)-38 else -72
    val level=easing(if(dbm==null)0f else ((dbm-min).toFloat()/(max-min)).coerceIn(.02f,1f),"signal")
    val high=tint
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
    val font=min(98f,width*min(.253f,1.01f/number.length))
    Text(number,fontFamily=Display,fontSize=font.sp,lineHeight=(font*1.19f).sp,
        letterSpacing=(-font*.045f).sp,maxLines=1)
}
