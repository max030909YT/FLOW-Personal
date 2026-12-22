package personal.flow

import android.graphics.RuntimeShader
import android.graphics.RenderEffect
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable internal fun PeriodPicker(d:FlowData,period:String,set:(String)->Unit) {
    val periods=listOf("День","Неделя","Месяц","Год")
    val index=periods.indexOf(period).coerceAtLeast(0)
    val x by animateFloatAsState(index.toFloat(),spring(.84f,390f),label="Period lens")
    val shape=RoundedCornerShape(50)
    val layoutDirection=androidx.compose.ui.platform.LocalLayoutDirection.current
    val scale=LocalDensity.current.fontScale
    val lens=remember { runCatching { RuntimeShader(chartLens) }.getOrNull() }
    val rail=if(d.light) Color(0xFFD8DBE1) else Color(0xFF0D0E11)
    val colors=if(d.light) listOf(Color.White,Color(0xFFE7EAF0),Color.White)
        else listOf(Color(0xFF51555F),Color(0xFF292C33),Color(0xFF41444D))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width=maxOf(maxWidth/4,68.dp*scale)
        val scroll=rememberScrollState()
        val step=with(LocalDensity.current){width.toPx()}
        LaunchedEffect(index,step) { scroll.animateScrollTo(((index-1)*step).toInt().coerceAtLeast(0)) }
        Box(Modifier.fillMaxWidth().clip(shape).background(rail)
            .border(.5.dp,muted.copy(alpha=.14f),shape).horizontalScroll(scroll)) {
            Box(Modifier.width(width*4)) {
                Box(Modifier.matchParentSize().wrapContentWidth(Alignment.Start).width(width)
                    .graphicsLayer {
                        translationX=size.width*x*(if(layoutDirection==LayoutDirection.Rtl) -1 else 1)
                        scaleX=1f+.055f*kotlin.math.abs(kotlin.math.sin(x*3.141593f))
                    }.padding(3.dp).clip(shape).border(.6.dp,textColor.copy(alpha=.22f),shape)
                    .graphicsLayer {
                        if(lens!=null && d.glass.quality!=GlassQuality.ECO && size.width>0 && size.height>0) {
                            lens.setFloatUniform("extent",size.width,size.height)
                            lens.setFloatUniform("dp",density)
                            lens.setFloatUniform("radius",100f)
                            lens.setFloatUniform("phase",x*.34f)
                            lens.setFloatUniform("bright",if(d.light) 1f else 0f)
                            renderEffect=RenderEffect.createRuntimeShaderEffect(lens,"backing").asComposeRenderEffect()
                        }
                    }.background(Brush.linearGradient(colors)))
                Row(Modifier.selectableGroup()) {
                    periods.forEach { p ->
                        Box(Modifier.width(width).heightIn(min=48.dp)
                            .selectable(period==p,remember { MutableInteractionSource() },null,role=Role.RadioButton){set(p)}
                            .padding(vertical=9.dp),contentAlignment=Alignment.Center) {
                            Text(p,color=if(period==p) textColor else muted,fontSize=13.sp,
                                fontWeight=if(period==p) FontWeight.SemiBold else FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
