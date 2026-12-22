package personal.flow

import androidx.compose.runtime.*
import kotlin.math.*

internal class GlassMotion(cols: Int, rows: Int, private val count:Int=3) {
    val field=GlassHeightField(cols,rows)
    var revision by mutableIntStateOf(0)
        private set
    var x by mutableFloatStateOf(0f); private set
    var y by mutableFloatStateOf(0f); private set
    var vx by mutableFloatStateOf(0f); private set
    var vy by mutableFloatStateOf(0f); private set
    var flowX by mutableFloatStateOf(0f); private set
    var flowY by mutableFloatStateOf(0f); private set
    var strain by mutableFloatStateOf(0f); private set
    var pressure by mutableFloatStateOf(0f); private set
    var touchX by mutableFloatStateOf(0f); private set
    var touchY by mutableFloatStateOf(0f); private set
    var impact by mutableFloatStateOf(0f); private set
    var impactX by mutableFloatStateOf(0f); private set
    var impactY by mutableFloatStateOf(0f); private set
    var active by mutableStateOf(false); private set
    var width=0f; private set
    var height=0f; private set
    var rx=0f; private set
    var ry=0f; private set
    private var targetX=0f
    private var targetY=0f
    private var followX=0f
    private var followY=0f
    private var pressureTarget=0f
    private var pressureVelocity=0f
    private var strainVelocity=0f
    private var selected=0
    private var well=0
    private var pressed=false
    private var enabled=true

    private fun resetFlow() {
        flowX=0f; flowY=0f; strain=0f; strainVelocity=0f
    }

