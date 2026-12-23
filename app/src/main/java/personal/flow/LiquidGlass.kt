package personal.flow

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import kotlin.math.*

private val mainTabs=listOf("Финансы","Накопления","Профиль")

@Composable internal fun motionEnabled(): Boolean {
    val resolver=LocalContext.current.contentResolver
    fun read() = runCatching {
        Settings.Global.getFloat(resolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f
    }.getOrElse { ValueAnimator.areAnimatorsEnabled() }
    var enabled by remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer=object: ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { enabled=read() }
        }
        val registered=runCatching {
            resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),false,observer)
        }.isSuccess
        enabled=read()
        onDispose { if(registered) resolver.unregisterContentObserver(observer) }
    }
    return enabled
}

internal val LocalAutoQuality=androidx.compose.runtime.compositionLocalOf<GlassQuality?> { null }

@Composable internal fun effectiveQuality(settings: GlassSettings): GlassQuality {
    if(settings.quality!=GlassQuality.AUTO) return settings.quality
    val shared=LocalAutoQuality.current
    if(shared!=null) return shared
    val context=LocalContext.current
    val power=context.getSystemService(PowerManager::class.java)
    val lowRam=remember(context) {
        val manager=context.getSystemService(ActivityManager::class.java)
        val info=ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        manager.isLowRamDevice || info.totalMem<=4L*1024*1024*1024
    }
    var saving by remember(power) { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(context,power) {
        val receiver=object: BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) { saving=power.isPowerSaveMode }
        }
        context.registerReceiver(receiver,IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),Context.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return if(settings.quality==GlassQuality.AUTO) {
        if(lowRam || saving) GlassQuality.ECO else GlassQuality.BALANCED
    } else settings.quality
}

