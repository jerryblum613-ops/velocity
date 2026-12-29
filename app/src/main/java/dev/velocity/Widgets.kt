package dev.velocity

import android.appwidget.*
import android.content.*
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.*
import java.util.Date
import kotlin.math.*

enum class Snapshot(val title:String,val icon:Int) {
    QUALITY("Quality",14), SPEED("Speed",0), WIFI("Wi-Fi signal",7), HISTORY("Downloads",2),
    QUICK("Open Speed",0), STABILITY("Reliability",6)
}

abstract class SnapshotProvider(private val kind:Snapshot):AppWidgetProvider(){
    override fun onUpdate(c:Context,manager:AppWidgetManager,ids:IntArray){
        manager.updateAppWidget(ids,renderWidget(c,kind))
    }
}
class QualitySnapshot:SnapshotProvider(Snapshot.QUALITY)
class Latest:SnapshotProvider(Snapshot.SPEED)
class WifiSnapshot:SnapshotProvider(Snapshot.WIFI)
class Trend:SnapshotProvider(Snapshot.HISTORY)
class Launcher:SnapshotProvider(Snapshot.QUICK)
class Reliability:SnapshotProvider(Snapshot.STABILITY)

private val providers=mapOf(Snapshot.QUALITY to QualitySnapshot::class.java,Snapshot.SPEED to Latest::class.java,Snapshot.HISTORY to Trend::class.java,
    Snapshot.WIFI to WifiSnapshot::class.java,Snapshot.STABILITY to Reliability::class.java)
private val Context.velocity get()=getSharedPreferences("velocity",0)
private fun refresh(c:Context,kind:Snapshot){
    val manager=AppWidgetManager.getInstance(c)?:return
    val ids=manager.getAppWidgetIds(ComponentName(c,providers.getValue(kind)))
    if(ids.isNotEmpty())manager.updateAppWidget(ids,renderWidget(c,kind))
}

fun widget(c:Context,r:Result?,history:List<Double> = emptyList()){
    val score=r?.score()
    val edit=c.velocity.edit().remove("latest").putLong("latestTime",r?.time?:0L)
        .putString("down",r?.down?.rate?.toString()).putString("up",r?.up?.rate?.toString())
        .putString("quality",score?.value?.toString())
        .putString("rating",score?.let{it.rating+if(it.partial)" · Partial" else ""})
        .putString("trend",history.joinToString(","))
    if(r==null)edit.remove("replies").remove("repliesAt").remove("wifi").remove("wifiAt")
    edit.apply()
    providers.keys.forEach {refresh(c,it)}
}
fun cacheSignal(c:Context,dbm:Int){
    val p=c.velocity
    if(!p.getBoolean("save",true))return
    val now=System.currentTimeMillis()
    if(now-p.getLong("wifiAt",0L) in 0L..29999L)return
    if(AppWidgetManager.getInstance(c)?.getAppWidgetIds(ComponentName(c,WifiSnapshot::class.java))?.isNotEmpty()!=true)return
    p.edit().putLong("wifiAt",now).putString("wifi",dbm.toString()).apply()
    refresh(c,Snapshot.WIFI)
}
fun cacheReliability(c:Context,values:List<Double?>){
    if(!c.velocity.getBoolean("save",true))return
    c.velocity.edit().putLong("repliesAt",System.currentTimeMillis())
        .putString("replies",values.joinToString(","){it?.toString()?:"-"}).apply()
    refresh(c,Snapshot.STABILITY)
}

