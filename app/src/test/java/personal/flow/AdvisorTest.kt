package personal.flow

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class AdvisorTest {
    private val now = ZonedDateTime.parse("2026-03-29T10:00:00+03:00")
    private fun entry(days:Long,kind:String="OUT") = Entry(account="a",amount=100,title="Test",kind=kind,
        date=now.plusDays(days).toInstant().toEpochMilli())
    private val data = FlowData(accounts=listOf(Account("a","A",10000)),entries=(0L..9L).map { entry(-it) },
        recurring=listOf(Recurring(name="Bill",amount=500,next=entry(1).date)))

    @Test fun separateScenarios() {
        val a=Advisor(data,now)
        assertEquals(8500L,a.afterBills)
        assertEquals(8800L,a.trend)
        assertEquals(-1000L,a.result)
    }
    @Test fun hidesDetails() {
        assertFalse(Advisor(data,now).summary(data.copy(hideAmounts=true)).any { it.isDigit() })
    }
    @Test fun ignoresFutureAndHidden() {
        val a=Advisor(data.copy(entries=listOf(entry(1,"IN"),entry(0).copy(hidden=true))),now)
        assertNull(a.trend)
        assertEquals(10000L,a.balance)
    }
    @Test fun distinctCompletedIncomeMonths() {
        val a=Advisor(data.copy(entries=listOf(entry(-35,"IN"),entry(-36,"IN"),entry(-65,"IN"),entry(0,"IN"))),now)
        assertEquals(2,a.incomeMonths)
    }
    @Test fun nextMoscowMorning() {
        val at=Instant.parse("2026-12-31T03:00:00Z")
        assertEquals(at,nextBrief(at.minusSeconds(1)))
        assertEquals(Instant.parse("2027-01-01T03:00:00Z"),nextBrief(at))
    }
    @Test fun reserveShortfall() {
        assertEquals(500L,Advisor(data.copy(reserve=9000),now).reserveGap)
    }
}
