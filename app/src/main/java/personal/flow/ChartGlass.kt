package personal.flow

import android.graphics.RuntimeShader
import android.graphics.RenderEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp

internal const val chartLens = """
uniform shader backing;
uniform float2 extent;
uniform float dp;
uniform float bright;
uniform float radius;
uniform float phase;
half4 main(float2 p) {
    float2 b=extent*0.5;
    float r=min(radius*dp,min(b.x,b.y));
    float2 q=abs(p-b)-b+float2(r);
    float2 v=max(q,float2(0.0));
    float d=max(0.0,r-length(v)-min(max(q.x,q.y),0.0))/dp;
    float2 n=sign(p-b)*v/max(length(v),0.001);
    float bend=1.0-smoothstep(0.0,9.0,d);
    float2 uv=p-n*dp*5.5*bend*bend;
    float2 dx=float2(dp*1.6,0.0);
    float3 base=backing.eval(uv).rgb*0.5;
    base+=(backing.eval(uv+dx).rgb+backing.eval(uv-dx).rgb+
           backing.eval(uv+dx.yx).rgb+backing.eval(uv-dx.yx).rgb)*0.125;
    float key=max(dot(n,normalize(float2(-0.55+phase,-0.835))),0.0);
    float shine=(0.12+0.38*key)*exp(-d*d*1.7)+0.07*key*bend;
    float3 tint=mix(float3(0.08,0.085,0.10),float3(1.0),bright);
    float3 glass=mix(base,tint,0.36);
    return half4(mix(glass,float3(1.0),shine),1.0);
}
"""

@Composable internal fun ChartGlass(d:FlowData, content:@Composable ColumnScope.()->Unit) {
    val shape=RoundedCornerShape(28.dp)
    val lens=remember { runCatching { RuntimeShader(chartLens) }.getOrNull() }
    val backing=remember(d.light) {
        Brush.linearGradient(if(d.light) listOf(Color.White,Color(0xFFE6E9EF),Color.White)
            else listOf(Color(0xFF292C32),Color(0xFF15161A),Color(0xFF0D0E10),Color(0xFF1D1F24)))
    }
    Box(Modifier.fillMaxWidth().clip(shape).background(cardColor)
        .border(.6.dp,textColor.copy(alpha=.15f),shape)) {
        val filter=if(lens==null || d.glass.quality==GlassQuality.ECO) Modifier else Modifier.graphicsLayer {
            if(size.width>0 && size.height>0) {
                lens.setFloatUniform("extent",size.width,size.height)
                lens.setFloatUniform("dp",density)
                lens.setFloatUniform("radius",28f)
                lens.setFloatUniform("phase",0f)
                lens.setFloatUniform("bright",if(d.light) 1f else 0f)
                renderEffect=RenderEffect.createRuntimeShaderEffect(lens,"backing").asComposeRenderEffect()
            }
        }
        Box(Modifier.matchParentSize().then(filter).background(backing))
        Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
    }
}