    fun resize(w: Float, h: Float, index: Int, animate: Boolean) {
        if(w<=0 || h<=0) return
        val changed=width!=w || height!=h
        width=w; height=h; enabled=animate
        rx=min(if(count==3) 51f else w/count*.49f,w/count*.47f); ry=if(count==1) rx else min(h*.485f,rx/1.62f)
        selected=index.coerceIn(0,count-1)
        if(changed || !enabled) {
            targetX=wellX(selected); targetY=h/2
            followX=targetX; followY=targetY
            x=targetX; y=targetY; vx=0f; vy=0f; well=selected
            pressure=0f; pressureTarget=0f; pressureVelocity=0f
            resetFlow()
            impact=0f; pressed=false; field.clear(); revision++; active=false
        } else select(selected)
    }
    fun wellX(index: Int) = width*(index.coerceIn(0,count-1)+.5f)/count
    fun indexAt(px: Float) = if(width<=0) selected else (px*count/width).toInt().coerceIn(0,count-1)
    private fun boundX(v: Float) = v.coerceIn(rx.coerceAtMost(width/2),max(rx.coerceAtMost(width/2),width-rx))
    private fun boundY(v: Float) = v.coerceIn(ry.coerceAtMost(height/2),max(ry.coerceAtMost(height/2),height-ry))
    fun select(index: Int) {
        selected=index.coerceIn(0,count-1)
        if(width<=0 || pressed) return
        targetX=wellX(selected); targetY=height/2
        if(!enabled) { followX=targetX; followY=targetY; x=targetX; y=targetY; vx=0f; vy=0f; resetFlow() }
        else active=true
    }
    fun press(px: Float, py: Float, settings: GlassSettings) {
        if(width<=0) return
        pressed=true; touchX=px; touchY=py
        targetX=boundX(px); targetY=boundY(py); pressureTarget=settings[GlassParameter.PRESSURE]
        field.impulse(px,py,width,height,-pressureTarget*.35f); revision++
        if(!enabled) { x=targetX; y=targetY; vx=0f; vy=0f; pressure=pressureTarget; resetFlow() }
        else active=true
    }
    fun move(px: Float, py: Float, settings: GlassSettings) {
        if(!pressed) return
        touchX=px; touchY=py; targetX=boundX(px); targetY=boundY(py)
        if(!enabled) { followX=targetX; followY=targetY; x=targetX; y=targetY; vx=0f; vy=0f; resetFlow() } else active=true
    }
    fun release(index: Int) {
        pressed=false; pressureTarget=0f; selected=index.coerceIn(0,count-1)
        targetX=wellX(selected); targetY=height/2
        if(!enabled) {
            followX=targetX; followY=targetY; x=targetX; y=targetY; vx=0f; vy=0f; pressure=0f; pressureVelocity=0f
            resetFlow()
            field.clear(); revision++; active=false
        }
        else active=true
    }
    fun cancel() = release(selected)
    private fun collide(px: Float, py: Float, strength: Float) {
        impactX=px; impactY=py; impact=max(impact,strength.coerceIn(.18f,1f))
        field.impulse(px,py,width,height,impact*.65f)
    }
    fun step(seconds: Float, s: GlassSettings) {
        if(!active || width<=0) return
        val dt=seconds.coerceIn(.001f,.034f)
        val steps=ceil(dt*120).toInt().coerceIn(1,5)
        val h=dt/steps
        repeat(steps) {
            val blend=1f-exp(-s[GlassParameter.SMOOTHING]*h)
            followX+=blend*(targetX-followX); followY+=blend*(targetY-followY)
            val sx=springStep(x,vx,followX,h,s); val sy=springStep(y,vy,followY,h,s)
            x=sx.first; vx=sx.second; y=sy.first; vy=sy.second
            // Lagged velocity steers the surface normal. A damped strain follows motion and relaxes on release.
            val flowBlend=1f-exp(-12f*h)
            flowX+=flowBlend*((vx/700f).coerceIn(-1f,1f)-flowX)
            flowY+=flowBlend*((vy/700f).coerceIn(-1f,1f)-flowY)
            val speed=hypot(vx,vy)
            val lag=hypot(targetX-x,targetY-y)
            val strainTarget=(speed/700f+lag/220f*.40f).coerceIn(0f,1f)
            val deformation=springStep(strain,strainVelocity,strainTarget,h,s)
            strain=deformation.first.coerceIn(0f,1.15f)
            strainVelocity=if(strain==deformation.first) deformation.second else 0f
            val sp=springStep(pressure,pressureVelocity,pressureTarget,h,s)
            pressure=sp.first.coerceIn(0f,1.5f)
            pressureVelocity=if(pressure!=sp.first) 0f else sp.second
            val bounce=s[GlassParameter.RESTITUTION]
            if(x<rx || x>width-rx) {
                x=boundX(x); val speed=abs(vx); vx=if(x<=rx) speed*bounce else -speed*bounce
                if(speed>20) collide(x,y,speed/650)
            }
            if(y<ry || y>height-ry) {
                y=boundY(y); val speed=abs(vy); vy=if(y<=ry) speed*bounce else -speed*bounce
                if(speed>20) collide(x,y,speed/650)
            }
            // Detect overlap with the elliptical stationary glass inlays.
            val nearest=indexAt(x)
            val wellRx=min(20f,width/count*.20f)
            val wellRy=min(12f,height*.20f)
            val dx=(x-wellX(nearest))/(rx+wellRx).coerceAtLeast(.01f)
            val dy=(y-height/2)/(ry+wellRy).coerceAtLeast(.01f)
            val contact=if(dx*dx+dy*dy<=1f) nearest else -1
            if(contact>=0 && contact!=well) {
                val speed=sqrt(vx*vx+vy*vy)
                if(speed>30) { collide(wellX(contact),height/2,speed/900); vx*=.90f }
            }
            well=contact
        }
        if(pressed) field.impulse(touchX,touchY,width,height,-s[GlassParameter.PRESSURE]*dt*4f)
        field.step(dt,width,height,s[GlassParameter.DIFFUSION],max(1.8f,s[GlassParameter.DECAY]),
            s[GlassParameter.WAVE_SPEED],s[GlassParameter.WAVE_DAMPING])
        impact*=exp(-4f*dt); revision++
        val settled=abs(followX-targetX)<.05f && abs(followY-targetY)<.05f &&
            abs(x-targetX)<.12f && abs(y-targetY)<.12f && abs(vx)<.8f && abs(vy)<.8f &&
            abs(pressure)<.01f && abs(pressureVelocity)<.05f
        val surfaceSettled=abs(flowX)<.008f && abs(flowY)<.008f && strain<.008f && abs(strainVelocity)<.04f
        if(!pressed && settled && surfaceSettled && impact<.012f && field.energy<.012f) {
            followX=targetX; followY=targetY; x=targetX; y=targetY; vx=0f; vy=0f; pressure=0f; pressureVelocity=0f
            impact=0f; field.clear(); revision++; active=false
            resetFlow()
        }
    }
}
