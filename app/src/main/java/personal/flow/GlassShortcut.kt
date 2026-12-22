package personal.flow

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import kotlin.math.*

@Composable internal fun GlassShortcut(name:String,d:FlowData,modifier:Modifier,open:()->Unit) {
    val animate=motionEnabled()
    val quality=effectiveQuality(d.glass)
    val motion=remember { GlassMotion(8,8,1).apply { resize(52f,52f,0,false) } }
    val surface=remember { GlassSurface(8,8) }
    var held by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf(Offset.Zero) }
    val pull by animateOffsetAsState(target,if(animate) spring(.74f,540f) else snap(),label="Shortcut pull")
    val press by animateFloatAsState(if(held) 1f else 0f,if(animate) spring(.83f,620f) else snap(),label="Shortcut press")
    val base=if(d.light) Color(0xFFE0E2E6) else Color(0xFF17191D)
    val backing=remember(d.light) { Brush.linearGradient(if(d.light)
        listOf(Color.White,Color(0xFFD8DBE0)) else listOf(Color(0xFF35383E),Color(0xFF101114),Color(0xFF292B30))) }
    Column(modifier.pointerInput(animate) {
        awaitEachGesture {
            val down=awaitFirstDown(false,PointerEventPass.Initial)
            held=true
            var dragging=false
            try {
                while(true) {
                    val c=awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id==down.id } ?: break
                    if(!c.pressed) { if(dragging) c.consume(); break }
                    val delta=c.position-down.position
                    val length=delta.getDistance()
                    if(!dragging && length>viewConfiguration.touchSlop) {
                        if(abs(delta.y)>abs(delta.x)) break
                        dragging=true
                    }
                    if(dragging) c.consume()
                    if(animate) target=delta/(length+18.dp.toPx())
                }
            } finally { held=false; target=Offset.Zero }
        }
    }.clickable(remember { MutableInteractionSource() },null,role=Role.Button,onClick=open)
        .padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(52.dp).graphicsLayer {
            translationX=pull.x*5.dp.toPx()
            translationY=pull.y*4.dp.toPx()
        },contentAlignment=Alignment.Center) {
            Box(Modifier.matchParentSize().graphicsLayer {
                scaleX=1f+abs(pull.x)*.18f+press*.025f
                scaleY=1f+abs(pull.y)*.12f-abs(pull.x)*.04f
                shape=CircleShape
                clip=true
            }.background(base)) {
                if(surface.available) Canvas(Modifier.matchParentSize().graphicsLayer {
                    renderEffect=surface.effect(size,motion,d.glass,density,d.light,quality,press.coerceIn(0f,1f),pull)
                }) { drawRect(backing) }
                else Canvas(Modifier.matchParentSize()) { surface.drawFallback(this,motion,d.glass,density,d.light) }
            }
            FlowSymbol(name,textColor,Modifier.size(23.dp))
        }
        Text(name,fontSize=13.sp,lineHeight=17.sp,color=textColor)
    }
}
