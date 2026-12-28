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
    val fore=ink
    val back=surface
    val accent=if(Night.current)Lime else tint
    Canvas(Modifier.fillMaxWidth().height(if(wifi)255.dp else 284.dp).padding(vertical=8.dp)){
        val s=min(size.width,size.height)/200
        for(i in -24..24)for(j in -13..13){
            val distance=sqrt((i*i+j*j).toFloat())
            if(distance in 5f..19f)drawCircle(fore.copy(.36f*(1-distance/22f)),s*1.05f,center+Offset(i*8*s,j*8*s))
        }
        if(wifi) {
            val origin=center+Offset(0f,s*47)
            repeat(3) {i->
                val r=(40+i*32)*s
                drawArc(if(i==0)accent else fore,222f,96f,false,origin-Offset(r,r),Size(2*r,2*r),
                    style=Stroke(12*s,cap=StrokeCap.Round))
            }
            drawCircle(accent,9*s,origin)
            val a=center-Offset(60*s,68*s)
            val b=center+Offset(57*s,49*s)
            drawLine(back,a,b,20*s,StrokeCap.Round)
            drawLine(fore,a,b,6*s,StrokeCap.Round)
        } else {
            val p=center+Offset(0f,s*61)
            for(i in 0..6) {
                val h=(30+i*14)*s
                val o=p+Offset((i-3)*22*s-7*s,-h)
                drawRect(back,o,Size(14*s,h))
                drawRect(if(i==0)accent else fore.copy(.50f-i*.045f),o,Size(14*s,h),
                    style=if(i==0)Fill else Stroke(1.5f*s))
            }
            drawLine(fore,p-Offset(91*s,-9*s),p+Offset(91*s,9*s),1.5f*s)
            drawCircle(accent,6*s,p+Offset(-66*s,-49*s))
        }
    }
}

@Composable fun RouteDiagram(link:Link) {
    val online=link.validated
    val connected=link.kind!="Offline"
    val wifi=link.kind=="Wi-Fi"
    val line=muted.copy(.45f)
    val good=tint
    val stage=easing(if(online)1f else if(connected).5f else 0f,"connectivity")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).padding(vertical=19.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Canvas(Modifier.matchParentSize()){
                val step=size.width/3
                for(i in 0..1) {
                    val left=step*(.5f+i)+30.dp.toPx()
                    val right=step*(1.5f+i)-30.dp.toPx()
                    val y=27.dp.toPx()
                    repeat(8) {j->
                        drawCircle(if((i*8+j+.5f)/16<stage.value)good else line,1.6.dp.toPx(),Offset(left+(right-left)*j/7,y))
                    }
                }
            }
            Row(Modifier.fillMaxWidth()){
                listOf("Device",when {wifi->"Router";!connected->"No link";else->link.kind},
                    if(online)"Internet" else "Unverified").forEachIndexed {i,title->
                    val active=i==0 || (i==1 && connected) || (i==2 && online)
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                        Box(Modifier.size(54.dp).background(surface,CircleShape),contentAlignment=Alignment.Center) {
                            Mark(when(i){0->13;1->if(wifi)7 else if(link.kind=="Cellular")18 else 1;else->12},
                                if(active)tint else muted,27)
                        }
                        Space(9)
                        Text(title,fontFamily=Display,fontSize=14.sp,color=if(active)ink else muted)
                    }
                }
            }
        }
    }
}
@Composable fun Identity(link:Link) {
    val off=MotionOff.current
    Crossfade(link.name,animationSpec=if(off)snap() else tween(180),label="path") {name->
        Column {
            Space(9)
            Tech(if(link.validated)"INTERNET VERIFIED" else if(link.kind=="Offline")"DISCONNECTED" else "INTERNET UNVERIFIED",
                if(link.validated)tint else muted)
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
@Composable fun StabilityScope(readings:List<Double?>,total:Int,elapsed:Long) {
    val valid=readings.filterNotNull()
    val failed=readings.size-valid.size
    val pct=if(readings.isNotEmpty())"%.1f".format(java.util.Locale.US,100.0*valid.size/readings.size) else "—"
    val accent=tint
    val empty=ink.copy(.14f)
    val err=if(Night.current)Color(0xffff906c) else Color(0xffa63211)
    Space(10)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)){ Tech("RESPONSES");BigValue(pct,"%",65) }
        Column(horizontalAlignment=Alignment.End) {
            Tech("ELAPSED")
            Text("%02d:%02d".format(elapsed/60,elapsed%60),fontFamily=mono,fontSize=25.sp)
        }
    }
    Space(10)
    Canvas(Modifier.fillMaxWidth().height(if(total>60)62.dp else 33.dp).semantics {
        contentDescription="${valid.size} successful responses, $failed failed probes"
    }){
        val count=60
        val step=size.width/count
        val row=size.height/(total/count)
        repeat(total) {i->
            val color=when {i>=readings.size->empty;readings[i]==null->err;else->accent}
            drawRect(color,Offset((i%count)*step,(i/count)*row),Size(step*.69f,row-2.dp.toPx()))
        }
    }
    Space(8)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Tech("${readings.size} / $total PROBES")
        Tech("$failed FAILED",if(failed>0)err else muted)
    }
    Space()
    Rule()
    PairStats("Median latency",median(valid)?.ms()?:"—","95th percentile",
        if(valid.isEmpty())"—" else valid.sorted()[ceil(valid.size*.95).toInt()-1].ms())
    if(readings.isEmpty())IdleScope() else {
        val recent=readings.takeLast(60)
        Graph(recent.map {it?:median(valid)?:0.0},"Recent latency in ms",height=120,
            gaps=recent.indices.filter {recent[it]==null}.toSet())
    }
    Space(8)
}

