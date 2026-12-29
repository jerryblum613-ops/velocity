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

@Composable fun EmptyArt(wifi:Boolean) {
    val first=if(wifi)blue else tint
    val last=violet
    val paper=panel
    val edge=ink
    Canvas(Modifier.fillMaxWidth().height(if(wifi)254.dp else 288.dp).graphicsLayer()){
        val u=size.minDimension/250f
        val c=center
        fun point(x:Number,y:Number)=c+Offset(x.toFloat()*u,y.toFloat()*u)
        drawCircle(Brush.radialGradient(listOf(first.copy(.23f),Color.Transparent),c,137*u),137*u,c)
        repeat(44){i->
            val a=2*PI*i/44
            val pos=point(cos(a)*132,sin(a)*92)
            drawCircle(if(i%7==0)first else edge.copy(.22f),u*if(i%7==0)3.5f else 1.25f,pos)
        }
        if(wifi) {
            for(i in 1..3){
                val r=u*(24*i+9)
                val origin=point(0,14)
                drawArc(Brush.horizontalGradient(listOf(first,last)),224f,92f,false,origin-Offset(r,r),Size(2*r,2*r),
                    style=Stroke(11*u,cap=StrokeCap.Round))
            }
            drawCircle(first,8*u,point(0,14))
            drawRoundRect(last,point(-49,42),Size(98*u,24*u),CornerRadius(13*u))
            drawRoundRect(paper,point(-49,38),Size(98*u,24*u),CornerRadius(13*u))
            repeat(3){drawCircle(if(it==0)first else edge.copy(.4f),2.7f*u,point(-32+it*10,50))}
            drawLine(edge,point(41,-67),point(63,-45),8*u,StrokeCap.Round)
            drawLine(edge,point(41,-45),point(63,-67),8*u,StrokeCap.Round)
        } else {
            for(i in 0..2)rotate(-13f+10f*i,c){
                val base=point(-81+i*6,-71+i*9)
                drawRoundRect(when(i){0->last;1->first;else->paper},base,Size(151*u,122*u),CornerRadius(24*u))
                if(i==2){
                    repeat(5){k->
                        val h=(25+k*10+(if(k==2)-14 else 0))*u
                        drawRoundRect(Brush.verticalGradient(listOf(first,last),base.y,base.y+122*u),
                            base+Offset((22+23*k)*u,99*u-h),Size(15*u,h),CornerRadius(8*u))
                    }
                    drawCircle(first,u*6,base+Offset(27*u,24*u))
                    drawLine(edge.copy(.3f),base+Offset(43*u,24*u),base+Offset(77*u,24*u),5*u,StrokeCap.Round)
                }
            }
        }
    }
}
@Composable fun RouteDiagram(link:Link) {
    val online=link.validated
    val connected=link.kind!="Offline"
    val wifi=link.kind=="Wi-Fi"
    val line=muted.copy(.38f)
    val good=if(online)mint else amber
    val stage=easing(if(online)1f else if(connected).5f else 0f,"connectivity")
    var focus by remember(link.kind){mutableIntStateOf(2)}
    val tap=pulse()
    Column(Modifier.fillMaxWidth().layer(good,29).padding(vertical=20.dp)){
        Box(Modifier.fillMaxWidth()){
            Canvas(Modifier.matchParentSize()){
                val step=size.width/3
                for(i in 0..1){
                    val left=step*(.5f+i)+29.dp.toPx()
                    val right=step*(1.5f+i)-29.dp.toPx()
                    val y=35.dp.toPx()
                    repeat(7){j->
                        val t=(j+1)/8f
                        val a=Offset(left+(right-left)*t,y)
                        drawCircle(if((i+t)/2<=stage.value)good else line,1.8.dp.toPx(),a)
                    }
                }
            }
            Row(Modifier.fillMaxWidth()){
                listOf("Device",when {wifi->"Router";!connected->"No link";else->link.kind},"Internet").forEachIndexed {i,title->
                    val hue=when(i){0->blue;1->if(connected)violet else muted;else->good}
                    val selected=focus==i
                    val grow=easing(if(selected)1f else .82f,"connection node")
                    Column(Modifier.weight(1f).selectable(selected,role=Role.RadioButton){if(!selected)tap();focus=i},
                        horizontalAlignment=Alignment.CenterHorizontally){
                        Box(Modifier.size(70.dp).graphicsLayer{scaleX=grow.value;scaleY=grow.value}
                            .background(hue.copy(.13f),CircleShape)
                            .border(if(selected)2.dp else 1.dp,hue.copy(if(selected).9f else .3f),CircleShape),
                            contentAlignment=Alignment.Center){
                            Mark(when(i){0->13;1->if(wifi)7 else if(link.kind=="Cellular")18 else 1;else->12},hue,32)
                        }
                        Space(8)
                        Text(title,fontFamily=Display,fontSize=15.sp,color=if(selected)ink else muted)
                    }
                }
            }
        }
        Space(14)
        Column(Modifier.padding(horizontal=18.dp)){
            Rule();Space(12)
            Crossfade(focus,animationSpec=if(LocalMotionOff.current)snap() else tween(165),label="path details"){node->
                Text(when(node){
                    0 -> "This device  ·  "+(if(connected)link.kind else "Offline")
                    1 -> when { !connected->"Connect to Wi-Fi or mobile data to get started."
                        wifi->listOfNotNull(link.name,link.info["Band"],link.info["Link"]).joinToString("  ·  ")
                        else->listOfNotNull(link.kind,link.info["Operator"],link.info["Radio"]).joinToString("  ·  ") }
                    else->if(online)"Android confirmed internet access." else "Internet access hasn’t been confirmed."
                },fontSize=15.sp,color=ink,lineHeight=20.sp)
            }
        }
    }
}
@Composable fun CoverageHero(link:Link) {
    val signal=link.dbm
    val hue=when {signal==null->blue;signal< -75->amber;signal>= -60->mint;else->blue}
    val base=ink.copy(.11f)
    val level=easing(signal?.let {((it+95)/56f).coerceIn(.04f,1f)}?:0f,"coverage")
    Column(Modifier.fillMaxWidth().layer(hue,30).padding(19.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            MeasureTitle(7,link.quality(),hue)
            Text(link.name,Modifier.weight(1f),textAlign=TextAlign.End,color=muted,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Canvas(Modifier.fillMaxWidth().height(152.dp)){
            val c=Offset(center.x,size.height*.92f)
            val step=min(size.height*.78f,size.width*.42f)/7
            for(i in 1..7) {
                val r=step*i
                val amount=(level.value*7-i+1).coerceIn(0f,1f)
                drawArc(androidx.compose.ui.graphics.lerp(base,hue.copy(1f-.047f*i),amount),
                    212f,116f,false,c-Offset(r,r),Size(2*r,2*r),style=Stroke(step*.68f,cap=StrokeCap.Round))
            }
            drawCircle(hue,step*.43f,c)
        }
        Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
            AnimatedMetric(signal?.toDouble(),"dBm",{it.roundToInt().toString()},66)
        }
    }
}
@Composable fun Identity(link:Link) {
    val off=LocalMotionOff.current
    Crossfade(link.name,animationSpec=if(off)snap() else tween(180),label="path") {name->
        Column {
            Space(9)
            Tech(if(link.validated)"INTERNET VERIFIED" else if(link.kind=="Offline")"DISCONNECTED" else "INTERNET UNVERIFIED",
                if(link.validated)mint else amber)
            Text(name,fontFamily=Display,fontSize=if(name.length>15)32.sp else 45.sp,letterSpacing=(-1.7).sp,
                lineHeight=50.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
            Space()
        }
    }
    RouteDiagram(link)
    if(link.dbm!=null) {
        PairStats("Signal",link.quality(),"Strength","${link.dbm} dBm")
        SignalBars(link.dbm,link.kind=="Wi-Fi")
    }
    Space(12)
}
@Composable fun StabilityScope(readings:List<Double?>,total:Int,elapsed:Long,ready:Boolean=false) {
    if(ready){
        Column(Modifier.fillMaxWidth().layer(mint,28).padding(20.dp)){
            MeasureTitle(6,"Connection check",mint)
            Space(12)
            Text("Does it hold up?",fontFamily=Display,fontSize=36.sp,letterSpacing=(-1.6).sp)
            Note("Watch for dropped connections and sudden delays.")
            Silk(mint,blue,132)
            Rule()
            Space(14)
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Tech("ESTIMATED TIME")
                    Text("${total/60} min",fontFamily=Display,fontSize=34.sp)
                }
                Column(Modifier.weight(1f)){
                    Tech("CHECKS")
                    Text(total.toString(),fontFamily=Display,fontSize=34.sp)
                }
            }
        }
        Space(24)
        return
    }
    val valid=readings.filterNotNull()
    val peak=(valid.maxOrNull()?:1.0).coerceAtLeast(1.0)
    val failed=readings.size-valid.size
    val pct=if(readings.isNotEmpty())"%.1f".format(java.util.Locale.US,100.0*valid.size/readings.size) else "—"
    val accent=mint
    val empty=ink.copy(.14f)
    val err=amber
    Column(Modifier.fillMaxWidth().layer(if(failed==0)mint else amber,28).padding(18.dp)){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)){ MeasureTitle(6,"Reliability",if(failed==0)mint else amber);BigValue(pct,"%",if(pct.length>4)50 else 60) }
        Column(horizontalAlignment=Alignment.End) {
            Tech("ELAPSED")
            Text("%02d:%02d".format(elapsed/60,elapsed%60),fontFamily=mono,fontSize=25.sp)
        }
    }
    Space(10)
    Canvas(Modifier.fillMaxWidth().height(if(total>60)110.dp else 78.dp).semantics {
        contentDescription="${valid.size} successful responses, $failed failed probes"
    }){
        val count=60
        val step=size.width/count
        val row=size.height/(total/count)
        repeat(total) {i->
            val color=when {i>=readings.size->empty;readings[i]==null->err;else->accent}
            val h=if(total>60) row-5.dp.toPx() else when {
                i>=readings.size->row*.29f
                readings[i]==null->row*.96f
                else->row*(.24f+.69f*(readings[i]!!/peak).toFloat())
            }
            drawRoundRect(color,Offset((i%count)*step,(i/count)*row+(row-h)*.5f),Size(step*.68f,h),CornerRadius(step*.34f))
        }
    }
    Space(8)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Tech("${readings.size} / $total PROBES")
        Tech("$failed FAILED",if(failed>0)err else muted)
    }
    }
    Space(5)
    PairStats("Median latency",median(valid)?.ms()?:"—","95th percentile",
        if(valid.isEmpty())"—" else valid.sorted()[ceil(valid.size*.95).toInt()-1].ms())
    if(readings.isEmpty())Silk(mint,blue,92) else {
        val recent=readings.takeLast(60)
        Graph(recent.map {it?:median(valid)?:0.0},"Recent latency in ms",violet,height=116,
            gaps=recent.indices.filter {recent[it]==null}.toSet())
    }
    Space(8)
}

