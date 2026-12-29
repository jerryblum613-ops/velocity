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

val Display=FontFamily(Font(R.font.manrope))
val ink @Composable get()=MaterialTheme.colorScheme.onSurface
val muted @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant
val tint @Composable get()=MaterialTheme.colorScheme.primary
val panel @Composable get()=MaterialTheme.colorScheme.surfaceContainer
val LocalUnits=compositionLocalOf { "Mbps" }
fun Double.f()=String.format(Locale.US,if(abs(this)<10) "%.2f" else "%.1f",this)
fun Double?.ms()=this?.let { it.f()+" ms" } ?: "Unavailable"
fun Double?.speed(unit:String)=this?.let { (it/when(unit){"MB/s"->8.0;"Gbps"->1000.0;else->1.0})
    .let { n->if(unit=="Gbps") "%.3f".format(Locale.US,n) else n.f() } } ?: "—"

val Coral=Color(0xffFF6542)
val Ember=Color(0xffD94B28)
val Carbon=Color(0xff101113)
val Paper=Color(0xffF5F3EF)
val LocalMotionOff=compositionLocalOf { false }
val LocalNight=compositionLocalOf { true }
val hair @Composable get()=ink.copy(alpha=.135f)
val surface @Composable get()=MaterialTheme.colorScheme.background
val mono=FontFamily.Monospace
val accentText @Composable get()=if(LocalNight.current) Coral else Color(0xffa63419)
val errorInk @Composable get()=if(LocalNight.current)Color(0xffff8987) else Color(0xffaa2030)

@Composable fun palette(theme:String):ColorScheme {
    val dynamic=theme=="Dynamic"
    val dark=theme=="Dark" || (dynamic && isSystemInDarkTheme())
    val defaults=if(dynamic) {
        if(dark) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)
    } else if(dark) darkColorScheme() else lightColorScheme()
    val accent=if(dark) Coral else Ember
    val fill=if(dark)Color(0xff40231e) else Color(0xffffdcd1)
    val text=if(dark)Color(0xfff5f5f7) else Color(0xff171719)
    val bg=if(dynamic)defaults.background else if(dark)Carbon else Paper
    val tile=if(dynamic)defaults.surfaceContainer else if(dark)Color(0xff202124) else Color.White
    return defaults.copy(primary=accent,onPrimary=Color.Black,secondary=accent,onSecondary=Color.Black,
        primaryContainer=fill,onPrimaryContainer=text,secondaryContainer=fill,onSecondaryContainer=text,
        background=bg,surface=bg,onBackground=text,onSurface=text,surfaceContainer=tile,
        surfaceContainerLow=tile,surfaceContainerHigh=tile,surfaceContainerHighest=tile,
        surfaceVariant=tile,outline=text.copy(.52f),outlineVariant=text.copy(.20f),surfaceTint=accent,
        onSurfaceVariant=if(dark)Color(0xff9b9ba3) else Color(0xff68686f))
}

