package personal.flow

import org.junit.Assert.*
import org.junit.Test

class PreviewNineTest {
    @Test fun preserveTransfersAndHistory() {
        val a=Account("a","A",1000)
        val b=Account("b","B",2000)
        val e=Entry(account="a",amount=100,title="Test",kind="OUT",date=1)
        val d=FlowData(accounts=listOf(a,b),entries=listOf(e.copy(kind="IN",date=3),
            e,e.copy(kind="TRANSFER",to="b",date=2),e.copy(hidden=true),e.copy(date=9)))
        assertEquals(listOf(2900L,3000L),balanceSeries(d,2,null,5).points.map { it.value })
        assertEquals(listOf(900L,800L,900L),balanceSeries(d,2,a,5).points.map { it.value })
        assertEquals(2100L,balanceSeries(d,2,b,5).points.last().value)
    }
    @Test fun largeSeries() {
        val entries=List(50000) { Entry(id=it.toString(),account="a",kind=if(it%3==0) "IN" else "OUT",
            date=it.toLong(),title="Test",amount=if(it==30000) 99000L else 1L) }
        val d=FlowData(accounts=listOf(Account("a","A",0)),entries=entries)
        val points=balanceSeries(d,0,null).points
        val ids=chartIndices(points,1080)
        assertEquals(50001,points.size)
        assertEquals(total(d),points.last().value)
        assertTrue(ids.size<=2162)
        assertEquals(0,ids.first())
        assertEquals(points.lastIndex,ids.last())
        assertTrue((1..ids.lastIndex).all { ids[it]>ids[it-1] })
        assertEquals(points.maxOf { it.value },ids.maxOf { points[it].value })
        assertEquals(points.minOf { it.value },ids.minOf { points[it].value })
        println("Chart: "+points.size+" -> "+ids.size)
    }
    @Test fun settleAtCommonRefreshRates() {
        for(hz in listOf(60,90,120)) {
            val motion=GlassMotion(24,8)
            val settings=GlassSettings()
            motion.resize(330f,64f,0,true)
            motion.select(2)
            repeat(hz*3) { if(motion.active) motion.step(1f/hz,settings) }
            assertFalse(motion.active)
            assertEquals(275f,motion.x,.1f)
        }
    }
    @Test fun skipCameraFrames() {
        val gate=FrameGate()
        val accepted=(0 until 30).count { gate.accept(it*1000000000L/30) }
        assertEquals(10,accepted)
        assertFalse(gate.accept(900000000L))
    }
    @Test fun skipCosmeticChanges() {
        val data=FlowData()
        assertFalse(widgetsChanged(data,data.copy(compact=true)))
        assertTrue(widgetsChanged(data,data.copy(hideAmounts=true)))
        assertTrue(widgetsChanged(data,data.copy(light=true)))
        assertTrue(widgetsChanged(data,data.copy(reserve=500)))
    }
}
