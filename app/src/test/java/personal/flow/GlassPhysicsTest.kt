package personal.flow

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class GlassPhysicsTest {
    @Test fun wavePropagatesAndDamps() {
        val wave=GlassHeightField(24,8)
        val diffusionOnly=GlassHeightField(24,8)
        wave.impulse(120f,32f,240f,64f,1f)
        diffusionOnly.impulse(120f,32f,240f,64f,1f)
        wave.step(.08f,240f,64f,0f,0f,120f,2f)
        diffusionOnly.step(.08f,240f,64f,0f,0f)
        assertTrue(wave.samples.indices.any { abs(wave.samples[it]-diffusionOnly.samples[it])>.01f })
        val peak=wave.samples.maxOf { abs(it) }
        repeat(120) { wave.step(1f/60f,240f,64f,0f,2f,120f,4f) }
        assertTrue(wave.samples.maxOf { abs(it) }<peak*.1f)
        assertTrue(wave.samples.all { it.isFinite() })
    }
    @Test fun springReturnsToTargetAndDissipates() {
        val settings=GlassSettings()
        var x=0f; var v=0f
        repeat(1200) { val next=springStep(x,v,100f,1f/120f,settings); x=next.first; v=next.second }
        assertEquals(100f,x,.01f)
        assertEquals(0f,v,.01f)
        val faster=springStep(0f,0f,100f,1f/120f,settings.with(GlassParameter.MASS,.5f))
        val slower=springStep(0f,0f,100f,1f/120f,settings.with(GlassParameter.MASS,3f))
        assertTrue(faster.second>slower.second)
    }
    @Test fun diffusionSpreadsAndDecayReducesHeight() {
        val field=GlassHeightField(24,8)
        field.impulse(120f,32f,240f,64f,1f)
        val before=field.samples.sum(); val peak=field.samples.maxOrNull()!!
        field.step(.05f,240f,64f,220f,0f)
        assertEquals(before,field.samples.sum(),.001f)
        assertTrue(field.samples.maxOrNull()!!<peak)
        val spread=field.samples.sum()
        field.step(.1f,240f,64f,220f,2f)
        assertEquals(spread*exp(-.2f),field.samples.sum(),.001f)
        assertTrue(field.samples.all { it.isFinite() })
    }
    @Test fun parametersAreClamped() {
        val s=GlassSettings().with(GlassParameter.ALPHA,20f).with(GlassParameter.MASS,-4f)
        assertEquals(GlassParameter.ALPHA.max,s[GlassParameter.ALPHA],0f)
        assertEquals(GlassParameter.MASS.min,s[GlassParameter.MASS],0f)
    }
    @Test fun dropSettlesAfterDrag() {
        val motion=GlassMotion(24,8)
        motion.resize(330f,64f,0,true)
        motion.press(55f,32f,GlassSettings()); motion.move(275f,32f,GlassSettings()); motion.release(2)
        repeat(1200) { if(motion.active) motion.step(1f/120f,GlassSettings()) }
        assertFalse(motion.active)
        assertEquals(275f,motion.x,.2f)
        assertEquals(32f,motion.y,.2f)
    }
    @Test fun crossingAStaticInlayCreatesAnImpact() {
        val motion=GlassMotion(24,8)
        motion.resize(330f,64f,0,true)
        motion.select(2)
        var peak=0f
        repeat(240) {
            if(motion.active) motion.step(1f/120f,GlassSettings())
            peak=max(peak,motion.impact)
        }
        assertTrue(peak>0f)
    }
    @Test fun pressDeformsAndReleaseRelaxes() {
        val motion=GlassMotion(24,8)
        val settings=GlassSettings()
        motion.resize(330f,64f,0,true)
        motion.press(55f,32f,settings)
        repeat(30) { motion.step(1f/120f,settings) }
        assertTrue(motion.pressure>0.5f)
        assertTrue(motion.field.energy>0f)
        motion.release(0)
        repeat(1200) { if(motion.active) motion.step(1f/120f,settings) }
        assertFalse(motion.active)
        assertEquals(0f,motion.pressure,.01f)
    }
    @Test fun reducedMotionAndResizeSnapToNewGeometry() {
        val motion=GlassMotion(24,8)
        motion.resize(330f,64f,0,false)
        motion.select(2)
        assertEquals(275f,motion.x,.01f)
        assertFalse(motion.active)
        motion.resize(420f,80f,2,false)
        assertEquals(350f,motion.x,.01f)
        assertEquals(40f,motion.y,.01f)
        assertFalse(motion.active)
    }
    @Test fun tabChangesBuildAndReleaseDirectionalStrain() {
        val motion=GlassMotion(24,8)
        val settings=GlassSettings()
        motion.resize(330f,64f,0,true)
        motion.select(2)
        repeat(12) { motion.step(1f/120f,settings) }
        assertTrue(motion.flowX>0f)
        assertTrue(motion.strain>0f)
        motion.select(0)
        repeat(30) { motion.step(1f/120f,settings) }
        assertTrue(motion.flowX<0f)
        repeat(1200) { if(motion.active) motion.step(1f/120f,settings) }
        assertFalse(motion.active)
        assertEquals(0f,motion.flowX,0f)
        assertEquals(0f,motion.strain,0f)
    }
    @Test fun reducedMotionClearsSurfaceStrain() {
        val motion=GlassMotion(24,8)
        motion.resize(330f,64f,0,true)
        motion.select(2)
        repeat(12) { motion.step(1f/120f,GlassSettings()) }
        motion.resize(330f,64f,2,false)
        assertFalse(motion.active)
        assertEquals(0f,motion.flowX,0f)
        assertEquals(0f,motion.strain,0f)
    }
}
