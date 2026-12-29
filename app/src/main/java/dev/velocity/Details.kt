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

import kotlin.math.*

data class Use(val title:String,val down:Int,val up:Int=1,val latency:Int=200,val variation:Int=60)
val uses=listOf(Use("4K streaming",25),Use("8K streaming",80),Use("Online gaming",5,2,60,15),
    Use("Cloud gaming",35,5,45,12),Use("Video calls",5,5,120,30),Use("Large downloads",100),
    Use("Remote work",15,5,120,30),Use("Several users",100,20,100,25))
fun Result.reason(use:Use)=when {
    down.rate<use.down -> "Below ${use.down} Mbps down"
    up.rate<use.up -> "Below ${use.up} Mbps up"
    ping>use.latency -> "Idle above ${use.latency} ms"
    jitter>use.variation -> "Jitter above ${use.variation} ms"
    else -> "Good fit"
}
fun Result.penalty()=listOfNotNull(down.loaded,up.loaded).maxOrNull()?.let { max(0.0,it-ping) }
fun Result.advice()=buildList {
    if(ping>100) add("Long idle response. Compare a nearer endpoint and test without a VPN if appropriate.")
    if(jitter>25) add("Uneven timing. Move closer to the router and compare with Ethernet.")
    if((penalty()?:0.0)>50) add("Delay rose under load. Congestion or buffering is possible. Pause syncing or try smart queue management on the router.")
    if(up.rate<5) add("Upload may limit video calls. Pause backups and retest.")
    if(down.rate<15) add("Limited download capacity. Compare off-peak hours and another network.")
}
@Composable fun Details(r:Result,showTiming:Boolean=true) {
    val c=LocalContext.current
    val unit=LocalUnits.current

    Space(16)

    if(showTiming) {
    PairStats("Idle latency",r.ping.ms(),"Jitter",r.jitter.ms())
    }
    VelocityWidget("Latency under load") {
    Line("Stability estimate",when { r.jitter<10->"Steady idle timing";r.jitter<25->"Variable timing";else->"High variation" })
    Line("Loaded ↓",r.down.loaded.ms())
    Line("Loaded ↑",r.up.loaded.ms())
    Line("Bufferbloat",r.penalty()?.let { (if(it>50)"High" else if(it>20)"Moderate" else "Low")+" · +"+it.ms() } ?: "Unavailable")
    }
    if(r.advice().isNotEmpty()) VelocityWidget("What to try") { r.advice().forEach { Note(it);Space(8) } }
    VelocityWidget("Throughput graphs") {
    listOf(r.down,r.up).forEachIndexed { i,t->
        Line(if(i==0)"Download" else "Upload",t.rate.speed(unit)+" "+unit)
        VelocityInteractiveChart(t.samples,"Speed in Mbps",if(i==0)tint else blue)
        Note("Peak sample  ${t.samples.maxOrNull().speed(unit)} $unit")
    }
    }
    VelocityWidget("More activities") {
    Note("These estimates depend on the service and other devices sharing your connection.")
    uses.filter {it.title in listOf("8K streaming","Cloud gaming","Remote work")}.forEach { Line(it.title,r.reason(it)) }
    }
    VelocityWidget("Technical details") {
    Line("Test duration","${r.seconds.f()} seconds")
    Line("Payload","${(r.bytes/1e6).f()} MB")
    Line("Server",r.server.removePrefix("https://"))
        Line("Path",r.transport+" · "+r.network)
        Line("Packet loss","Unavailable over HTTP")
        Note("Idle HTTP round trips in ms • "+r.idle.joinToString { it.f() })
        Note("Jitter is the mean absolute change between consecutive probes. Bufferbloat uses the largest available loaded median minus idle. Rates include request time. Upload samples count completed requests, so peaks can be bursty. Short tests may miss loaded probes. Protocol overhead is excluded from payload.")
    }
    Rule()
    val scope=rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }
    TextButton({scope.launch {
        preparing=true
        try {share(c,r)} catch(e:Exception) {
            ensureActive()
            android.widget.Toast.makeText(c,"Couldn’t share this result. Try again.",android.widget.Toast.LENGTH_SHORT).show()
        } finally {preparing=false}
    }},enabled=!preparing,modifier=Modifier.fillMaxWidth()) { VelocityIcon(19,tint,20);Text("  Share result card",fontFamily=Display,fontSize=17.sp) }
}
@Composable fun Calculator(measured:Double?) {

    var size by rememberSaveable { mutableStateOf("") }
    var speed by rememberSaveable(measured) { mutableStateOf(measured?.f().orEmpty()) }
    OutlinedTextField(size,{size=it},label={Text("File size • GB")},singleLine=true)
    OutlinedTextField(speed,{speed=it},label={Text("Speed • Mbps")},singleLine=true)
    val seconds=(size.toDoubleOrNull()?:0.0)*8000/(speed.toDoubleOrNull()?:0.0)
    if(seconds.isFinite() && seconds>0) Line("Ideal time",if(seconds>60)"${(seconds/60).f()} min" else "${seconds.f()} s")
    Spacer(Modifier.height(18.dp))
}
