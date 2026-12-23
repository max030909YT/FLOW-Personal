package personal.flow

import org.junit.Assert.*
import org.junit.Test

class FaceCheckTest {
    private val a=FloatArray(128).apply { this[0]=1f }
    private val b=FloatArray(128).apply { this[1]=1f }
    @Test fun requiresBothTurns() {
        for(dir in listOf(-1,1)) {
            val check=FaceCheck(a,dir)
            val poses=listOf(0,dir,0,-dir,0).flatMap { listOf(it,it) }
            poses.forEachIndexed { i,p -> assertEquals(i==poses.lastIndex,check.accept(FaceSample(p*.23f,a))) }
        }
    }
    @Test fun staticPoseCannotFinish() {
        val check=FaceCheck(null,1)
        repeat(50) { assertFalse(check.accept(FaceSample(0f,a))) }
        assertEquals(1,check.step)
    }
    @Test fun changedFaceResets() {
        val check=FaceCheck(a,1)
        repeat(2) { check.accept(FaceSample(0f,a)) }
        assertFalse(check.accept(FaceSample(.25f,b)))
        assertEquals(0,check.step)
        assertNull(check.template)
    }
    @Test fun rejectsEmptyAndInvalid() {
        assertTrue(similarity(a,FloatArray(128))<0)
        assertTrue(similarity(a,FloatArray(1))<0)
        assertTrue(similarity(a,FloatArray(128){Float.NaN})<0)
    }
}
