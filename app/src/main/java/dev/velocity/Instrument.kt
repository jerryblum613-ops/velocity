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

@Composable fun Graph(data:List<Double>,label:String,color:Color=tint,selected:Int=-1,
                      height:Int=126,second:List<Double> = emptyList(),gaps:Set<Int> = emptySet()) {
    val guide=muted
    val other=ink
    val reveal=remember { Animatable(0f) }
    val off=MotionOff.current
    LaunchedEffect(off,data.isEmpty()) { if(off)reveal.snapTo(1f) else if(data.isNotEmpty())reveal.animateTo(1f,tween(420)) }
    Canvas(Modifier.fillMaxWidth().height(height.dp).padding(vertical=9.dp,horizontal=5.dp).semantics {
        contentDescription=label+if(data.isEmpty()) ", waiting for samples" else ", range ${data.min().f()} to ${data.max().f()}"
    }) {
        val w=size.width
        val h=size.height
        repeat(5) { i->repeat(41) { j->drawCircle(guide.copy(.30f),.82.dp.toPx(),Offset(w*j/40,h*i/4)) } }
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
                if(primary && selected>=0)drawLine(guide,Offset(p.x,0f),Offset(p.x,h))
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

@Composable fun Gauge(live:Live,reduced:Boolean) {
    val unit=LocalUnits.current
    val ready=live.phase=="Ready" || (live.rate==null && live.progress==0f && live.phase!="Connecting")
    val up=live.phase=="Uploading"
    val rate=live.rate
    val base=ink
    val guide=muted
    val accent=tint
    val back=surface
    val night=Night.current
    val fraction=(ln(1+(rate?:0.0))/ln(2501.0)).toFloat().coerceIn(0f,1f)
    val sweep=easing(if(ready)0f else if(rate==null)live.progress else fraction,"sweep")
    val animated=animateFloatAsState((rate?:0.0).toFloat(),if(reduced)snap() else tween(185,easing=LinearEasing),label="rate")
    val paint=remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign=android.graphics.Paint.Align.CENTER
        typeface=android.graphics.Typeface.MONOSPACE
    } }
    BoxWithConstraints(Modifier.fillMaxWidth().wrapContentWidth().widthIn(max=444.dp).fillMaxWidth().aspectRatio(1.14f),
        contentAlignment=Alignment.Center) {
        val width=maxWidth.value
        Canvas(Modifier.fillMaxSize()) {
            val w=size.width
            val c=Offset(w*.5f,w*.495f)
            val start=137f
            fun pos(t:Float,r:Float):Offset {
                val angle=(start+t*266f)*PI/180
                return c+Offset(cos(angle).toFloat(),sin(angle).toFloat())*w*r
            }
            val f=sweep.value
            val active=if(up)base else accent
            val rim=if(night)Color(0xff343934) else Color(0xffc9cdc1)
            // Stippled inner field with a clear center for the readout.
            for(y in -15..15) for(x in -16..16) {
                val r2=x*x+y*y
                if(r2 in 155..243 && abs(y)>5) {
                    drawCircle(base.copy(if(night).16f else .18f),w*.0021f,c+Offset(x*w*.021f,y*w*.021f))
                }
            }
            val radius=w*.432f
            val bounds=Size(radius*2,radius*2)
            val corner=c-Offset(radius,radius)
            repeat(68) { i->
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
            repeat(137) { i->
                val t=i/136f
                drawLine(if(t<=f)active else guide.copy(if(i%8==0) .9f else .52f),
                    pos(t,.477f),pos(t,if(i%8==0).497f else .485f),if(i%8==0)w*.004f else w*.002f)
            }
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
            drawLine(back,pos(f,.393f),pos(f,.493f),w*.017f)
            drawLine(active,pos(f,.387f),pos(f,.494f),w*.010f)
            drawCircle(active,w*.009f,pos(f,.38f))
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.padding(top=(width*.077f).dp)) {
            if(ready) {
                Mark(4,accent,38)
                Text("Ready",fontFamily=Display,fontSize=(width*.176f).coerceAtMost(78f).sp,
                    letterSpacing=(-3.8).sp,lineHeight=(width*.214f).sp)
                Tech("SPEED  /  $unit",guide)
            } else {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Mark(if(rate==null)5 else if(up)9 else 8,accent,17)
                    Tech(live.phase.uppercase(),accent)
                }
                val number=if(rate!=null)animated.value.toDouble().speed(unit) else live.ping?.f()?:"···"
                val font=min(98f,width*min(.253f,1.01f/number.length))
                Text(number,fontFamily=Display,fontSize=font.sp,lineHeight=(font*1.19f).sp,
                    letterSpacing=(-font*.045f).sp,maxLines=1)
                Tech(if(rate==null)"ms" else unit,base,15)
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

