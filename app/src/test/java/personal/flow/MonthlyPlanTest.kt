package personal.flow

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class MonthlyPlanTest {
    private val now = ZonedDateTime.parse("2026-03-30T12:00:00+03:00")
    private fun time(days: Long) = now.plusDays(days).toInstant().toEpochMilli()
    private val data = FlowData(accounts=listOf(Account("a","A",10000)),reserve=2000)
    private val budget = Budget(category="Общий",limit=5000)
    private val entry = Entry(account="a",amount=1000,kind="OUT",title="Test",date=time(0))
    @Test fun dailyLimit() {
        val bill = Recurring(name="Bill",amount=600,next=time(1))
        val plan = MonthlyPlan(data.copy(budgets=listOf(budget),entries=listOf(entry),
            recurring=listOf(bill,bill.copy(income=true),bill.copy(paused=true),bill.copy(next=time(2)))),now)
        assertEquals(600L,plan.due)
        assertEquals(1700L,plan.daily)
    }
    @Test fun rolloverOnce() {
        val d = data.copy(budgets=listOf(budget.copy(rollFrom="2026-01")),
            entries=listOf(entry.copy(date=time(-40))))
        val b = MonthlyPlan(d,now).limits.single().budget
        assertEquals(9000L,b.carry)
        assertEquals(b,MonthlyPlan(d.copy(budgets=listOf(b)),now).limits.single().budget)
    }
    @Test fun refundsTransfersAndHidden() {
        val d = data.copy(budgets=listOf(budget),entries=listOf(entry,entry.copy(kind="REFUND",amount=200),
            entry.copy(kind="TRANSFER"),entry.copy(hidden=true),entry.copy(date=time(1))))
        assertEquals(800L,MonthlyPlan(d,now).limits.single().spent)
    }
    @Test fun thresholds() {
        assertEquals(listOf(0,50,80,100),listOf(2499L,2500L,4000L,5000L).map { LimitState(budget,it).threshold })
    }
    @Test fun reserveAndLastDay() {
        assertEquals(8000L,MonthlyPlan(data,now.plusDays(1)).daily)
        assertEquals(0L,MonthlyPlan(data.copy(reserve=12000),now).daily)
    }
}
