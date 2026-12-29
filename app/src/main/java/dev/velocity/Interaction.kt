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

import android.net.ConnectivityManager
import android.net.Network
import android.provider.Settings
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*

object Motion {
    const val touch=125
    const val change=205
    const val finish=345
}

@Composable fun systemReduced():Boolean {
    val resolver=LocalContext.current.contentResolver
    fun disabled()=Settings.Global.getFloat(resolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)==0f
    var off by remember {mutableStateOf(disabled())}
    DisposableEffect(resolver) {
        val observer=object:android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange:Boolean) { off=disabled() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),false,observer)
        onDispose {resolver.unregisterContentObserver(observer)}
    }
    return off
}

@Composable fun themeTransition(target:ColorScheme,off:Boolean):ColorScheme {
    @Composable fun shade(value:Color):Color {
        val shade by animateColorAsState(value,if(off)snap() else tween(Motion.change),label="appearance")
        return shade
    }
    val bg=shade(target.background)
    val label=shade(target.onSurface)
    val tile=shade(target.surfaceContainer)
    return target.copy(background=bg,surface=bg,onSurface=label,onBackground=label,
        surfaceContainer=tile,surfaceContainerLow=tile,surfaceContainerHigh=tile,
        primary=shade(target.primary),onSurfaceVariant=shade(target.onSurfaceVariant))
}

@Composable fun Modifier.press(source:MutableInteractionSource):Modifier {
    val down by source.collectIsPressedAsState()
    val scale=easing(if(down).95f else 1f,"touch")
    return graphicsLayer {scaleX=scale.value;scaleY=scale.value;alpha=if(down).78f else 1f}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable fun Modifier.copyValue(name:String,value:String):Modifier {
    if(value in listOf("Unavailable","—","Hidden by Android"))return this
    val clip=LocalClipboardManager.current
    val haptic=LocalHapticFeedback.current
    val context=LocalContext.current
    val off=LocalMotionOff.current
    fun copy() {
        clip.setText(AnnotatedString(value))
        if(!off) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if(android.os.Build.VERSION.SDK_INT<33)
            android.widget.Toast.makeText(context,"$name copied",android.widget.Toast.LENGTH_SHORT).show()
    }
    return combinedClickable(onClickLabel="Copy $name",onLongClickLabel="Copy $name",onLongClick={copy()}){ copy() }
}

@Composable fun ObserveConnection(tab:Int,walking:Boolean,monitor:Boolean,model:Model,
                                  onSample:(Link)->Unit) {
    val context=LocalContext.current.applicationContext
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val listener by rememberUpdatedState(onSample)
    LaunchedEffect(tab,walking,monitor,lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val cm=context.manager()
            callbackFlow {
                val callback=object:ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network:Network) {trySend(Unit)}
                    override fun onLost(network:Network){trySend(Unit)}
                    override fun onCapabilitiesChanged(network:Network,caps:android.net.NetworkCapabilities){trySend(Unit)}
                }
                val registered=runCatching {cm.registerDefaultNetworkCallback(callback)}.isSuccess
                val ticker=launch {
                    while(isActive){send(Unit);delay(if(walking)1000L else if(tab==1||monitor)3000L else 10000L)}
                }
                awaitClose {ticker.cancel();if(registered)cm.unregisterNetworkCallback(callback)}
            }.conflate().collect {
                val (net,fresh)=withContext(Dispatchers.IO){
                    cm.activeNetwork to runCatching{context.link()}.getOrDefault(Link())
                }
                model.networkChanged(net)
                listener(fresh)
            }
        }
    }
}

@Composable fun InsightBlock(r:Result,history:List<Result>) {
    val finding=remember(r,history){r.insight(history)}
    val off=LocalMotionOff.current
    val entry=remember(r.time){Animatable(if(off)1f else 0f)}
    LaunchedEffect(entry){entry.animateTo(1f,tween(Motion.finish))}
    Row(Modifier.fillMaxWidth().graphicsLayer{alpha=entry.value;translationY=(1-entry.value)*12.dp.toPx()}
        .background(panel,RoundedCornerShape(15.dp)).padding(15.dp)) {
        Mark(5,tint,23)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(finding.title,fontFamily=Display,fontSize=19.sp,lineHeight=23.sp,letterSpacing=(-.5).sp)
            Space(4)
            Note(finding.explanation)
        }
    }
}
@Composable fun IssueLine(problem:Problem) {
    val context=LocalContext.current
    Column(Modifier.fillMaxWidth().semantics {liveRegion=LiveRegionMode.Polite}.padding(top=8.dp)) {
        Text(problem.help,color=if(problem==Problem.CANCELLED)muted else errorInk,fontSize=15.sp,lineHeight=20.sp)
        if(problem==Problem.OFFLINE)TextButton({
            context.startActivity(android.content.Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        }) {Text("Open internet settings",color=accentText)}
    }
}

@Composable fun AnimatedMetric(value:Double?,unit:String,digits:(Double)->String,large:Int=75) {
    val number=remember(unit){Animatable((value?:0.0).toFloat())}
    val off=LocalMotionOff.current
    LaunchedEffect(value,off) {
        if(value!=null) {
            if(off || number.value==0f)number.snapTo(value.toFloat())
            else number.animateTo(value.toFloat(),tween(170))
        }
    }
    BigValue(when {value==null->"—";number.isRunning->digits(number.value.toDouble());else->digits(value)},unit,large)
}
