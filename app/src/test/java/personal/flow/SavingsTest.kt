package personal.flow

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class SavingsTest {
    private val now=ZonedDateTime.parse("2026-03-15T10:00:00+03:00")
    private val time=now.toInstant().toEpochMilli()
    private val income=Entry(account="a",amount=10000,kind="IN",title="Pay",date=time)
    private val goal=Goal(name="A",target=5000,percent=20)
    private val base=FlowData(accounts=listOf(Account("a","A",0)),goals=listOf(goal))
    private val funded=allocate(base,base.copy(entries=listOf(income)),time)

    @Test fun noDoubleCredit() {
        assertEquals(2000L,funded.goals.single().saved)
        assertEquals(funded,allocate(funded,funded,time))
        val moved=funded.copy(entries=listOf(income.copy(kind="TRANSFER")))
        assertEquals(0L,allocate(funded,moved,time).goals.single().saved)
    }
    @Test fun correctedAmount() {
        val edited=funded.copy(entries=listOf(income.copy(amount=5000)))
        assertEquals(1000L,allocate(funded,edited,time).goals.single().saved)
    }
    @Test fun priorityAndReserve() {
        val d=base.copy(reserve=8500,goals=listOf(goal,goal.copy(id="B",priority=3,target=1000)))
        assertEquals(listOf(500L,1000L),allocate(d,d.copy(entries=listOf(income)),time).goals.map { it.saved })
    }
    @Test fun forecast() {
        assertEquals(now.plusDays(135).toInstant().toEpochMilli(),goalForecast(funded,funded.goals.single(),now))
    }
    @Test fun monthlyPriceChange() {
        val items=(0L..2L).map { income.copy(kind="OUT",date=now.minusMonths(it).toInstant().toEpochMilli(),
            amount=if(it==0L) 200 else 100,title="Music") }
        val s=subscriptions(base.copy(entries=items),now).single()
        assertEquals(100L,s.old)
        assertEquals(200L,s.amount)
        assertEquals(0,subscriptions(base.copy(entries=items.take(2)),now).size)
    }
    @Test fun reminderAcrossMonth() {
        val r=Recurring(name="A",amount=100,next=now.withDayOfMonth(1).toInstant().toEpochMilli())
        assertEquals(ZonedDateTime.parse("2026-02-26T09:00:00+03:00").toInstant().toEpochMilli(),remindAt(r,now.zone))
    }
}
