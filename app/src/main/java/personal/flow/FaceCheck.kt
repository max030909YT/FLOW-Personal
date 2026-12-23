package personal.flow

import kotlin.math.*

internal data class FaceSample(val turn:Float,val vector:FloatArray)

internal fun similarity(a:FloatArray,b:FloatArray):Double {
    if(a.size!=128 || b.size!=128) return -1.0
    var dot=0.0; var x=0.0; var y=0.0
    for(i in a.indices) {
        dot+=a[i]*b[i]; x+=a[i]*a[i]; y+=b[i]*b[i]
    }
    return if(x*y>0) dot/sqrt(x*y) else -1.0
}

internal class FaceCheck(private val reference:FloatArray?,val first:Int) {
    private val poses=intArrayOf(0,first,0,-first,0)
    var step=0
        private set
    private var streak=0
    var template:FloatArray?=null
        private set
    val direction get()=poses[step]
    fun reset() { step=0; streak=0; template=null }
    fun accept(s:FaceSample):Boolean {
        val anchor=template
        if((reference!=null && !(similarity(reference,s.vector)>=.56)) ||
            (anchor!=null && !(similarity(anchor,s.vector)>=.53))) {
            reset()
            return false
        }
        val ok=if(direction==0) abs(s.turn)<.105f else s.turn*direction>.17f
        if(!ok) { streak=0; return false }
        if(++streak<2) return false
        if(step==0) template=s.vector.copyOf()
        streak=0
        step++
        return step==poses.size
    }
}
