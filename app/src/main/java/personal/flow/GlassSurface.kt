package personal.flow

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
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
uniform float film;
uniform float filmThickness;
uniform float aberration;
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
    return clamp(base,float3(0.0),float3(1.0));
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
    // A squarer superellipse keeps gently rounded corners while flattening the sides.
    q.x/=1.0+0.12*velocity.x*clamp(q.x,-1.0,1.0);
    float heading=clamp(velocity.x*8.0,-1.0,1.0);
    q.y/=clamp(1.0+0.26*q.x*heading,0.70,1.30);
    float localHeight=fieldAt(p);
    float exponent=3.6;
    float rr=pow(abs(q.x),exponent)+pow(abs(q.y),exponent);
    float edge=(1.0-pow(max(rr,0.000001),1.0/exponent))*min(radii.x,radii.y)+localHeight*1.5*density;
    float coverage=smoothstep(-1.0*density,1.0*density,edge);
    if(coverage<=0.0) return half4(background,1.0);
    float2 delta=float2(resolution.x/gridSize.x,resolution.y/gridSize.y);
    float2 grad=float2(fieldAt(p+float2(delta.x,0.0))-fieldAt(p-float2(delta.x,0.0)),
                       fieldAt(p+float2(0.0,delta.y))-fieldAt(p-float2(0.0,delta.y)));
    float capSlope=pow(max(1.0-rr,0.015),1.0/exponent-1.0);
    float depth=min(radii.x,radii.y)*0.78;
    float2 slope=sign(q)*pow(abs(q),float2(exponent-1.0))*depth/max(radii,float2(1.0))*capSlope;
    float3 N=normalize(float3(slope-grad*1.8,1.0));
    float cosI=clamp(N.z,0.0,1.0);
    float eta=n1/max(n2,0.01);
    // Snell refraction, including total internal reflection.
    float k=1.0-eta*eta*(1.0-cosI*cosI);
    float3 T= k<0.0 ? reflect(float3(0.0,0.0,-1.0),N) :
        eta*float3(0.0,0.0,-1.0)+(eta*cosI-sqrt(max(k,0.0)))*N;
    float edgeWeight=1.0-smoothstep(0.0,12.0*density,max(edge,0.0));
    float2 displacement=(refraction*N.xy+thickness*T.xy/max(abs(T.z),0.25))*(0.15+0.85*edgeWeight);
    float2 uvPrime=p+displacement;
    float3 through=gaussianScene(uvPrime);
    if(aberration>0.0 && edgeWeight>0.01) {
        float2 split=N.xy*aberration*edgeWeight;
        through.r=scene(uvPrime+split).r;
        through.b=scene(uvPrime-split).b;
    }
    float fresnel=f0+(1.0-f0)*pow(1.0-cosI,5.0);
    float3 L=normalize(float3(-0.65,-0.85,1.15));
    float3 V=float3(0.0,0.0,1.0);
    float3 H=normalize(L+V);
    float3 R=2.0*dot(N,L)*N-L;
    float nv=max(dot(N,V),0.001), nl=max(dot(N,L),0.001);
    float nh=max(dot(N,H),0.0);
    float a2=2.0/(shininess+2.0);
    float denom=nh*nh*(a2-1.0)+1.0;
    float D=a2/(3.14159265*denom*denom);
    float gv=2.0*nv/(nv+sqrt(a2+(1.0-a2)*nv*nv));
    float gl=2.0*nl/(nl+sqrt(a2+(1.0-a2)*nl*nl));
    float ggx=D*fresnel*gv*gl/(4.0*nv*nl)*nl;
    float shine=specular*(1.0-exp(-ggx*2.8));
    // A reflected softbox gives a continuous grazing highlight along the curved rim.
    float stripDistance=(R.y-0.60)/0.12;
    float strip=exp(-stripDistance*stripDistance)*max(R.z,0.0)*0.22*specular;
    // Sample a rectangular studio light in reflected-view space.
    float3 env=reflect(-V,N);
    float boxX=(env.x+0.42)/0.72, boxY=(env.y+0.60)/0.16;
    float softbox=exp(-boxX*boxX-boxY*boxY)*smoothstep(-0.4,0.15,env.z)*0.42*specular;
    float3 glass=mix(through,mix(float3(0.15,0.16,0.18),float3(0.92),lightMode),0.22);
    float rimDistance=(edge/density-1.6)/1.15;
    float rim=exp(-rimDistance*rimDistance);
    float innerDistance=(edge/density-4.3)/2.0;
    float innerBand=exp(-innerDistance*innerDistance);
    float filmT=filmThickness*(0.83+0.17*cos(edge/density*0.48)+0.23*q.x+0.10*q.y
                              +0.08*velocity.x*q.y);
    float cosFilm=sqrt(max(1.0-(n1/1.38)*(n1/1.38)*(1.0-cosI*cosI),0.0));
    float phase=12.5663706*1.38*filmT*cosFilm;
    float3 spectrum=0.5+0.5*cos(float3(phase/610.0,phase/540.0,phase/460.0));
    glass*=1.0-0.42*innerBand;
    glass=mix(glass,glass*0.60+float3(0.35),rim*0.35);
    glass=mix(glass,glass*0.60+spectrum*0.85,clamp(film*rim,0.0,0.9));
    float2 rimNormal=normalize(N.xy+float2(0.00001));
    float keyEdge=max(dot(rimNormal,normalize(float2(-0.65,-0.85))),0.0);
    float fillEdge=max(dot(rimNormal,normalize(float2(0.30,1.0))),0.0);
    float edgeLight=exp(-rimDistance*rimDistance*2.0)*(0.08+0.38*keyEdge+0.30*fillEdge)*specular;
    glass=mix(glass,float3(1.0),clamp(fresnel*0.55+shine+strip+softbox+edgeLight,0.0,0.88));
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
                val colors=if(light) listOf(Color(0xFFF1F2F4),Color(0xFFD4D7DC))
                    else listOf(Color(0xFF51545B),Color(0xFF24262A))
                drawRoundRect(Brush.verticalGradient(colors),
                    Offset(motion.x*density-rx,motion.y*density-ry),Size(rx*2,ry*2),
                    CornerRadius(14f*density))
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
        s.setFloatUniform("lightMode",if(light) 1f else 0f)
        s.setFloatUniform("alphaGlass",param(GlassParameter.ALPHA))
        s.setFloatUniform("sigma",param(GlassParameter.SIGMA)*density)
        s.setFloatUniform("refraction",param(GlassParameter.REFRACTION)*density)
        s.setFloatUniform("n1",param(GlassParameter.N1)); s.setFloatUniform("n2",param(GlassParameter.N2))
        s.setFloatUniform("thickness",param(GlassParameter.THICKNESS)*density)
        s.setFloatUniform("f0",param(GlassParameter.FRESNEL)); s.setFloatUniform("specular",param(GlassParameter.SPECULAR))
        s.setFloatUniform("shininess",param(GlassParameter.SHININESS))
        s.setFloatUniform("film",param(GlassParameter.FILM))
        s.setFloatUniform("filmThickness",param(GlassParameter.FILM_THICKNESS))
        s.setFloatUniform("aberration",if(quality==GlassQuality.ECO) 0f else param(GlassParameter.ABERRATION)*density)
        s.setFloatUniform("kernel",if(quality==GlassQuality.HIGH) 2f else 1f)
        s.setFloatUniform("gridSize",cols.toFloat(),rows.toFloat())
        drawIntoCanvas { it.nativeCanvas.drawRect(0f,0f,size.width,size.height,paint) }
    }
}