@Composable fun Tech(label:String,color:Color=muted,size:Int=12) {
    Text(label,fontFamily=mono,fontSize=size.sp,lineHeight=(size+5).sp,letterSpacing=.5.sp,color=if(color==tint)accentText else color)
}
@Composable fun Heading(label:String) {
    Text(label,Modifier.padding(top=20.dp,bottom=10.dp),fontFamily=Display,fontSize=23.sp,
        lineHeight=28.sp,letterSpacing=(-.9).sp)
}
@Composable fun Note(label:String)=Text(label,color=muted,fontSize=15.sp,lineHeight=21.sp)
@Composable fun Space(n:Int=16)=Spacer(Modifier.height(n.dp))
@Composable fun Rule()=HorizontalDivider(color=hair)
@Composable fun Line(key:String,value:String) {
    Row(Modifier.fillMaxWidth().copyValue(key,value).padding(vertical=9.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(key,Modifier.weight(1f),color=muted,fontSize=15.sp)
        Text(value,Modifier.weight(1.4f),fontFamily=mono,fontSize=14.sp,lineHeight=20.sp,textAlign=TextAlign.End)
    }
}
@Composable fun pulse()=VelocityHaptics.tick()
@Composable fun easing(target:Float,label:String):State<Float> =
    animateFloatAsState(target,if(LocalMotionOff.current)snap() else spring(.86f,390f),label=label)

@Composable fun Chips(values:List<String>,selected:String,onSelect:(String)->Unit) {
    val tap=pulse()
    val off=LocalMotionOff.current
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        values.forEach { label->
            val active=selected==label
            val fill by animateColorAsState(if(active)ink else panel,if(off)snap() else tween(150),label="choice")
            Box(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(10.dp)).background(fill)
                .selectable(active,role=Role.RadioButton){tap();onSelect(label)}
                .padding(horizontal=13.dp,vertical=10.dp),contentAlignment=Alignment.Center) {
                Text(label,fontFamily=Display,color=if(active)surface else ink,fontSize=14.sp)
            }
        }
    }
}
@Composable fun VelocityIcon(id:Int,color:Color=ink,side:Int=25,selected:Boolean=false,flow:Boolean=false) {
    val off=LocalMotionOff.current
    val entrance=remember {Animatable(1f)}
    LaunchedEffect(selected,off){
        if(selected && !off){
            entrance.snapTo(0f)
            entrance.animateTo(1f,tween(VelocityMotion.change))
        } else entrance.snapTo(1f)
    }
    Box(Modifier.size(side.dp)){
        Canvas(Modifier.fillMaxSize()) { glyph(id,color,entrance.value) }
        if(flow && (id==8 || id==9)) VelocityFlow(id==9,color,false)
    }
}
fun DrawScope.glyph(id:Int,color:Color,progress:Float=1f) {
        val t=progress
        val s=size.width/24
        fun p(x:Number,y:Number)=Offset(x.toFloat()*s,y.toFloat()*s)
        fun line(a:Number,b:Number,c:Number,d:Number,w:Float=1.85f)=
            drawLine(color,p(a,b),p(c,d),s*w,StrokeCap.Round)
        fun ring(x:Int,y:Int,r:Float)=drawCircle(color,r*s,p(x,y),style=Stroke(1.8f*s))
        fun arc(r:Float,start:Float,sweep:Float,y:Int=12)=drawArc(color,start,sweep,false,p(12-r,y-r),
            Size(2*r*s,2*r*s),style=Stroke(1.9f*s,cap=StrokeCap.Round))
        fun poly(vararg coords:Int) {
            val path=Path()
            path.moveTo(coords[0]*s,coords[1]*s)
            for(i in 2 until coords.size step 2) path.lineTo(coords[i]*s,coords[i+1]*s)
            path.close();drawPath(path,color)
        }
        when(id) {
            0->{arc(9.7f,145f,250f*(.12f+.88f*t),14);line(12,14,17,9);drawCircle(color,s*2,p(12,14));line(8,20,16,20)}
            1->{ring(12,5,2.8f);ring(5,18,2.8f);ring(19,18,2.8f);if(t>.15f)line(10,8,6,15);if(t>.44f)line(14,8,18,15);if(t>.7f)line(8,18,16,18)}
            2->{arc(9.3f,199f,314f);line(2,4,3,10);line(3,10,8,8);line(7,15,10,11);if(t>.36f)line(10,11,13,14);if(t>.62f)line(13,14,17,8)}
            3->rotate(-22f*sin(t*PI).toFloat()){repeat(3){val y=5+it*7;val x=if(it==1)16 else 8
                line(2,y,x-3,y);line(x+3,y,22,y);ring(x,y,2.4f)}}
            4->{poly(0,4,6,4,10,13,15,4,19,4,9,22);poly(21,4,24,4,14,22,11,22)}
            5->{line(1,12,6,12);line(6,12,9,4);line(9,4,14,20);line(14,20,17,12);line(17,12,23,12)}
            6->{line(3,18,3,9);if(t>.2f)line(9,21,9,3);if(t>.45f)line(15,16,15,8);if(t>.68f)line(21,19,21,6)}
            7->{if(t>.55f)arc(13f,222f,96f,19);if(t>.2f)arc(8f,222f,96f,19);drawCircle(color,2*s,p(12,19))}
            8,9->{val a=if(id==8)1 else -1;line(12,12-8*a,12,12+8*a)
                line(5,12+a,12,12+8*a);line(19,12+a,12,12+8*a)}
            10->{line(3,12,21,12,2.2f);line(14,5,21,12,2.2f);line(14,19,21,12,2.2f)}
            11->drawRoundRect(color,p(5,5),Size(s*14,s*14),CornerRadius(s*2))
            12->{ring(12,12,9.5f);arc(9.5f,270f,180f);drawOval(color,p(8,2.5),Size(8*s,19*s),style=Stroke(s*1.4f));line(3,12,21,12)}
            13->{drawRoundRect(color,p(6,2),Size(12*s,20*s),CornerRadius(3*s),Stroke(1.8f*s));line(11,19,13,19)}
            14->{line(4,13,10,19,2.4f);line(10,19,21,5,2.4f)}
            15->{ring(12,12,9f);drawArc(color,90f,180f,true,p(3,3),Size(18*s,18*s))}
            16->{drawRoundRect(color,p(5,10),Size(14*s,11*s),CornerRadius(2*s),Stroke(2*s));arc(5f,180f,180f,10);line(12,14,12,16)}
            17->{line(5,8,12,15);line(12,15,19,8)}
            18->{repeat(4){line(4+it*5,20,4+it*5,17-it*5,2.7f)}}
            22->{drawRoundRect(color,p(2,6),Size(20*s,13*s),CornerRadius(5*s),Stroke(1.8f*s))
                line(6,12,10,12);line(8,10,8,14);drawCircle(color,s*1.25f,p(15,13));drawCircle(color,s*1.25f,p(18,10))}
            23->{drawRoundRect(color,p(2,4),Size(20*s,14*s),CornerRadius(2*s),Stroke(1.8f*s))
                line(8,21,16,21);poly(10,8,15,11,10,14)}
            24->{drawRoundRect(color,p(2,6),Size(13*s,12*s),CornerRadius(3*s),Stroke(1.8f*s))
                line(15,10,22,6);line(22,6,22,18);line(22,18,15,14)}
            25->{line(12,3,12,15);line(7,10,12,15);line(12,15,17,10);line(3,16,3,20);line(3,20,21,20);line(21,20,21,16)}
            26->{ring(12,9,6f);arc(4f,90f,180f,14);line(12,21,12,10);line(8,14,12,10);line(12,10,16,14)}
            27->{ring(9,8,3.3f);ring(17,9,2.6f);drawArc(color,180f,180f,false,p(2,14),Size(14*s,12*s),style=Stroke(1.8f*s));line(17,14,21,17);line(21,17,21,20)}
            20->{drawRoundRect(color,p(2,12),Size(20*s,8*s),CornerRadius(3*s),Stroke(1.8f*s))
                line(5,12,5,4);line(19,12,19,4);repeat(3){drawCircle(color,s,p(7+it*4,16))}}
            21->{ring(12,12,9f);line(12,6,12,12);line(12,12,16,15)}
            19->{line(5,14,5,21);line(5,21,19,21);line(19,21,19,14);line(12,3,12,15);line(7,8,12,3);line(12,3,17,8)}
        }
}


