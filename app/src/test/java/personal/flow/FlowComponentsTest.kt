package personal.flow

import org.junit.Assert.*
import org.junit.Test

class FlowComponentsTest {
    @Test fun exactEndPoints() {
        assertEquals(Long.MAX_VALUE,interpolateAmount(Long.MAX_VALUE,0,0f))
        assertEquals(Long.MIN_VALUE,interpolateAmount(0,Long.MIN_VALUE,1f))
    }
    @Test fun crossZero() {
        assertEquals(0L,interpolateAmount(-500,500,.5f))
        assertEquals(-250L,interpolateAmount(500,-500,.75f))
    }
    @Test fun chartNearestPointAndEdges() {
        assertEquals(0,chartIndex(-2f,300f,5))
        assertEquals(5,chartIndex(310f,300f,5))
        assertEquals(2,chartIndex(145f,300f,5))
        assertEquals(3,chartIndex(155f,300f,5))
    }
}
