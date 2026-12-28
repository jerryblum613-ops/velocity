package dev.velocity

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
    @Test fun phone()=capture("phone")
    @Test @Config(qualifiers="w1000dp-h760dp-mdpi") fun tablet()=capture("tablet")
    private fun capture(name:String) {
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(750,TimeUnit.MILLISECONDS)
        val view=controller.get().window.decorView
        val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        view.draw(Canvas(image))
        val output=File("build/renders/$name.png")
        output.parentFile!!.mkdirs()
        output.outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}
        Assert.assertTrue(output.length()>5000)
        controller.pause().stop().destroy()
    }
}
