package personal.flow

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlin.math.*

// All coordinates in this shader are pixels. The backing panel is always opaque.
private const val GLASS_SURFACE = """
uniform float2 resolution;
uniform float density;
uniform float2 center;
uniform float2 radii;
uniform float2 velocity;
uniform float2 impactPoint;
uniform float impact;
uniform float lightMode;
uniform float alphaGlass;
uniform float sigma;
uniform float refraction;
uniform float n1;
uniform float n2;
uniform float thickness;
uniform float f0;
uniform float specular;
uniform float shininess;
uniform float kernel;
uniform float2 gridSize;
uniform shader heightField;

float3 scene(float2 p) {
    float2 uv=clamp(p/resolution, float2(0.0), float2(1.0));
    float3 dark=mix(float3(0.080,0.083,0.090),float3(0.048,0.050,0.056),uv.y);
    float3 pale=mix(float3(0.91,0.92,0.93),float3(0.84,0.85,0.87),uv.y);
    float3 base=mix(dark,pale,lightMode);
    // Three stationary inlays form the opaque glass wells.
    float2 wellR=float2(min(20.0*density,resolution.x/3.0*0.20),
                        min(12.0*density,resolution.y*0.20));
    for(int i=0;i<3;i++) {
        float2 w=float2(resolution.x*(float(i)+0.5)/3.0,resolution.y*0.5);
        float2 q=(p-w)/max(wellR,float2(1.0));
        float rr=dot(q,q);
        float edgeDistance=(rr-1.0)*5.0;
        float rim=exp(-edgeDistance*edgeDistance);
        float inset=exp(-rr*2.0)*0.013+rim*0.012;
        base+=float3(mix(inset,-inset,lightMode));
    }
    float2 halfSize=resolution*0.5;
    float r=min(32.0*density, min(halfSize.x,halfSize.y));
    float2 q=abs(p-halfSize)-(halfSize-float2(r));
    float edge=length(max(q,float2(0.0)))+min(max(q.x,q.y),0.0)-r;
    base+=float3(0.035)*(1.0-smoothstep(0.0,1.4*density,max(-edge,0.0)));
    float ring=length(p-impactPoint)/density;
    float waveDistance=(ring-(5.0+(1.0-impact)*30.0))/3.5;
    float wave=exp(-waveDistance*waveDistance)*impact;
    return clamp(base+float3(wave*0.10),float3(0.0),float3(1.0));
}
float3 gaussianScene(float2 p) {
    if(sigma<0.05) return scene(p);
    float3 sum=float3(0.0);
    float weights=0.0;
    // Discrete, normalized Gaussian convolution. Quality selects a 3x3 or 5x5 kernel.
    for(int y=-2;y<=2;y++) for(int x=-2;x<=2;x++) {
        if(abs(float(x))<=kernel && abs(float(y))<=kernel) {
            float2 d=float2(float(x),float(y))*sigma*0.75;
            float w=exp(-dot(d,d)/(2.0*sigma*sigma))/(6.2831853*sigma*sigma);
            sum+=scene(p+d)*w; weights+=w;
        }
    }
    return sum/max(weights,0.00001);
}
float fieldAt(float2 p) {
    float2 g=clamp(p/resolution*gridSize-float2(0.5),float2(0.5),gridSize-float2(0.5));
    return heightField.eval(g).r*2.0-1.0;
}
half4 main(float2 p) {
    float3 background=scene(p);
    float2 q=(p-center)/max(radii,float2(1.0));
    // A small directional asymmetry gives a moving drop a trailing edge.
    q.x/=1.0+0.12*velocity.x*clamp(q.x,-1.0,1.0);
    float heading=clamp(velocity.x*8.0,-1.0,1.0);
    q.y/=clamp(1.0+0.26*q.x*heading,0.70,1.30);
    float localHeight=fieldAt(p);
    float rr=dot(q,q)+max(-localHeight,0.0)*0.10;
    float coverage=1.0-smoothstep(1.0-1.6*density/max(radii.y,1.0),
                                  1.0+1.6*density/max(radii.y,1.0),rr);
    if(coverage<=0.0) return half4(background,1.0);
    float z=max(sqrt(max(1.0-rr,0.025))+0.35*localHeight,0.08);
    float2 delta=float2(resolution.x/gridSize.x,resolution.y/gridSize.y);
    float2 grad=float2(fieldAt(p+float2(delta.x,0.0))-fieldAt(p-float2(delta.x,0.0)),
                       fieldAt(p+float2(0.0,delta.y))-fieldAt(p-float2(0.0,delta.y)));
    float3 N=normalize(float3(q*0.83-grad*1.45,z));
    float cosI=clamp(N.z,0.0,1.0);
    float eta=n1/max(n2,0.01);
    // Snell refraction, including total internal reflection.
    float k=1.0-eta*eta*(1.0-cosI*cosI);
    float3 T= k<0.0 ? reflect(float3(0.0,0.0,-1.0),N) :
        eta*float3(0.0,0.0,-1.0)+(eta*cosI-sqrt(max(k,0.0)))*N;
    float2 uvPrime=p+refraction*N.xy+thickness*T.xy/max(abs(T.z),0.25);
    float3 through=gaussianScene(uvPrime);
    float fresnel=f0+(1.0-f0)*pow(1.0-cosI,5.0);
    float3 L=normalize(float3(-0.65,-0.85,1.15));
    float3 R=reflect(-L,N);
    float shine=specular*pow(max(dot(R,float3(0.0,0.0,1.0)),0.0),shininess);
    float3 glass=mix(through,mix(float3(0.15,0.16,0.18),float3(0.92),lightMode),0.22);
    glass=mix(glass,float3(1.0),clamp(fresnel*0.48+shine*0.90,0.0,0.82));
    // Alpha compositing is internal to the drop. The result remains opaque.
    float3 composed=alphaGlass*glass+(1.0-alphaGlass)*background;
    return half4(mix(background,composed,coverage),1.0);
}
"""

