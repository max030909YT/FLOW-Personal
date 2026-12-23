package personal.flow

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.IconButton
import kotlin.math.min

// Rounded lens, Snell refraction, Schlick Fresnel reflectance and a directional highlight.
private const val LENS = """
uniform shader content;
uniform float2 resolution;
uniform float radius;
uniform float thickness;
uniform float lightX;
uniform float lightMode;
uniform float veil;
half4 main(float2 p) {
    float2 h = max(resolution * 0.5, float2(1.0));
    float r = min(radius, min(h.x, h.y));
    float2 v = p - h;
    float2 q = abs(v) - (h - float2(r));
    float2 outside = max(q, float2(0.0));
    float outsideLength = length(outside);
    float distance = outsideLength + min(max(q.x, q.y), 0.0) - r;
    float2 direction;
    if (outsideLength > 0.001) {
        direction = sign(v) * outside / outsideLength;
    } else {
        direction = q.x > q.y ? float2(v.x < 0.0 ? -1.0 : 1.0, 0.0)
                              : float2(0.0, v.y < 0.0 ? -1.0 : 1.0);
    }
    float depth = max(-distance, 0.0);
    float rim = exp(-depth / max(thickness * 0.65, 1.0));
    float slope = rim * 1.35;
    float3 N = normalize(float3(direction * slope, 1.0));
    float eta = 1.0 / 1.46;
    float cosI = N.z;
    float k = max(1.0 - eta * eta * (1.0 - cosI * cosI), 0.0);
    float3 T = eta * float3(0.0, 0.0, -1.0) + (eta * cosI - sqrt(k)) * N;
    float2 samplePoint = p + T.xy / max(-T.z, 0.1) * thickness * rim;
    samplePoint = clamp(samplePoint, float2(0.5), max(resolution - float2(0.5), float2(0.5)));
    half4 base = content.eval(samplePoint);
    float fresnel = 0.04 + 0.96 * pow(1.0 - cosI, 5.0);
    float3 L = normalize(float3(lightX, -0.85, 1.1));
    float spec = pow(max(dot(N, L), 0.0), 24.0) * rim;
    float border = 1.0 - smoothstep(0.0, 1.7, depth);
    half3 tint = mix(half3(0.13, 0.14, 0.15), half3(0.85, 0.86, 0.87), lightMode);
    half3 rgb = mix(base.rgb, tint, half(veil));
    rgb = mix(rgb, half3(1.0), half(clamp(fresnel * 0.28 + spec * 0.34 + border * 0.12, 0.0, 0.65)));
    return half4(rgb, 1.0);
}
"""

@Composable private fun Modifier.lens(radiusDp: Float, light: Boolean, lightPosition: Float = -0.6f, frosted: Boolean = false): Modifier {
    val shader = remember { runCatching { RuntimeShader(LENS) }.getOrNull() }
    return this.graphicsLayer {
        if (shader != null && size.width > 1f && size.height > 1f) {
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("radius", radiusDp.dp.toPx())
            shader.setFloatUniform("thickness", 15.dp.toPx())
            shader.setFloatUniform("lightX", lightPosition)
            shader.setFloatUniform("lightMode", if(light) 1f else 0f)
            shader.setFloatUniform("veil", if(frosted) .42f else .28f)
            val lens = RenderEffect.createRuntimeShaderEffect(shader, "content")
            val effect = if(frosted) RenderEffect.createChainEffect(lens,
                RenderEffect.createBlurEffect(8.dp.toPx(),8.dp.toPx(),Shader.TileMode.CLAMP)) else lens
            renderEffect = effect.asComposeRenderEffect()
        }
    }
}

@Composable fun GlassHero(light: Boolean, content: @Composable ColumnScope.()->Unit) {
    val shape = RoundedCornerShape(32.dp)
    Box(Modifier.fillMaxWidth().clip(shape).border(1.dp,Color.White.copy(alpha=if(light) .35f else .17f),shape)) {
        Canvas(Modifier.matchParentSize().lens(32f,light)) {
            val w=size.width
            val h=size.height
            val base=if(light) listOf(Color(0xFFE9EAEC),Color(0xFFD8DADD),Color(0xFFF3F3F4))
                else listOf(Color(0xFF35373B),Color(0xFF25272A),Color(0xFF1E2023))
            drawRect(Brush.linearGradient(base,Offset(0f,0f),Offset(w,h)))
            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha=.095f),Color.Transparent),
                Offset(w*.88f,-h*.25f),w*.85f))
        }
        Column(Modifier.fillMaxWidth().padding(22.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}

@Composable fun GlassNavigation(backdrop: GraphicsLayer, origin: Offset, selected: String, light: Boolean, select: (String)->Unit) {
    val tabs=listOf("Финансы","Накопления","Профиль")
    val lightX by animateFloatAsState(-.8f+tabs.indexOf(selected).coerceAtLeast(0)*.8f,
        animationSpec=tween(300),label="Glass light")
    var position by remember { mutableStateOf(Offset.Zero) }
    val shape=RoundedCornerShape(32.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp).height(70.dp)
        .onGloballyPositioned { position=it.positionInRoot() }.clip(shape)
        .border(1.dp,Color.White.copy(alpha=if(light) .4f else .22f),shape)) {
        // The recorded application layer is sampled below the navigation. Labels remain sharp.
        Box(Modifier.matchParentSize().lens(32f,light,lightX,frosted=true).drawWithContent {
            translate(origin.x-position.x,origin.y-position.y) { drawLayer(backdrop) }
        })
        Row(Modifier.fillMaxSize().padding(5.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
            tabs.forEachIndexed { index,name ->
                val active=selected==name
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(26.dp))
                    .background(Color.White.copy(alpha=if(active && !light) .14f else if(active) .6f else 0f))
                    .clickable { select(name) },horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.Center) {
                    val ink=if(light) Color(0xFF202124) else Color.White
                    TabGlyph(index,ink.copy(alpha=if(active) 1f else .58f))
                    Text(name,color=ink.copy(alpha=if(active) 1f else .65f),fontSize=11.sp,
                        fontWeight=if(active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable private fun TabGlyph(index: Int, ink: Color) {
    Canvas(Modifier.size(24.dp)) {
        val s=min(size.width,size.height)
        val stroke=1.65.dp.toPx()
        when(index) {
            0 -> {
                val p=Path().apply {
                    moveTo(s*.15f,s*.70f); lineTo(s*.40f,s*.44f)
                    lineTo(s*.56f,s*.58f); lineTo(s*.86f,s*.24f)
                }
                drawPath(p,ink,style=Stroke(stroke,cap=StrokeCap.Round,join=StrokeJoin.Round))
            }
            1 -> {
                drawCircle(ink,s*.34f,Offset(s*.5f,s*.5f),style=Stroke(stroke)
                )
                drawCircle(ink,s*.13f,Offset(s*.5f,s*.5f),style=Stroke(stroke))
            }
            else -> {
                drawCircle(ink,s*.15f,Offset(s*.5f,s*.32f),style=Stroke(stroke))
                val p=Path().apply {
                    moveTo(s*.19f,s*.82f)
                    cubicTo(s*.23f,s*.57f,s*.77f,s*.57f,s*.81f,s*.82f)
                }
                drawPath(p,ink,style=Stroke(stroke,cap=StrokeCap.Round))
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
