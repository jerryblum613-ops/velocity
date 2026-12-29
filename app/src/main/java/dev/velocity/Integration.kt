package dev.velocity

import android.app.*
import android.appwidget.*
import android.content.*
import android.graphics.*
import android.os.Build
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.core.content.FileProvider
import java.io.File
import java.util.Date

private fun Context.openApp()=PendingIntent.getActivity(this,0,
    Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    PendingIntent.FLAG_IMMUTABLE)
class QuickTest:TileService() {
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated") // API 31–33 lack the PendingIntent overload.
    @Suppress("DEPRECATION")
    override fun onClick() {
        if(Build.VERSION.SDK_INT>=34) startActivityAndCollapse(openApp())
        else startActivityAndCollapse(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
class Latest:AppWidgetProvider() {
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray) { widget(context,update=false) }
}
fun widget(c:Context,r:Result?=null,update:Boolean=true) {
    val prefs=c.getSharedPreferences("velocity",0)
    if(update) prefs.edit().putLong("latestTime",r?.time?:0L).putString("latest",r?.let { "↓ ${it.down.rate.f()}    ↑ ${it.up.rate.f()} Mbps" }).apply()
    val views=RemoteViews(c.packageName,R.layout.latest)
    val stamp=prefs.getLong("latestTime",0L)
    val title=if(stamp>0) "VELOCITY  /  "+java.text.SimpleDateFormat("MMM d, HH:mm",java.util.Locale.getDefault()).format(Date(stamp)) else "Velocity"
    views.setTextViewText(R.id.widget_header,title)
    views.setTextViewText(R.id.latest,prefs.getString("latest","Start a test"))
    views.setOnClickPendingIntent(R.id.widget,c.openApp())
    AppWidgetManager.getInstance(c).updateAppWidget(ComponentName(c,Latest::class.java),views)
}
suspend fun share(c:Context,r:Result) {
    val uri=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val bitmap=Bitmap.createBitmap(1080,720,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap)
    canvas.drawColor(0xff101113.toInt())
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    fun label(text:String,x:Int,y:Int,size:Int,color:Int=Color.WHITE) {
        paint.color=color; paint.textSize=size.toFloat()
        paint.typeface=if(size>44)c.resources.getFont(R.font.manrope) else Typeface.MONOSPACE
        canvas.drawText(text,x.toFloat(),y.toFloat(),paint)
    }
    label("VELOCITY   /   TEST",70,104,40,0xffff6542.toInt())
    label(r.transport,810,104,32)
    listOf(r.down,r.up).forEachIndexed { i,t->
        val x=70+i*500
        label(if(i==0) "DOWNLOAD" else "UPLOAD",x,225,30,Color.LTGRAY)
        label(t.rate.f(),x,345,if(t.rate.f().length>6)76 else 95)
        label("Mbps",x,405,34,if(i==0)0xffff6542.toInt() else 0xff71baff.toInt())
        paint.strokeWidth=6f
        paint.color=if(i==0)0xffff6542.toInt() else 0xff71baff.toInt()
        val samples=t.samples
        for(j in 1..samples.lastIndex) {
            fun y(k:Int)=540f-80f*(samples[k]/samples.max().coerceAtLeast(.001)).toFloat()
            val dx=405f/samples.lastIndex
            canvas.drawLine(x+dx*(j-1),y(j-1),x+dx*j,y(j),paint)
        }
    }
    label("Idle ${r.ping.ms()}    ·    Jitter ${r.jitter.ms()}    ·    ${java.text.DateFormat.getDateInstance().format(Date(r.time))}",70,645,32)
    val file=File(File(c.cacheDir,"cards").apply { mkdirs() },"velocity.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
    FileProvider.getUriForFile(c,"dev.velocity.share",file)
    }
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png")
        .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Share result"))
}