@Composable internal fun GlassNavigation(selected: String, light: Boolean, settings: GlassSettings,
    screenBackdrop: GraphicsLayer?, screenOrigin: Offset, tabs:List<String> = mainTabs, scrollable:Boolean=false, select: (String)->Unit) {
    val compact=screenBackdrop==null
    val rtl=androidx.compose.ui.platform.LocalLayoutDirection.current==androidx.compose.ui.unit.LayoutDirection.Rtl
    val quality=effectiveQuality(settings)
    val density=LocalDensity.current.density
    val animate=motionEnabled()
    val cols=when(quality) { GlassQuality.ECO -> 16; GlassQuality.HIGH -> 32; else -> 24 }
    val rows=when(quality) { GlassQuality.ECO -> 6; GlassQuality.HIGH -> 12; else -> 8 }
    val motion=remember(cols,rows,tabs.size) { GlassMotion(cols,rows,tabs.size) }
    val surface=remember(cols,rows) { GlassSurface(cols,rows) }
    var backdropOffset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val index=tabs.indexOf(selected).coerceAtLeast(0)
    val physicalIndex=if(rtl) tabs.lastIndex-index else index
    val haptic=androidx.compose.ui.platform.LocalHapticFeedback.current
    val onSelect by rememberUpdatedState<(String)->Unit>({ next ->
        if(next!=selected) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
        select(next)
    })
    LaunchedEffect(motion,size,density,animate,physicalIndex) {
        if(size.width>0 && size.height>0) {
            motion.resize(size.width/density,size.height/density,physicalIndex,animate)
            motion.select(physicalIndex)
        }
    }
    LaunchedEffect(motion,motion.active,quality,settings) {
        if(!motion.active) return@LaunchedEffect
        val interval=when(quality) { GlassQuality.ECO -> 32_000_000L; GlassQuality.BALANCED -> 16_000_000L; else -> 0L }
        var last=0L
        while(isActive && motion.active) {
            withFrameNanos { now ->
                if(last==0L) last=now
                else if(now-last>=interval) {
                    motion.step((now-last)/1_000_000_000f,settings)
                    last=now
                }
            }
        }
    }
    val shape=RoundedCornerShape(GLASS_CORNER_RADIUS_DP.dp)
    val rail=if(compact) Modifier.fillMaxWidth().heightIn(min=48.dp) else Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp).heightIn(min=64.dp)
    Box(rail
        .onSizeChanged { size=it }
        .onGloballyPositioned { backdropOffset=it.positionInRoot()-screenOrigin }.clip(shape)
        .background(Brush.verticalGradient(if(light)
            listOf(Color(0xFFE9EBEE),Color(0xFFD8DBE0))
            else listOf(Color(0xFF151619),Color(0xFF0D0E10))))
        .border(.6.dp,muted.copy(alpha=.24f),shape)
        .pointerInput(motion,density,settings,scrollable,rtl) {
            if(scrollable) return@pointerInput
            val slop=viewConfiguration.touchSlop
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                val start=down.position
                motion.press(start.x/density,start.y/density,settings)
                var dragging=false
                var ended=false
                try {
                    while(true) {
                        val event=awaitPointerEvent(PointerEventPass.Initial)
                        val change=event.changes.firstOrNull { it.id==down.id } ?: break
                        if(!change.pressed) {
                            if(dragging) {
                                change.consume()
                                val destination=motion.indexAt(change.position.x/density)
                                motion.release(destination)
                                onSelect(tabs[if(rtl) tabs.lastIndex-destination else destination])
                            } else motion.cancel()
                            ended=true
                            break
                        }
                        val offset=change.position-start
                        if(compact && !dragging && abs(offset.y)>slop && abs(offset.y)>abs(offset.x)) break
                        if(offset.getDistance()>slop) dragging=true
                        if(dragging) {
                            motion.move(change.position.x/density,change.position.y/density,settings)
                            change.consume()
                        }
                    }
                } finally { if(!ended) motion.cancel() }
            }
        }) {
        if(surface.available) {
            Canvas(Modifier.matchParentSize().graphicsLayer {
                renderEffect=surface.effect(this.size,motion,settings,density,light,quality)
            }) {
                // Sample the screen behind the opaque panel in the same coordinate space.
                if(screenBackdrop==null) drawRect(Brush.linearGradient(if(light)
                    listOf(Color.White,Color(0xFFD8DBE0),Color.White)
                    else listOf(Color(0xFF292C32),Color(0xFF15161A),Color(0xFF0D0E10),Color(0xFF1D1F24))))
                else withTransform({ translate(-backdropOffset.x,-backdropOffset.y) }) { drawLayer(screenBackdrop) }
            }
        } else {
            Canvas(Modifier.matchParentSize()) { surface.drawFallback(this,motion,settings,density,light) }
        }
        Row(Modifier.fillMaxWidth().padding(if(compact) 0.dp else 4.dp)) {
            tabs.forEachIndexed { i,name ->
                val active=i==index
                Column(Modifier.weight(1f).heightIn(min=if(compact) 48.dp else 56.dp)
                    .selectable(selected=active,interactionSource=remember { MutableInteractionSource() },
                        indication=null,role=if(compact) Role.RadioButton else Role.Tab,onClick={ onSelect(name) })
                    .padding(horizontal=4.dp,vertical=5.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    if(!compact) FlowSymbol(name,if(active) textColor else muted,Modifier.size(22.dp))
                    Text(name,color=if(active) textColor else muted,fontSize=if(compact) 13.sp else 12.sp,
                        fontWeight=if(active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable fun FlowMark(ink: Color) {
    Canvas(Modifier.size(28.dp)) {
        val s=size.width
        for(i in 0..1) {
            val y=i*s*.19f
            val p=Path().apply {
                moveTo(s*.08f,s*.51f+y)
                cubicTo(s*.35f,s*.51f+y,s*.43f,s*.16f+y,s*.66f,s*.16f+y)
                cubicTo(s*.81f,s*.16f+y,s*.87f,s*.07f+y,s*.94f,s*.05f+y)
            }
            drawPath(p,ink,style=Stroke(2.dp.toPx(),cap=StrokeCap.Round))
        }
    }
}

@Composable fun VisibilityButton(hidden: Boolean, ink: Color, click: ()->Unit) {
    IconButton(onClick=click,modifier=Modifier.semantics { contentDescription=if(hidden) "Показать суммы" else "Скрыть суммы" }) {
        Canvas(Modifier.size(23.dp)) {
            val s=size.width
            val p=Path().apply {
                moveTo(s*.08f,s*.5f)
                cubicTo(s*.30f,s*.17f,s*.70f,s*.17f,s*.92f,s*.5f)
                cubicTo(s*.70f,s*.83f,s*.30f,s*.83f,s*.08f,s*.5f)
            }
            drawPath(p,ink,style=Stroke(1.6.dp.toPx(),cap=StrokeCap.Round))
            drawCircle(ink,s*.14f,Offset(s*.5f,s*.5f),style=Stroke(1.5.dp.toPx()))
            if(hidden) drawLine(ink,Offset(s*.17f,s*.86f),Offset(s*.84f,s*.14f),1.6.dp.toPx(),cap=StrokeCap.Round)
        }
    }
}
