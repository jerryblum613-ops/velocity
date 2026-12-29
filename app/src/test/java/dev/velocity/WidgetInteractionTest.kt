package dev.velocity

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetInteractionTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()

    @Test fun detailsToggleAndMissedRepliesRemainInspectable(){
        ui.runOnUiThread {
            ui.activity.setContent {
                MaterialTheme(colorScheme=palette("Dark")){
                    CompositionLocalProvider(LocalMotionOff provides true){
                        Column {
                            VelocityWidget(Modifier,21,"Latency",violet,"17 ms",
                                listOf(15.0,19.0),"Idle latency in ms","Jitter 4 ms")
                            VelocityMosaic(listOf(17.0,null,155.0),60)
                        }
                    }
                }
            }
        }
        val heading=ui.onNodeWithText("Latency")
        heading.performClick()
        ui.onNodeWithText("Jitter 4 ms").assertIsDisplayed()
        heading.performClick()
        ui.onNodeWithText("Jitter 4 ms").assertDoesNotExist()
        val grid=ui.onNodeWithContentDescription("Response timeline")
        fun select(column:Int){
            grid.performTouchInput { click(Offset(width*(column+.5f)/15,height/8f)) }
        }
        select(1)
        ui.onNodeWithText("No response",substring=true).assertIsDisplayed()
        select(2)
        ui.onNodeWithText("Elevated",substring=true).assertIsDisplayed()
        select(2)
        ui.onNodeWithText("Elevated",substring=true).assertDoesNotExist()
    }
}