internal fun renderWidget(c:Context,kind:Snapshot):RemoteViews{
    val p=c.velocity
    val quick=kind==Snapshot.QUICK
    val views=RemoteViews(c.packageName,if(quick)R.layout.quick else R.layout.latest)
    val stamp=p.getLong(when(kind){Snapshot.WIFI->"wifiAt"; Snapshot.STABILITY->"repliesAt";else->"latestTime"},0)
    val values=when(kind){
        Snapshot.QUALITY->p.getString("quality",null)
        Snapshot.STABILITY->p.getString("replies",null)
        Snapshot.HISTORY->p.getString("trend",null)
        Snapshot.WIFI->p.getString("wifi",null)
        else->p.getString("down",null)
    }?.takeIf{it.isNotBlank()}?.split(",")?.map{it.toDoubleOrNull()}.orEmpty()
    val measured=values.filterNotNull()
    val latest=measured.lastOrNull()
    val unit=p.getString("unit","Mbps")?:"Mbps"
    val value=when {
        quick->"Open Speed"
        values.isEmpty()->when(kind){
            Snapshot.WIFI->"Open on Wi-Fi"
            Snapshot.STABILITY->"Run Stability"
            else->"Run Speed"
        }
        kind==Snapshot.QUALITY->latest?.toInt().toString()+" / 100"
        kind==Snapshot.STABILITY->(100.0*measured.size/values.size).f()+"%"
        kind==Snapshot.WIFI->latest?.toInt().toString()+" dBm"
        kind==Snapshot.HISTORY->measured.average().speed(unit)+" "+unit+" avg"
        else->latest.speed(unit)+" "+unit
    }
    val hue=when(kind){Snapshot.WIFI->Color(0xff71baff);Snapshot.STABILITY->Color(0xff55e0b1);else->Coral}
    val bitmap=Bitmap.createBitmap(208,208,Bitmap.Config.ARGB_8888)
    CanvasDrawScope().draw(Density(1f),LayoutDirection.Ltr,Canvas(bitmap.asImageBitmap()),Size(208f,208f)){
        val track=Color.White.copy(.16f)
        when {
            kind==Snapshot.HISTORY && latest!=null->{
                val peak=measured.max().coerceAtLeast(.01)
                val points=measured.mapIndexed{i,v->Offset(10+188f*i/max(1,measured.lastIndex),174-130f*(v/peak).toFloat())}
                drawPoints(points,PointMode.Polygon,hue,7f,StrokeCap.Round)
                drawCircle(hue,10f,points.last())
            }
            kind==Snapshot.STABILITY && values.isNotEmpty()->{
                val recent=values.takeLast(60)
                cells(recent,60,8,listOf(hue,Color(0xffffbd62),Color(0xffff8987),track,Color.White))
            }
            else->{
                val f=when{quick->1f;latest==null->0f;kind==Snapshot.QUALITY->latest.toFloat()/100f;kind==Snapshot.WIFI->((latest+95)/56).toFloat()
                    else->(ln(1+latest)/ln(2501.0)).toFloat()}
                segments(f,hue,track)
                inset(58f){glyph(kind.icon,hue)}
            }
        }
    }
    views.setImageViewBitmap(if(quick)R.id.widget else R.id.graphic,bitmap)
    if(!quick){
        val date=if(stamp>0)java.text.SimpleDateFormat("MMM d, HH:mm",java.util.Locale.getDefault()).format(Date(stamp)) else ""
        val extra=when(kind){
            Snapshot.QUALITY->p.getString("rating",null)?.plus("\n").orEmpty()
            Snapshot.SPEED->p.getString("up",null)?.toDoubleOrNull()?.let{"↑ "+it.speed(unit)+" "+unit+"\n"}.orEmpty()
            Snapshot.STABILITY->if(values.isEmpty())"" else "Last ${min(60,values.size)} of ${values.size}\n"
            Snapshot.HISTORY->if(values.isEmpty())"" else "${values.size} tests · "
            else->""
        }
        views.setTextViewText(R.id.widget_header,kind.title)
        views.setTextColor(R.id.widget_header,hue.toArgb())
        views.setTextViewText(R.id.latest,value)
        views.setTextViewText(R.id.stamp,extra+date)
    }
    views.setOnClickPendingIntent(R.id.widget,c.openApp())
    return views
}