val blue @Composable get()=if(LocalNight.current)Color(0xff71baff) else Color(0xff1564be)
val violet @Composable get()=if(LocalNight.current)Color(0xffc0a1ff) else Color(0xff7041bd)
val mint @Composable get()=if(LocalNight.current)Color(0xff55e0b1) else Color(0xff047454)
val amber @Composable get()=if(LocalNight.current)Color(0xffffbd62) else Color(0xff935000)

@Composable fun Modifier.layer(hue:Color,corner:Int=26):Modifier {
    val shape=RoundedCornerShape(corner.dp)
    val base=panel
    return this.clip(shape).background(base).border(1.dp,hue.copy(.1f),shape)
}
@Composable fun MeasureTitle(icon:Int,name:String,color:Color,flow:Boolean=false) {
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
        Box(Modifier.size(27.dp).background(color.copy(.13f),CircleShape),contentAlignment=Alignment.Center){
            VelocityIcon(icon,color,18,flow=flow)
        }
        Text(name,fontFamily=Display,fontSize=15.sp,letterSpacing=(-.32).sp)
    }
}
@Composable fun Readings(d:Double?,u:Double?,traces:Pair<List<Double>,List<Double>>?=null,flow:Int=-1) {
    val unit=LocalUnits.current
    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        listOf(d,u).forEachIndexed { i,v->
            val hue=if(i==0)tint else blue
            Column(Modifier.weight(1f).layer(hue,21).padding(horizontal=14.dp,vertical=12.dp)) {
                MeasureTitle(8+i,if(i==0)"Download" else "Upload",hue,i==flow)
                Space(4)
                if(v==null && d==null && u==null) {
                    Space(5)
                    Note(if(i==0)"Video & browsing" else "Calls & sharing")
                    Space(6)
                } else {
                val number=v.speed(unit)
                Row(verticalAlignment=Alignment.Bottom) {
                    Text(number,fontFamily=Display,fontSize=if(number.length>5)25.sp else 33.sp,letterSpacing=(-1.4).sp)
                    Text(" $unit",Modifier.padding(bottom=5.dp),fontSize=12.sp,color=muted)
                }
                }
                if(traces!=null)VelocityInteractiveChart(if(i==0)traces.first else traces.second,"Speed in Mbps",hue,height=62)
            }
        }
    }
}
