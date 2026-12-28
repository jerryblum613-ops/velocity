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
import java.util.Locale
import kotlin.math.*

val Blue=Color(0xFF2473FF)
val Cyan=Color(0xFF1ADFFF)
val ink @Composable get()=MaterialTheme.colorScheme.onSurface
val muted @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant
val tint @Composable get()=MaterialTheme.colorScheme.primary
val panel @Composable get()=MaterialTheme.colorScheme.surfaceContainer
val LocalUnits=compositionLocalOf { "Mbps" }
fun Double.f()=String.format(Locale.US,if(abs(this)<10) "%.2f" else "%.1f",this)
fun Double?.ms()=this?.let { it.f()+" ms" } ?: "Unavailable"
fun Double?.speed(unit:String)=this?.let { (it/when(unit){"MB/s"->8.0;"Gbps"->1000.0;else->1.0})
    .let { n->if(unit=="Gbps") "%.3f".format(Locale.US,n) else n.f() } } ?: "—"

@Composable fun Heading(label:String) {
    Text(label,Modifier.padding(top=18.dp,bottom=8.dp),fontSize=19.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.5).sp)
}
@Composable fun Note(label:String)=Text(label,color=muted,fontSize=14.sp,lineHeight=21.sp)
@Composable fun Line(key:String,value:String) {
    Row(Modifier.fillMaxWidth().padding(vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(key,Modifier.weight(1f),color=muted)
        Text(value,Modifier.weight(1.35f),fontWeight=FontWeight.Medium,textAlign=androidx.compose.ui.text.style.TextAlign.End)
    }
}
@Composable fun Chips(values:List<String>,selected:String,onSelect:(String)->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        values.forEach { FilterChip(it==selected,{onSelect(it)},{Text(it)},shape=CircleShape) }
    }
}
@Composable fun Readings(d:Double?,u:Double?) {
    val unit=LocalUnits.current
    Row(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(24.dp)).padding(vertical=16.dp),
        verticalAlignment=Alignment.CenterVertically) {
        listOf(d,u).forEachIndexed { i,v ->
            if(i==1) VerticalDivider(Modifier.height(46.dp),color=muted.copy(.2f))
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(if(i==0) "↓  Download" else "↑  Upload",color=tint,fontSize=14.sp,fontWeight=FontWeight.Medium)
                Text(v.speed(unit),fontSize=29.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-1).sp)
                Note(unit)
            }
        }
    }
}
@Composable fun Graph(data:List<Double>,label:String,color:Color=tint,selected:Int=-1) {
    val grid=muted.copy(.18f)
    Canvas(Modifier.fillMaxWidth().height(104.dp).padding(vertical=10.dp).semantics {
        contentDescription=label+if(data.isEmpty()) ", no samples" else ", range ${data.min().f()} to ${data.max().f()}"
    }) {
        val w=size.width
        val h=size.height
        repeat(4) { drawLine(grid,Offset(0f,h*it/3),Offset(w,h*it/3)) }
        if(data.isEmpty()) return@Canvas
        val min=min(0.0,data.min()-3)
        val range=max(.001,data.max()-min)
        fun point(i:Int)=Offset(i*w/max(1,data.lastIndex),h*(1-((data[i]-min)/range).toFloat()*.92f))
        val path=Path()
        data.indices.forEach { i ->
            val p=point(i)
            if(i==0) path.moveTo(p.x,p.y) else path.lineTo(p.x,p.y)
        }
        drawPath(path,color,style=Stroke(2.dp.toPx(),join=StrokeJoin.Round))
        path.lineTo(point(data.lastIndex).x,h);path.lineTo(0f,h);path.close()
        drawPath(path,Brush.verticalGradient(listOf(color.copy(.24f),Color.Transparent)))
        drawCircle(color,4.dp.toPx(),point(if(selected in data.indices) selected else data.lastIndex))
    }
}
@Composable fun Gauge(live:Live,reduced:Boolean) {
    val unit=LocalUnits.current
    val target=(ln(1+(live.rate?:0.0))/ln(2501.0)).toFloat().coerceIn(0f,1f)
    val sweep by animateFloatAsState(target,if(reduced) snap() else spring(.85f,130f),label="dial")
    val base=muted
    val primary=tint
    val labels=remember(unit) { listOf(1,10,50,250,1000).map { rate ->
        val n=when(unit) {
            "Gbps"->(rate/1000.0).toString()
            "MB/s"->(rate/8.0).toString().removeSuffix(".0")
            else->rate.toString()
        }
        (ln(1.0+rate)/ln(2501.0)).toFloat() to n
    } }
    val paint=remember(base) { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color=base.toArgb()
        textAlign=android.graphics.Paint.Align.CENTER
    } }
    Box(Modifier.fillMaxWidth().wrapContentWidth().widthIn(max=374.dp).fillMaxWidth().aspectRatio(1.16f),
        contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w=size.width
            val c=Offset(w*.5f,w*.485f)
            fun pos(t:Float,r:Float):Offset {
                val a=(137+266*t)*PI/180
                return c+Offset(cos(a).toFloat(),sin(a).toFloat())*w*r
            }
            drawCircle(Brush.radialGradient(listOf(Blue.copy(.14f),Color.Transparent),c,w*.49f),w*.49f,c)
            val r=w*.414f
            fun arc(col:Color,width:Float,amount:Float) {
                drawArc(col,137f,amount*266,false,c-Offset(r,r),Size(2*r,2*r),style=Stroke(width,cap=StrokeCap.Round))
            }
            arc(base.copy(.13f),w*.034f,1f)
            repeat(101) { i->
                val t=i/100f
                val major=i%10==0
                drawLine(if(t<=sweep) primary else base.copy(if(major) .8f else .34f),
                    pos(t,.45f),pos(t,if(major) .48f else .464f),if(major) 2.dp.toPx() else 1.dp.toPx())
            }
            paint.textSize=w*.033f
            labels.forEach { (t,label) ->
                val pt=pos(t,.342f)
                drawContext.canvas.nativeCanvas.drawText(label,pt.x,pt.y+paint.textSize*.35f,paint)
            }
            val length=if(live.rate==null) .006f else sweep.coerceAtLeast(.002f)
            arc(Blue.copy(.11f),w*.065f,length)
            repeat(160) { i ->
                val a=length*i/160
                drawLine(lerp(Blue,Cyan,i/160f),pos(a,.414f),pos(length*(i+1)/160,.414f),w*.034f,StrokeCap.Round)
            }
            drawCircle(Color.White,w*.011f,pos(length,.414f))
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.padding(top=22.dp)) {
            Text(live.phase.takeIf { it.length<18 } ?: "Paused",color=primary,fontWeight=FontWeight.Medium)
            val number=if(live.phase=="Ready") "0" else live.rate.speed(unit)
            Text(number,fontSize=(if(number.length>5) 43 else 62).sp,fontWeight=FontWeight.SemiBold,
                letterSpacing=(-2).sp,maxLines=1)
            Note(unit)
        }
    }
}

