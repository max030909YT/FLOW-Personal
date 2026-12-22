package personal.flow

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class SpendingTest {
    private val now = ZonedDateTime.parse("2026-03-01T10:00:00+03:00")
    private fun time(days: Long) = now.plusDays(days).toInstant().toEpochMilli()
    private fun buy(days: Long, amount: Long=100) =
        Entry(account="a",title="Test",amount=amount,kind="OUT",date=time(days))

    @Test fun daysAndExclusions() {
        val stats = Spending(FlowData(entries=listOf(buy(-1),buy(0).copy(kind="HOLD"),buy(1),
            buy(0).copy(hidden=true),buy(0).copy(kind="TRANSFER"),buy(-31))),now)
        assertEquals(3,stats.daily.size)
        assertEquals(30L,stats.days)
        assertEquals(47L,stats.estimate(7))
    }

    @Test fun medianUsesOnlyEarlierPurchases() {
        val large = buy(0,300)
        val history = (1L..5L).map { buy(-it) }
        val stats = Spending(FlowData(entries=listOf(large)+history),now)
        assertEquals(listOf(large to 100L),stats.unusual(listOf(large)))
        assertTrue(stats.unusual(history).isEmpty())
    }

    @Test fun scheduledExcludesPausedIncomeAndEndDate() {
        val item = Recurring(name="Test",amount=50,next=time(6))
        val stats = Spending(FlowData(recurring=listOf(item,item.copy(paused=true),
            item.copy(income=true),item.copy(next=time(7)))),now)
        assertEquals(50L,stats.scheduled(7))
        assertEquals(100L,stats.scheduled(30))
    }

    @Test fun specificRuleWins() {
        assertEquals("Покупки",classify("OZON",emptyMap()))
        assertEquals("Образование",classify("Ozon Books",mapOf("ozon" to "Покупки","ozon books" to "Образование")))
    }
}
