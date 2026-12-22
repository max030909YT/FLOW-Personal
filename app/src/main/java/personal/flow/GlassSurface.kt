package personal.flow

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.*

internal const val GLASS_CORNER_RADIUS_DP = 32f

// Coordinates are pixels. The input is the screen recorded behind the opaque panel.
private const val GLASS_SURFACE = """
uniform float2 resolution;
uniform float density;
uniform float cornerRadius;
uniform float2 center;
uniform float2 radii;
uniform float2 velocity;
uniform float depth;
uniform float contactLight;
uniform float contactStrength;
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
uniform shader content;

float3 scene(float2 p) {
    return content.eval(clamp(p,float2(0.5),resolution-float2(0.5))).rgb;
}
float3 panelColor(float2 p) {
    float y=clamp(p.y/resolution.y,0.0,1.0);
    float3 dark=mix(float3(0.082,0.086,0.098),float3(0.051,0.055,0.063),y);
    float3 pale=mix(float3(0.914,0.922,0.933),float3(0.847,0.859,0.878),y);
    return mix(dark,pale,lightMode);
}
float rectDistance(float2 p,float2 b,float r) {
    float2 q=abs(p)-(b-float2(r));
    return length(max(q,float2(0.0)))+min(max(q.x,q.y),0.0)-r;
}
float2 rectNormal(float2 p,float2 b,float r) {
    float2 q=abs(p)-(b-float2(r));
    float2 outer=max(q,float2(0.0));
    float len=length(outer);
    if(len>0.0001) return sign(p)*outer/len;
    return q.x>q.y ? float2(sign(p.x),0.0) : float2(0.0,sign(p.y));
}
float studioStrip(float3 direction) {
    float a=(direction.y+0.42)/0.065;
    float b=(direction.x+0.15)/0.90;
    float c=(direction.y-0.48)/0.055;
    float d=(direction.x-0.20)/0.75;
    float primary=exp(-a*a-pow(abs(b),4.0))*0.30;
    float secondary=exp(-c*c-pow(abs(d),4.0))*0.12;
    return (primary+secondary)*smoothstep(0.0,0.35,direction.z);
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
    float2 q=(p-center)/max(radii,float2(1.0));
    // Apply the same corner radius as the panel to a rounded-rectangle distance field.
    q.x/=1.0+0.12*velocity.x*clamp(q.x,-1.0,1.0);
    q.y/=clamp(1.0+0.26*q.x*velocity.x,0.70,1.30);
    float localHeight=fieldAt(p);
    float2 v=q*radii;
    float r=min(cornerRadius,min(radii.x,radii.y));
    float lensDistance=rectDistance(v,radii,r)-localHeight*1.5*density;
    float2 panelHalf=resolution*0.5;
    float panelRadius=min(cornerRadius,min(panelHalf.x,panelHalf.y));
    float2 panelPoint=p-panelHalf;
    float panelDistance=rectDistance(panelPoint,panelHalf,panelRadius);
    float boundary=panelDistance+(0.20+0.65*contactStrength)*density;
    float blendWidth=(0.25+0.50*contactStrength)*density;
    float lensBlend=clamp(0.5+0.5*(lensDistance-boundary)/blendWidth,0.0,1.0);
    // Smooth intersection makes the lens meet the inside of the panel capsule.
    float distance=mix(boundary,lensDistance,lensBlend)+blendWidth*lensBlend*(1.0-lensBlend);
    float edge=-distance;
    float coverage=smoothstep(-0.65*density,0.65*density,edge);
    float2 outward=normalize(mix(rectNormal(panelPoint,panelHalf,panelRadius),
        rectNormal(v,radii,r),lensBlend)+float2(0.00001));
    // A narrow contact shadow gives the lens a visible footprint on the capsule.
    float shadow=contactStrength*0.11*(1.0-smoothstep(0.0,2.0,max(distance,0.0)/density))
        *clamp(0.65+0.35*outward.y,0.30,1.0)*(1.0-coverage);
    float3 shadowTint=mix(float3(0.01,0.012,0.016),float3(0.22,0.24,0.27),lightMode);
    if(coverage<=0.0) return half4(shadowTint*shadow,shadow);
    float2 delta=float2(resolution.x/gridSize.x,resolution.y/gridSize.y);
    float2 grad=float2(fieldAt(p+float2(delta.x,0.0))-fieldAt(p-float2(delta.x,0.0)),
                       fieldAt(p+float2(0.0,delta.y))-fieldAt(p-float2(0.0,delta.y)));
    float slope=pow(1.0-clamp(max(edge,0.0)/max(r*0.32,1.0),0.0,1.0),2.0)*2.5;
    // The displaced apex couples inertia, the dome, refraction and reflected light.
    float2 domeSlope=(v-velocity*radii*0.22)*(depth*0.42*min(radii.x,radii.y))/(radii*radii);
    float3 N=normalize(float3(outward*slope+domeSlope-grad*1.8,1.0));
    float cosI=clamp(N.z,0.0,1.0);
    float eta=n1/max(n2,0.01);
    // Snell refraction, including total internal reflection.
    float k=1.0-eta*eta*(1.0-cosI*cosI);
    float3 T= k<0.0 ? reflect(float3(0.0,0.0,-1.0),N) :
        eta*float3(0.0,0.0,-1.0)+(eta*cosI-sqrt(max(k,0.0)))*N;
    float edgeWeight=1.0-smoothstep(0.0,14.0*density,max(edge,0.0));
    float2 displacement=(refraction*N.xy+thickness*T.xy/max(abs(T.z),0.25))*(0.22+0.78*edgeWeight);
    float2 uvPrime=p+displacement;
    float3 background=panelColor(p);
    float transmission=edgeWeight*0.55+(1.0-edgeWeight)*depth*0.06;
    float3 through=background;
    if(transmission>0.001) through=mix(background,gaussianScene(uvPrime),transmission);
    if(aberration>0.0 && edgeWeight>0.01) {
        // The red and blue wavelengths diverge most at grazing angles.
        float2 split=N.xy*aberration*edgeWeight*(0.25+0.75*(1.0-cosI));
        float3 unshifted=scene(uvPrime);
        through.r+=clamp(scene(uvPrime+split).r-unshifted.r,-0.18,0.18)*transmission;
        through.b+=clamp(scene(uvPrime-split).b-unshifted.b,-0.18,0.18)*transmission;
    }
    float fresnel=f0+(1.0-f0)*pow(1.0-cosI,5.0);
    // A second curved interface supplies a restrained internal reflection.
    float3 backNormal=normalize(float3(-domeSlope*0.55-outward*slope*0.17,1.0));
    float exitCos=clamp(dot(-T,backNormal),0.0,1.0);
    float exitEta=n2/max(n1,0.01);
    float exitK=1.0-exitEta*exitEta*(1.0-exitCos*exitCos);
    float internalF=f0+(1.0-f0)*pow(1.0-exitCos,5.0);
    internalF=mix(internalF,1.0,1.0-smoothstep(-0.05,0.08,exitK));
    float bounceWeight=clamp(internalF*depth*0.32,0.0,0.24);
    if(bounceWeight>0.001) {
        float3 bounce=mix(background,scene(p-displacement*0.55),transmission);
        through=mix(through,bounce,bounceWeight);
    }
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
    shine+=0.04*specular*pow(max(dot(R,V),0.0),shininess);
    // Fixed studio lights move across the surface as the normal changes with flow.
    float3 env=reflect(-V,N);
    float strip=studioStrip(env)*specular*(0.25+0.75*depth);
    float internalStrip=studioStrip(reflect(T,backNormal))*internalF*depth*specular*0.35;
    // Soften the secondary contour while retaining the outer rim and moving glints.
    float interior=smoothstep(2.0,6.0,max(edge,0.0)/density);
    float motionLight=clamp(length(velocity),0.0,1.0);
    float stripGain=mix(1.0,0.14+0.38*motionLight,interior);
    strip*=stripGain;
    internalStrip*=stripGain;
    float3 glass=mix(through,mix(float3(0.15,0.16,0.18),float3(0.92),lightMode),0.10);
    float rimDistance=(edge/density-0.65)/0.42;
    float rim=exp(-rimDistance*rimDistance);
    float filmT=filmThickness*(0.83+0.17*cos(edge/density*0.48)+0.23*q.x+0.10*q.y
                              +0.08*velocity.x*q.y);
    float cosFilm=sqrt(max(1.0-(n1/1.38)*(n1/1.38)*(1.0-cosI*cosI),0.0));
    float phase=12.5663706*1.38*filmT*cosFilm;
    float3 spectrum=0.5+0.5*cos(float3(phase/610.0,phase/540.0,phase/460.0));
    glass=mix(glass,glass*0.60+spectrum*0.85,clamp(film*rim,0.0,0.9));
    float2 rimNormal=normalize(N.xy+float2(0.00001));
    float keyEdge=max(dot(rimNormal,normalize(float2(-0.65,-0.85))),0.0);
    float fillEdge=max(dot(rimNormal,normalize(float2(0.30,1.0))),0.0);
    float edgeLight=exp(-rimDistance*rimDistance*2.0)*(0.08+0.38*keyEdge+0.30*fillEdge)*specular;
    float contactShade=contactStrength*(1.0-smoothstep(0.0,1.5,max(edge,0.0)/density))
        *max(outward.y,0.0)*0.045;
    glass*=1.0-contactShade;
    glass=mix(glass,float3(1.0),clamp(fresnel*0.25+shine+strip+internalStrip+edgeLight,0.0,0.88));
    // Alpha compositing is internal to the drop. The result remains opaque.
    glass=mix(glass,float3(1.0),contactLight*(1.0-lightMode)*0.20);
    float3 composed=alphaGlass*glass+(1.0-alphaGlass)*background;
    return half4(composed*coverage+shadowTint*shadow,coverage+shadow);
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
    private var revision=Int.MIN_VALUE
    init { shader?.setInputBuffer("heightField",buffer) }
    val available get() = shader!=null

    private fun lensSize(motion: GlassMotion, settings: GlassSettings, density: Float): Size {
        val stretch=motion.strain.coerceIn(0f,1f)*settings[GlassParameter.STRETCH]
        val press=(motion.pressure*.11f).coerceIn(0f,.20f)
        val squash=(motion.impact*.12f).coerceIn(0f,.12f)
        val rx=motion.rx*(1f+.34f*stretch+.65f*press+squash)*density
        val ry=motion.ry*(1f-press)/(1f+.27f*stretch+.40f*squash)*density
        return Size(rx.coerceAtLeast(1f),ry.coerceAtLeast(1f))
    }

    fun effect(size: Size, motion: GlassMotion, settings: GlassSettings, density: Float,
               light: Boolean, quality: GlassQuality, touch:Float=0f, tilt:Offset=Offset.Zero): androidx.compose.ui.graphics.RenderEffect? {
        val s=shader ?: return null
        if(size.width<=0 || size.height<=0) return null
        if(revision!=motion.revision) {
            val field=motion.field.samples
            for(i in pixels.indices) {
                val v=((field[i]+1f)*127.5f).roundToInt().coerceIn(0,255)
                pixels[i]=android.graphics.Color.rgb(v,v,v)
            }
            bitmap.setPixels(pixels,0,cols,0,0,cols,rows)
            revision=motion.revision
        }
        val lens=lensSize(motion,settings,density)
        fun param(p: GlassParameter)=settings[p]
        s.setFloatUniform("resolution",size.width,size.height)
        s.setFloatUniform("density",density)
        s.setFloatUniform("cornerRadius",GLASS_CORNER_RADIUS_DP*density)
        s.setFloatUniform("center",motion.x*density,motion.y*density)
        s.setFloatUniform("radii",lens.width,lens.height)
        s.setFloatUniform("velocity",motion.flowX+tilt.x,motion.flowY+tilt.y)
        s.setFloatUniform("contactLight",touch)
        s.setFloatUniform("depth",settings[GlassParameter.DEPTH])
        s.setFloatUniform("contactStrength",settings[GlassParameter.CONTACT])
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
        return RenderEffect.createRuntimeShaderEffect(s,"content").asComposeRenderEffect()
    }

    fun drawFallback(scope: DrawScope, motion: GlassMotion, settings: GlassSettings, density: Float, light: Boolean, base: Color? = null) = with(scope) {
        if(motion.rx<=0) return@with
        val lens=lensSize(motion,settings,density)
        val rx=lens.width; val ry=lens.height
        val radius=min(GLASS_CORNER_RADIUS_DP*density,min(rx,ry))
        val origin=Offset(motion.x*density-rx,motion.y*density-ry)
        val extent=Size(rx*2,ry*2)
        if(base != null) drawRoundRect(base,origin,extent,CornerRadius(radius))
        else drawRoundRect(Color.Black.copy(alpha=.18f*settings[GlassParameter.CONTACT]),
            origin+Offset(0f,density),extent,CornerRadius(radius))
        drawRoundRect(if(light) Color(0x44FFFFFF) else Color(0x445C6068),
            origin,extent,CornerRadius(radius))
    }
}