@Composable fun Mark(index:Int,color:Color) {
    Canvas(Modifier.size(25.dp)) {
        val s=size.width/24
        fun p(x:Int,y:Int)=Offset(x*s,y*s)
        fun line(a:Int,b:Int,c:Int,d:Int)=drawLine(color,p(a,b),p(c,d),1.9f*s,StrokeCap.Round)
        when(index) {
            0->{drawArc(color,140f,260f,false,p(2,3),Size(s*20,s*20),style=Stroke(2*s,cap=StrokeCap.Round));line(12,13,17,8);drawCircle(color,2*s,p(12,13))}
            1->repeat(4){line(4+it*5,19,4+it*5,16-it*4)}
            2->{drawCircle(color,s*9,style=Stroke(1.9f*s));line(12,7,12,12);line(12,12,16,14)}
            3->repeat(3){line(3,5+it*7,21,5+it*7);drawCircle(color,3*s,p(if(it==1)16 else 8,5+it*7))}
            else->{val path=Path();path.moveTo(0f,3*s);path.lineTo(7*s,3*s);path.lineTo(11*s,13*s);path.lineTo(17*s,3*s);path.lineTo(24*s,3*s);path.lineTo(11*s,23*s);path.close();drawPath(path,Brush.linearGradient(listOf(Cyan,Blue)))}
        }
    }
}
