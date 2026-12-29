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
import android.view.HapticFeedbackConstants as Feedback
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

object VelocityHaptics {
    @Composable private fun feedback(kind:Int,disabled:Boolean):()->Unit {
        val view=LocalView.current
        val quiet by rememberUpdatedState(disabled)
        return { if(!quiet)view.performHapticFeedback(kind) }
    }
    @Composable fun tick(off:Boolean=LocalMotionOff.current)=feedback(Feedback.CLOCK_TICK,off)
    @Composable fun start()=feedback(Feedback.VIRTUAL_KEY,LocalMotionOff.current)
    @Composable fun complete(off:Boolean=LocalMotionOff.current)=feedback(Feedback.CONFIRM,off)
}

fun Live.flowDirection()=when {
    (trace.lastOrNull()?:0.0)<=0 -> -1
    phase=="Uploading" -> 1
    phase=="Downloading" -> 0
    else -> -1
}
val LocalFlow=compositionLocalOf { -1 }

fun DrawScope.pulseRing(color:Color,t:Float,point:Offset,extent:Float){
    drawCircle(color.copy(.82f*(1-t)),extent*(.18f+.34f*t),point,style=Stroke(2.dp.toPx()))
}
@Composable fun VelocityPulse(event:Any?,color:Color,modifier:Modifier=Modifier) {
    val off=LocalMotionOff.current
    val ring=remember { Animatable(1f) }
    var previous by remember {mutableStateOf(event)}
    LaunchedEffect(event,off) {
        val changed=previous!=event
        previous=event
        if(!off && changed && event!=null){
            ring.snapTo(0f)
            ring.animateTo(1f,tween(VelocityMotion.finish))
        } else ring.snapTo(1f)
    }
    Canvas(modifier){
        if(ring.value<1f) pulseRing(color,ring.value,center,size.minDimension)
    }
}

// Only mounted for a positive measured interval. Device is on the left in the route view.
@Composable fun BoxScope.VelocityFlow(upload:Boolean,hue:Color,horizontal:Boolean) {
    if(LocalMotionOff.current)return
    val clock=rememberInfiniteTransition(label="transfer")
    val progress=clock.animateFloat(0f,1f,infiniteRepeatable(tween(760,easing=LinearEasing)),label="direction")
    val bg=surface
    Canvas(Modifier.matchParentSize()){
        repeat(if(horizontal)2 else 1){i->
            val t=(progress.value+i*.5f)%1f
            val f=if(upload)t else 1-t
            val p=if(horizontal)Offset(size.width*(.17f+.66f*f),35.dp.toPx())
                else Offset(center.x,size.height*(.84f-.68f*f))
            val r=if(horizontal)3.2.dp.toPx() else size.width*.105f
            drawCircle(bg,r*1.55f,p)
            drawCircle(hue,r,p)
        }
    }
}

@Composable fun animatedPalette(target:ColorScheme,off:Boolean):ColorScheme {
    if(off)return target
    @Composable fun tone(c:Color)=animateColorAsState(c,tween(VelocityMotion.change),label="appearance").value
    val bg=tone(target.background)
    val text=tone(target.onSurface)
    return target.copy(background=bg,surface=bg,onSurface=text,onBackground=text,
        surfaceContainer=tone(target.surfaceContainer),primary=tone(target.primary),
        onSurfaceVariant=tone(target.onSurfaceVariant))
}

@Composable fun VelocitySwitch(on:Boolean) {
    val t=easing(if(on)1f else 0f,"switch")
    val fill=tint
    val track=panel
    val thumb=muted
    Canvas(Modifier.size(51.dp,30.dp)){
        val f=t.value.coerceIn(0f,1f)
        val r=center.y
        drawRoundRect(lerp(track,fill,f),cornerRadius=CornerRadius(r))
        drawRoundRect(thumb.copy(.58f*(1-f)),cornerRadius=CornerRadius(r),style=Stroke(1.dp.toPx()))
        val p=Offset(r+(size.width-2*r)*f,r)
        drawCircle(lerp(thumb,Carbon,f),r*.73f,p)
        drawLine(fill.copy(f),p-Offset(0f,r*.24f),p+Offset(0f,r*.24f),2.dp.toPx(),StrokeCap.Round)
    }
}

fun probeGrade(value:Double?)=when {value==null->2;value>=150.0->1;else->0}

fun DrawScope.cells(samples:List<Double?>,count:Int,columns:Int,colors:List<Color>,selected:Int=-1){
    val dx=size.width/columns
    val dy=size.height/ceil(count.toFloat()/columns)
    repeat(count){i->
        val grade=if(i in samples.indices)probeGrade(samples[i]) else 3
        val point=Offset(dx*(i%columns+.5f),dy*(i/columns+.5f))
        val extent=Size(dx*.77f,dy*.74f)
        drawRoundRect(colors[grade],point-Offset(extent.width,extent.height)*.5f,extent,CornerRadius(dx*.19f))
        if(grade==2) drawLine(Carbon,point-Offset(dx*.16f,0f),point+Offset(dx*.16f,0f),dx*.15f)
        if(grade==1) drawCircle(Carbon,dx*.11f,point)
        if(i==selected) drawCircle(colors[4],min(dx,dy)*.48f,point,style=Stroke(dx*.1f))
    }
}

