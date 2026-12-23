package personal.flow

import org.json.JSONObject
import kotlin.math.*

enum class GlassQuality { AUTO, ECO, BALANCED, HIGH }

// Optical distances and motion positions use dp. Time is measured in seconds.
enum class GlassParameter(val label: String, val group: String, val min: Float, val max: Float,
                          val default: Float, val unit: String = "") {
    ALPHA("Плотность стекла", "Оптика", .35f, 1f, .86f),
    SIGMA("Радиус размытия σ", "Оптика", 0f, 5f, .75f, "dp"),
    REFRACTION("Смещение преломления", "Оптика", 0f, 12f, 8f, "dp"),
    N1("Показатель среды", "Оптика", 1f, 2f, 1f),
    N2("Показатель стекла", "Оптика", 1f, 2.2f, 1.46f),
    THICKNESS("Толщина линзы", "Оптика", 1f, 18f, 12f, "dp"),
    DEPTH("Выпуклость и внутренние отражения", "Оптика", 0f, 1f, .65f),
    CONTACT("Контакт с панелью", "Оптика", 0f, 1f, .35f),
    FRESNEL("Отражение F₀", "Оптика", 0f, .25f, .04f),
    SPECULAR("Сила блика", "Оптика", 0f, 1f, .48f),
    SHININESS("Резкость блика", "Оптика", 4f, 64f, 22f),
    FILM("Интерференция", "Оптика", 0f, 1f, .045f),
    FILM_THICKNESS("Толщина плёнки", "Оптика", 100f, 800f, 360f, "нм"),
    ABERRATION("Хроматическое смещение", "Оптика", 0f, 2f, .18f, "dp"),
    MASS("Масса", "Движение", .5f, 3f, 1f),
    SPRING("Жёсткость пружины", "Движение", 60f, 420f, 190f),
    DAMPING("Относительное затухание ζ", "Движение", .35f, 1.6f, .8f),
    DECAY("Экспоненциальное затухание", "Движение", 0f, 5f, 1.1f, "1/с"),
    DIFFUSION("Коэффициент диффузии", "Движение", 40f, 800f, 220f, "dp²/с"),
    WAVE_SPEED("Скорость волны", "Движение", 30f, 350f, 120f, "dp/с"),
    WAVE_DAMPING("Затухание волны", "Движение", .5f, 12f, 4f, "1/с"),
    SMOOTHING("Сглаживание движения", "Движение", 8f, 80f, 42f, "1/с"),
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
        put("materialVersion",7)
        GlassParameter.entries.forEach { put(it.name,this@GlassSettings[it].toDouble()) }
    }
    companion object {
        fun read(j: JSONObject?, legacySimple: Boolean): GlassSettings {
            if(j==null) return GlassSettings(quality=if(legacySimple) GlassQuality.ECO else GlassQuality.AUTO)
            val quality=GlassQuality.entries.find { it.name==j.optString("quality") } ?: GlassQuality.AUTO
            val values=GlassParameter.entries.associateWith { p ->
                val v=j.optDouble(p.name,p.default.toDouble()).toFloat()
                if(v.isFinite()) v.coerceIn(p.min,p.max) else p.default
            }.toMutableMap()
            // Existing installations used a much stronger spectral rim.
            if(j.optInt("materialVersion",1)<2) {
                if(j.has(GlassParameter.FILM.name)) values[GlassParameter.FILM]=values.getValue(GlassParameter.FILM)*.20f
                if(j.has(GlassParameter.ABERRATION.name)) values[GlassParameter.ABERRATION]=values.getValue(GlassParameter.ABERRATION)*.25f
            }
            // Upgrade the old defaults while preserving explicitly adjusted values.
            if(j.optInt("materialVersion",1)<3) {
                if(values[GlassParameter.REFRACTION]==4f) values[GlassParameter.REFRACTION]=8f
                if(values[GlassParameter.THICKNESS]==8f) values[GlassParameter.THICKNESS]=12f
            }
            if(j.optInt("materialVersion",1)<4) {
                if(values[GlassParameter.FILM]==.12f) values[GlassParameter.FILM]=.025f
                if(values[GlassParameter.ABERRATION]==.2f) values[GlassParameter.ABERRATION]=0f
            }
            if(j.optInt("materialVersion",1)<5 && values[GlassParameter.SIGMA]==1.8f) {
                values[GlassParameter.SIGMA]=.75f
            }
            if(j.optInt("materialVersion",1)<6) {
                if(values[GlassParameter.FILM]==.025f) values[GlassParameter.FILM]=.045f
                if(values[GlassParameter.ABERRATION]==0f) values[GlassParameter.ABERRATION]=.18f
            }
            if(j.optInt("materialVersion",1)<7 && values[GlassParameter.CONTACT]==.65f) {
                values[GlassParameter.CONTACT]=.35f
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

// Finite differences for a damped wave plus diffusion. Bound the CFL step on small grids.
internal class GlassHeightField(val cols: Int, val rows: Int) {
    private var current=FloatArray(cols*rows)
    private var next=FloatArray(cols*rows)
    private val velocity=FloatArray(cols*rows)
    val samples get() = current
    var energy=0f
        private set
    fun impulse(x: Float, y: Float, width: Float, height: Float, strength: Float) {
        if(width<=0 || height<=0) return
        for(j in 0 until rows) for(i in 0 until cols) {
            val dx=((i+.5f)*width/cols-x)/13f
            val dy=((j+.5f)*height/rows-y)/11f
            val index=j*cols+i
            val impulse=strength*exp(-.5f*(dx*dx+dy*dy))
            current[index]=(current[index]+impulse).coerceIn(-1f,1f)
            velocity[index]=(velocity[index]+impulse*2f).coerceIn(-8f,8f)
        }
        energy=max(energy,abs(strength))
    }
    fun step(dt: Float, width: Float, height: Float, diffusion: Float, decay: Float,
             waveSpeed: Float = 0f, waveDamping: Float = 0f) {
        if(width<=0 || height<=0 || dt<=0) return
        val dx=width/cols; val dy=height/rows
        val ix=1f/(dx*dx); val iy=1f/(dy*dy)
        val steps=ceil(dt*(diffusion*(ix+iy)*2f/.8f + waveSpeed*sqrt(ix+iy)/.65f +
            2f*waveDamping)).toInt().coerceIn(1,64)
        val h=dt/steps
        val d=min(diffusion,.20f/(h*(ix+iy)))
        val c=min(waveSpeed,.55f/(h*sqrt(ix+iy)))
        repeat(steps) {
            var peak=0f
            for(j in 0 until rows) for(i in 0 until cols) {
                val n=j*cols+i; val v=current[n]
                val left=current[j*cols+(i-1).coerceAtLeast(0)]
                val right=current[j*cols+(i+1).coerceAtMost(cols-1)]
                val up=current[(j-1).coerceAtLeast(0)*cols+i]
                val down=current[(j+1).coerceAtMost(rows-1)*cols+i]
                val lap=ix*(left+right-2*v)+iy*(up+down-2*v)
                velocity[n]=((velocity[n]+c*c*lap*h)*exp(-2f*waveDamping*h)).coerceIn(-12f,12f)
                next[n]=((v+h*((if(c>0f) velocity[n] else 0f)+d*lap))*exp(-decay*h)).coerceIn(-1f,1f)
                peak=max(peak,max(abs(next[n]),abs(velocity[n])*.04f))
            }
            val old=current; current=next; next=old; energy=peak
        }
    }
    fun clear() { current.fill(0f); next.fill(0f); velocity.fill(0f); energy=0f }
}