internal class GlassSurface(private val cols: Int, private val rows: Int) {
    private val shader=runCatching { RuntimeShader(GLASS_SURFACE) }
        .onFailure { android.util.Log.w("FlowGlass","Using the basic glass renderer",it) }.getOrNull()
    private val bitmap=Bitmap.createBitmap(cols,rows,Bitmap.Config.ARGB_8888)
    private val pixels=IntArray(cols*rows)
    private val buffer=BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP).apply {
        setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
    }
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader=this@GlassSurface.shader }
    private var revision=Int.MIN_VALUE
    init { shader?.setInputBuffer("heightField",buffer) }

    fun draw(scope: DrawScope, motion: GlassMotion, settings: GlassSettings, density: Float,
             light: Boolean, quality: GlassQuality) = with(scope) {
        val s=shader
        if(s==null) {
            drawRect(if(light) Color(0xFFE0E2E5) else Color(0xFF101114))
            if(motion.rx>0) {
                val rx=motion.rx*density; val ry=motion.ry*density
                drawOval(Brush.verticalGradient(listOf(Color(0xFF51545B),Color(0xFF24262A))),
                    Offset(motion.x*density-rx,motion.y*density-ry),Size(rx*2,ry*2))
            }
            return@with
        }
        if(size.width<=0 || size.height<=0) return@with
        if(revision!=motion.revision) {
            val field=motion.field.samples
            for(i in pixels.indices) {
                val v=((field[i]+1f)*127.5f).roundToInt().coerceIn(0,255)
                pixels[i]=android.graphics.Color.rgb(v,v,v)
            }
            bitmap.setPixels(pixels,0,cols,0,0,cols,rows)
            revision=motion.revision
        }
        val speed=sqrt(motion.vx*motion.vx+motion.vy*motion.vy)
        val stretch=(speed/850f).coerceIn(0f,1f)*settings[GlassParameter.STRETCH]
        val press=(motion.pressure*.13f).coerceIn(0f,.23f)
        val squash=(motion.impact*.14f).coerceIn(0f,.14f)
        val rx=motion.rx*(1+stretch*.35f+press*.35f+squash)*density
        val ry=motion.ry*(1-stretch*.19f-press-squash*.5f)*density
        fun param(p: GlassParameter)=settings[p]
        s.setFloatUniform("resolution",size.width,size.height)
        s.setFloatUniform("density",density)
        s.setFloatUniform("center",motion.x*density,motion.y*density)
        s.setFloatUniform("radii",rx.coerceAtLeast(1f),ry.coerceAtLeast(1f))
        s.setFloatUniform("velocity",(motion.vx/850f).coerceIn(-1f,1f)*stretch,
            (motion.vy/850f).coerceIn(-1f,1f)*stretch)
        s.setFloatUniform("impactPoint",motion.impactX*density,motion.impactY*density)
        s.setFloatUniform("impact",motion.impact)
        s.setFloatUniform("lightMode",if(light) 1f else 0f)
        s.setFloatUniform("alphaGlass",param(GlassParameter.ALPHA))
        s.setFloatUniform("sigma",param(GlassParameter.SIGMA)*density)
        s.setFloatUniform("refraction",param(GlassParameter.REFRACTION)*density)
        s.setFloatUniform("n1",param(GlassParameter.N1)); s.setFloatUniform("n2",param(GlassParameter.N2))
        s.setFloatUniform("thickness",param(GlassParameter.THICKNESS)*density)
        s.setFloatUniform("f0",param(GlassParameter.FRESNEL)); s.setFloatUniform("specular",param(GlassParameter.SPECULAR))
        s.setFloatUniform("shininess",param(GlassParameter.SHININESS))
        s.setFloatUniform("kernel",if(quality==GlassQuality.HIGH) 2f else 1f)
        s.setFloatUniform("gridSize",cols.toFloat(),rows.toFloat())
        drawIntoCanvas { it.nativeCanvas.drawRect(0f,0f,size.width,size.height,paint) }
    }
}