@Composable fun VelocityMosaic(samples:List<Double?>,count:Int,label:String="Probe",onSample:(Int)->String={""}) {
    val columns=if(count>90)20 else 15
    val rows=ceil(count.toFloat()/columns).toInt()
    val colors=listOf(mint,amber,errorInk,ink.copy(.11f),ink)
    var selected by remember(count){mutableIntStateOf(-1)}
    val latest by rememberUpdatedState(samples.size)
    val tick=pulse()
    val off=LocalMotionOff.current
    fun choose(i:Int){ if(i in 0 until latest){ tick();selected=if(selected==i)-1 else i } }
    val i=if(selected in samples.indices)selected else samples.lastIndex
    val info=if(i<0)"Waiting for a response" else "$label ${i+1}  ·  "+when(probeGrade(samples[i])){
        2->"No response"
        1->samples[i].ms()+" · Elevated"
        else->samples[i].ms()
    }+onSample(i)
    Canvas(Modifier.fillMaxWidth().height((rows*18).coerceAtLeast(56).dp)
        .pointerInput(count){ detectTapGestures { p->
            choose((p.y*rows/size.height).toInt()*columns+(p.x*columns/size.width).toInt())
        } }.semantics {
            contentDescription="Response timeline"
            stateDescription=info
            if(samples.isNotEmpty()){
                progressBarRangeInfo=ProgressBarRangeInfo(i.toFloat(),0f..samples.lastIndex.toFloat())
                setProgress {selected=it.roundToInt().coerceIn(samples.indices);true}
            }
        }) { cells(samples,count,columns,colors,selected) }
    AnimatedVisibility(selected in samples.indices,enter=if(off)EnterTransition.None else expandVertically(tween(VelocityMotion.change)),
        exit=if(off)ExitTransition.None else shrinkVertically(tween(VelocityMotion.touch))) {
        Text(info,Modifier.fillMaxWidth().clickable {selected=-1}.padding(vertical=12.dp),fontFamily=Display)
    }
    Note("Dots ≥ 150 ms   ·   Dashes mean no reply")
}

fun DrawScope.segments(fraction:Float,hue:Color,base:Color){
    val r=size.minDimension*.438f
    val origin=center-Offset(r,r)
    repeat(36){i->
        val color=lerp(base,hue,(fraction*36-i).coerceIn(0f,1f))
        drawArc(color,135f+i*7.5f,5.5f,false,origin,Size(2*r,2*r),style=Stroke(r*.131f))
    }
}
@Composable fun VelocityInstrument(level:State<Float>,hue:Color,base:Color){
    Canvas(Modifier.fillMaxSize()){segments(level.value,hue,base)}
}

// Keep the reading and its scrub target mounted while the space around them changes.
@Composable fun VelocityWidget(modifier:Modifier,icon:Int,title:String,hue:Color,reading:String,
                               samples:List<Double>,label:String,detail:String){
    var open by androidx.compose.runtime.saveable.rememberSaveable(reading){mutableStateOf(false)}
    val press=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}
    val tick=pulse()
    val off=LocalMotionOff.current
    val t=easing(if(open)1f else 0f,"detail")
    val h by animateDpAsState(if(open)112.dp else 56.dp,if(off)snap() else tween(VelocityMotion.change),label="detail trace")
    Column(modifier.layer(hue,21).padding(13.dp)){
        Column(Modifier.fillMaxWidth().press(press).clickable(press,null,role=Role.Button){
            tick();open=!open
        }.semantics{stateDescription=if(open)"Expanded" else "Collapsed"}){
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f).graphicsLayer { translationX=3.dp.toPx()*t.value }){
                    MeasureTitle(icon,title,hue)
                }
                Box(Modifier.graphicsLayer {rotationZ=t.value*180f}){VelocityIcon(17,muted,16)}
            }
            Space(4)
            Text(reading,Modifier.graphicsLayer {translationX=3.dp.toPx()*t.value},fontFamily=Display,
                fontSize=if(reading.length>10)19.sp else 23.sp,letterSpacing=(-.8).sp)
        }
        VelocityInteractiveChart(samples,label,hue,height=h.value.roundToInt())
        AnimatedVisibility(open,enter=if(off)EnterTransition.None else expandVertically(tween(VelocityMotion.change)),
            exit=if(off)ExitTransition.None else shrinkVertically(tween(VelocityMotion.touch))) {Note(detail)}
    }
}
