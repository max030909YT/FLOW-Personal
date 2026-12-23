package personal.flow

import org.json.JSONObject
import kotlin.math.*

enum class GlassQuality { AUTO, ECO, BALANCED, HIGH }

// Optical distances and motion positions use dp. Time is measured in seconds.
enum class GlassParameter(val label: String, val group: String, val min: Float, val max: Float,
                          val default: Float, val unit: String = "") {
    ALPHA("Плотность стекла", "Оптика", .35f, 1f, .86f),
    SIGMA("Радиус размытия σ", "Оптика", 0f, 5f, 1.8f, "dp"),
    REFRACTION("Смещение преломления", "Оптика", 0f, 12f, 4f, "dp"),
    N1("Показатель среды", "Оптика", 1f, 2f, 1f),
    N2("Показатель стекла", "Оптика", 1f, 2.2f, 1.46f),
    THICKNESS("Толщина линзы", "Оптика", 1f, 18f, 8f, "dp"),
    FRESNEL("Отражение F₀", "Оптика", 0f, .25f, .04f),
    SPECULAR("Сила блика", "Оптика", 0f, 1f, .48f),
    SHININESS("Резкость блика", "Оптика", 4f, 64f, 22f),
    MASS("Масса", "Движение", .5f, 3f, 1f),
    SPRING("Жёсткость пружины", "Движение", 60f, 420f, 190f),
    DAMPING("Относительное затухание ζ", "Движение", .35f, 1.6f, .8f),
    DECAY("Экспоненциальное затухание", "Движение", 0f, 5f, 1.1f, "1/с"),
    DIFFUSION("Коэффициент диффузии", "Движение", 40f, 800f, 220f, "dp²/с"),
    PRESSURE("Глубина нажатия", "Движение", 0f, 1.5f, .85f),
    STRETCH("Растяжение от скорости", "Движение", 0f, 1f, .65f),
    RESTITUTION("Упругость столкновения", "Движение", 0f, .9f, .5f)
}

data class GlassSettings(val quality: GlassQuality = GlassQuality.AUTO,
                         val values: Map<GlassParameter, Float> = emptyMap()) {
    operator fun get(p: GlassParameter) = (values[p] ?: p.default).coerceIn(p.min,p.max)
    fun with(p: GlassParameter, value: Float) = copy(values=values+(p to value.coerceIn(p.min,p.max)))
    fun json() = JSONObject().apply {
        put("quality",quality.name)
        GlassParameter.entries.forEach { put(it.name,this@GlassSettings[it].toDouble()) }
    }
    companion object {
        fun read(j: JSONObject?, legacySimple: Boolean): GlassSettings {
            if(j==null) return GlassSettings(quality=if(legacySimple) GlassQuality.ECO else GlassQuality.AUTO)
            val quality=GlassQuality.entries.find { it.name==j.optString("quality") } ?: GlassQuality.AUTO
            val values=GlassParameter.entries.associateWith { p ->
                val v=j.optDouble(p.name,p.default.toDouble()).toFloat()
                if(v.isFinite()) v.coerceIn(p.min,p.max) else p.default
            }
            return GlassSettings(quality,values)
        }
    }
}

// Semi-implicit Euler integration of m a = -k(x-target) - c v.
internal fun springStep(position: Float, velocity: Float, target: Float, dt: Float, s: GlassSettings): Pair<Float,Float> {
    val m=s[GlassParameter.MASS]
    val k=s[GlassParameter.SPRING]
    val c=2f*s[GlassParameter.DAMPING]*sqrt(k*m)
    val a=(-k*(position-target)-c*velocity)/m
    val v=((velocity+a*dt)*exp(-s[GlassParameter.DECAY]*dt)).coerceIn(-2600f,2600f)
    return (position+v*dt) to v
}

// Finite differences for ∂h/∂t = D∇²h, with a decaying height and local sources.
internal class GlassHeightField(val cols: Int, val rows: Int) {
    private var current=FloatArray(cols*rows)
    private var next=FloatArray(cols*rows)
    val samples get() = current
    var energy=0f
        private set
    fun impulse(x: Float, y: Float, width: Float, height: Float, strength: Float) {
        if(width<=0 || height<=0) return
        for(j in 0 until rows) for(i in 0 until cols) {
            val dx=((i+.5f)*width/cols-x)/13f
            val dy=((j+.5f)*height/rows-y)/11f
            val index=j*cols+i
            current[index]=(current[index]+strength*exp(-.5f*(dx*dx+dy*dy))).coerceIn(-1f,1f)
        }
        energy=max(energy,abs(strength))
    }
    fun step(dt: Float, width: Float, height: Float, diffusion: Float, decay: Float) {
        if(width<=0 || height<=0 || dt<=0) return
        val dx=width/cols; val dy=height/rows
        val rx=diffusion/(dx*dx); val ry=diffusion/(dy*dy)
        val steps=ceil(dt*(rx+ry)/.45f).toInt().coerceIn(1,64)
        val h=dt/steps
        repeat(steps) {
            var peak=0f
            for(j in 0 until rows) for(i in 0 until cols) {
                val n=j*cols+i; val v=current[n]
                val left=current[j*cols+(i-1).coerceAtLeast(0)]
                val right=current[j*cols+(i+1).coerceAtMost(cols-1)]
                val up=current[(j-1).coerceAtLeast(0)*cols+i]
                val down=current[(j+1).coerceAtMost(rows-1)*cols+i]
                next[n]=((v+h*(rx*(left+right-2*v)+ry*(up+down-2*v)))*exp(-decay*h)).coerceIn(-1f,1f)
                peak=max(peak,abs(next[n]))
            }
            val old=current; current=next; next=old; energy=peak
        }
    }
    fun clear() { current.fill(0f); next.fill(0f); energy=0f }
}
