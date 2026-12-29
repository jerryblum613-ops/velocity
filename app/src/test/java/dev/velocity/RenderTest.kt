package dev.velocity

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenderTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    @Test fun dialFollowsTheRunEvenBeforeTheFirstSample() {
        val model=androidx.lifecycle.ViewModelProvider(ui.activity)[Model::class.java]
        ui.runOnUiThread {model.running.value=true}
        ui.onNodeWithText("Stop test").assertExists()
        ui.onNodeWithText("Ready").assertDoesNotExist()
        ui.onNodeWithText("Connecting").assertExists()
        ui.runOnUiThread {model.live.value=Live("Downloading",41.0,listOf(41.0),.4f)}
        ui.onNodeWithText("Downloading").assertExists()
        ui.onNodeWithText("Stop test").performClick()
        ui.onNodeWithText(Problem.CANCELLED.help).assertExists()
        ui.onNodeWithText("Try again").assertExists()
        ui.onNodeWithText("History").performClick()
        ui.onNodeWithText("Your first reading starts here").assertExists()
    }
    @Test fun phone()=capture("phone")
    @Test @Config(qualifiers="w1000dp-h760dp-mdpi") fun tablet()=capture("tablet")
    @Test @Config(qualifiers="w360dp-h740dp-xhdpi") fun compactLight()=capture("light")
    private fun capture(name:String) {
        val view=ui.activity.window.decorView
        fun select(label:String) {
            ui.onNodeWithText(label).performClick()
            ui.waitForIdle()
        }
        if(name=="light" || name=="phone") {
            select("Settings")
            select(if(name=="light") "Light" else "Dark")
            select("Test")
        }
        ui.waitForIdle()
        fun render(name:String) {
        val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        ui.runOnUiThread { view.draw(Canvas(image)) }
        if(name=="light") Assert.assertTrue(android.graphics.Color.red(image.getPixel(5,100))>180)
        if(name=="phone") Assert.assertEquals(0xff101113.toInt(),image.getPixel(5,100))
        val output=File("build/renders/$name.png")
        output.parentFile!!.mkdirs()
        output.outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}
        Assert.assertTrue(output.length()>5000)
        }
        render(name)
        if(name=="phone") {
            val screens=mapOf("Gaming" to "Test gaming","Stability" to "Test stability","Wi-Fi" to "Connect to Wi-Fi",
                "Network" to "Connection details","History" to "Your first reading starts here","Settings" to "Appearance")
            screens.forEach { (label,expected) ->
                select(label)
                ui.onNodeWithText(expected).assertExists()
                render(label.lowercase())
            }
        }
    }
}
