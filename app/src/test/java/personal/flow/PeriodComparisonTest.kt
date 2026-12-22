package personal.flow

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class PeriodComparisonTest {
    private val now = ZonedDateTime.parse("2024-03-31T12:00:00+03:00")
    private fun entry(date: ZonedDateTime, kind: String = "IN", amount: Long = 100L) =
        Entry(account="a", title="test", date=date.toInstant().toEpochMilli(), kind=kind, amount=amount)

    @Test fun shorterPreviousMonth() {
        val feb = now.minusMonths(1)
        val data = PeriodComparison(listOf(entry(feb),entry(feb.plusSeconds(1)),entry(now)), "Месяц", now)
        assertEquals(100L, data.previous.income)
        assertEquals(100L, data.current.income)
    }

    @Test fun weeklyBoundary() {
        val start = now.minusDays(6).withHour(0)
        val data = PeriodComparison(listOf(entry(start),entry(now.minusWeeks(1)),entry(start.minusSeconds(1))), "Неделя", now)
        assertEquals(100L, data.current.income)
        assertEquals(100L, data.previous.income)
    }

    @Test fun resultExcludesTransfersHiddenAndFuture() {
        val data = PeriodComparison(listOf(entry(now),entry(now,"OUT",40),entry(now,"HOLD",10),
            entry(now,"REFUND",5),entry(now,"TRANSFER"),entry(now).copy(hidden=true),
            entry(now.plusSeconds(1)),entry(now.minusDays(1).plusMinutes(1))), "День", now)
        assertEquals(55L, data.current.result)
        assertTrue(data.previous.entries.isEmpty())
    }

    @Test fun yearStartsInJanuary() {
        val jan = now.withDayOfYear(1)
        val data = PeriodComparison(listOf(entry(jan),entry(jan.minusYears(1),"OUT")), "Год", now)
        assertEquals(-100L, data.previous.result)
        assertEquals(100L, data.current.result)
    }
}
