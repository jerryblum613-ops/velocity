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

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import java.io.File
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

// Review fixtures are compiled only into JVM tests. No test result enters Room.
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w432dp-h960dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val link=Link("Wi-Fi","Studio 5G",-52,linkedMapOf(
        "Network" to "Studio 5G","Band" to "5 GHz · 5180 MHz","Standard" to "Wi-Fi 6",
        "Link" to "1201 Mbps","Channel" to "36","Security" to "WPA3 SAE","VPN" to "Not detected"),true)
    private val idle=listOf(15.4,13.6,17.1,12.0,18.7,21.3,14.8,13.1,20.2,15.3,16.5,14.1,
        13.6,15.2,12.7,18.2,19.5,15.2,14.9,21.4,22.1,14.7,13.2,15.3)
    private val trace=listOf(2.0,57.0,236.0,320.0,284.0,347.0,350.0,412.0,395.0,416.0,346.0,
        372.0,381.0,429.0,423.0,370.0,401.0,412.0,419.0,405.0)
    private val result=Result(Transfer(382.4,trace,36.2),Transfer(84.7,trace.map{it*.22},48.3),
        idle,164000000,11.6,EDGE,link.name,false,probeLog=idle,signal=-52)
    private val history=listOf(382.4,340.0,422.0,415.0,366.0,354.0,383.0,304.0,217.0,283.0,312.0,283.0,320.0).mapIndexed {i,d->
        result.copy(signal=if(i==1)-98 else -52,time=result.time-i*86400000L,down=result.down.copy(rate=d),up=result.up.copy(rate=84.7-i*3+i%3*15),
            network=if(i%3==1)"Mobile" else link.name,transport=if(i%3==1)"Cellular" else "Wi-Fi",cell=i%3==1)
    }
    private val signals=listOf(-70,-72,-66,-64,-61,-62,-54,-57,-52,-50,-49,-53,-54,-55,-51,-52).map{it.toDouble()}
    private fun snap(name:String) {
        ui.waitForIdle()
        val view=ui.activity.window.decorView
        val out=File("build/gallery/$name.png")
        out.parentFile!!.mkdirs()
        val b=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        ui.runOnUiThread {view.draw(Canvas(b))}
        out.outputStream().use { b.compress(Bitmap.CompressFormat.PNG,100,it) }
        b.recycle()
        Assert.assertTrue(name,out.length()>12000)
    }
    @Test fun launcherSnapshots(){
        val c=ui.activity
        val host=android.widget.FrameLayout(c)
        fun draw(kind:Snapshot){
            val view=renderWidget(c,kind).apply(c,host)
            val width=if(kind==Snapshot.QUICK)300 else 900
            val exact=android.view.View.MeasureSpec.EXACTLY
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,exact),android.view.View.MeasureSpec.makeMeasureSpec(330,exact))
            view.layout(0,0,width,330)
            val b=Bitmap.createBitmap(width,330,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(b))
            val file=File("build/renders/widget-$kind.png")
            requireNotNull(file.parentFile).mkdirs()
            file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG,100,it) }
            Assert.assertTrue(file.length()>1000)
        }
        ui.runOnUiThread {
            val p=c.getSharedPreferences("velocity",0)
            widget(c,result,trace)
            cacheReliability(c,listOf(19.0,null,160.0)+idle+idle)
            p.edit().putString("wifi","-52").putLong("wifiAt",result.time).apply()
            Snapshot.entries.forEach { draw(it) }
            widget(c,null)
            Assert.assertFalse(p.contains("replies") || p.contains("wifi") || p.contains("down"))
        }
    }
    @Test fun allScreens() {
        fun tap(label:String) {ui.onNodeWithText(label).performClick();ui.waitForIdle()}
        for(theme in listOf("Dark","Light")) {
            tap("Settings");tap(theme)
            ui.onAllNodesWithText("Settings").onFirst().performScrollTo()
            ui.waitForIdle()
            snap("$theme-settings")
            tap("Test");tap("Speed")
            snap("$theme-speed")
            tap("Gaming");snap("$theme-gaming")
            tap("Stability");snap("$theme-stability")
            tap("Wi-Fi");snap("$theme-disconnected")
            tap("Network");snap("$theme-network")
            tap("History");snap("$theme-empty")
            tap("Go to Speed")
            ui.onNodeWithText("Start test").assertExists()
            tap("Settings")
            ui.onNodeWithText("Download time calculator").performScrollTo().performClick()
            ui.onNodeWithText("Typeface license").performScrollTo()
            snap("$theme-settings-tools")
            ui.onNodeWithText("Appearance").performScrollTo()
            tap("Test")
        }
        val model=ViewModelProvider(ui.activity)[Model::class.java]
        var theme by mutableStateOf("Dark")
        var page by mutableStateOf("download")
        ui.runOnUiThread {
            ui.activity.setContent {
                key(theme,page) {
                    MaterialTheme(colorScheme=palette(theme)) {
                        CompositionLocalProvider(LocalMotionOff provides true,LocalNight provides (theme=="Dark")) {
                            val tab=when(page){"analytics","history-detail","compare","technical"->2;"wifi-network","cellular"->1;else->0}
                            val mode=when(page){"gaming-result","gaming-live"->"Gaming";"coverage","map","survey"->"Wi-Fi";"monitor"->"Stability";else->"Speed"}
                            val current=if(page=="cellular")Link("Cellular","Mobile",-88,mapOf("Operator" to "Mobile",
                                "Radio" to "5G NR","SS RSRP" to "-88 dBm","SS SINR" to "21 dB","VPN" to "Not detected"),true) else link
                            Scaffold(bottomBar={Dock(tab){}}) {insets->
                                Column(Modifier.padding(insets).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp)){
                                    Tech("DESIGN PREVIEW   /   SAMPLE DATA",tint,11)
                                    Masthead(tab,current)
                                    if(tab==0) ModeBar(mode,false){}
                                    when(page){
                                        "analytics"->History(history)
                                        "connecting","slow","offline","cancelled","switched","timeout"->{
                                            val issue=Problem.entries.firstOrNull {it.name.lowercase()==page}
                                            Everyday(mode,if(page=="offline")Link() else link,
                                                Live(issue?.title?:"Connecting",problem=issue,slow=page=="slow"),
                                                null,issue==null,false,true,model,EDGE,true)
                                        }
                                        "compare"->{Heading("Compare tests");ComparePair(history.take(2),"Mbps")}
                                        "technical"->Details(result)
                                        "survey"->RoomSurvey(-61,mapOf("Kitchen" to -50,"Bedroom" to -74,"Living room" to -62)){true}
                                        "quality"->QualityPanel(result)
                                        "limited"->QualityPanel(result.copy(probeLog=null,up=result.up.copy(loaded=null)))
                                        "plan"->Benchmarks(result,history)
                                        "uses"->Practical(result)
                                        "estimate"->DownloadTime(result)
                                        "personal"->Benchmarks(result,history)
                                        "map"->MapGrid(remember { mutableStateOf(intArrayOf(
                                            -60,-52,-50,-55,-62,-58,0,-56,-71,-66,0,-62,
                                            -75,-70,-68,-59,0,-81,-76,-65,0,-79,-73,-71
                                        )) },-71,23,{}){true}
                                        "history-detail"->{Note(result.date()+" · "+result.network);Readings(result.down.rate,result.up.rate,result.down.samples to result.up.samples);QualityPanel(result);InsightBlock(result,history);Intelligence(result,history,true);Details(result)}
                                        "coverage"->Coverage(link,signals,true)
                                        "wifi-network","cellular"->NetworkPage(current,if(page=="cellular")signals.map{it-36} else signals,emptyList())
                                        "monitor"->{
                                            StabilityScope(idle+listOf(null,46.2,31.6)+idle,60,52)
                                            Action("Stop test",true){}
                                            Line("DNS · example.com","17 ms")
                                        }
                                        else -> {
                                            val done=page in listOf("completed","gaming-result")
                                            val up=page=="upload"
                                            val live=Live(if(up)"Uploading" else if(page=="gaming-live")"Idle latency" else "Downloading",
                                                if(up)84.7 else if(page=="gaming-live")null else 382.4,if(up)result.up.samples else trace,
                                                if(up).83f else .48f,if(up)382.4 else null,15.3,81000000,idle,idle)
                                            Everyday(mode,link,live,if(done)result.copy(gaming=mode=="Gaming") else null,
                                                !done,false,true,model,EDGE,true)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        for(t in listOf("Dark","Light")) for(p in listOf("download","upload","completed","gaming-live","gaming-result",
                "connecting","slow","offline","cancelled","switched","timeout","monitor","coverage","wifi-network","cellular","analytics","history-detail","technical","map","compare",
                "survey","quality","limited","plan","uses","estimate","personal")) {
            ui.activity.getSharedPreferences("plans",0).edit().putString("country",if(p=="personal")"ZZ" else "IL")
                .putString("Wi-Fi/Studio 5G/down","500").putString("Wi-Fi/Studio 5G/up","100").apply()
            ui.runOnUiThread {theme=t;page=p}
            if(p=="quality")tap("Connection quality")
            if(p=="uses")tap("Online gaming")
            if(p=="personal")ui.onNodeWithText("Choose a country").assertExists()
            if(p=="technical") {
                tap("Technical details")
                ui.onNodeWithText("Packet loss").performScrollTo()
            }
            snap("$t-sample-$p")
            if(p=="analytics"){
                val plot=ui.onNode(hasContentDescription("Download, range",substring=true))
                plot.performTouchInput { swipeLeft() }
                ui.waitForIdle()
                ui.onNodeWithText("Selected download").assertExists()
                snap("$t-sample-scrub")
                plot.performTouchInput { pinch(centerLeft+androidx.compose.ui.geometry.Offset(width*.4f,0f),
                    centerRight-androidx.compose.ui.geometry.Offset(width*.4f,0f),centerLeft,centerRight) }
                ui.onNodeWithText("Reset zoom").assertExists().performClick()
            }
        }
    }
}
