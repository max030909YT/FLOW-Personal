package personal.flow

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

internal class PeriodTotals(val entries: List<Entry>) {
    val income = entries.sumOf { if (it.kind == "IN") it.amount else 0L }
    val expense = entries.sumOf {
        when (it.kind) {
            "OUT", "HOLD" -> it.amount
            "REFUND" -> -it.amount
            else -> 0L
        }
    }
    val result = income - expense
}

internal class PeriodComparison(private val entries: List<Entry>, period: String, private val now: ZonedDateTime = ZonedDateTime.now()) {
    private val today = now.toLocalDate()
    private val first = when (period) {
        "День" -> today
        "Неделя" -> today.minusDays(6)
        "Год" -> today.withDayOfYear(1)
        else -> today.withDayOfMonth(1)
    }
    private val priorEnd = when (period) {
        "День" -> now.minusDays(1)
        "Неделя" -> now.minusWeeks(1)
        "Год" -> now.minusYears(1)
        else -> now.minusMonths(1)
    }
    private val priorFirst = when (period) {
        "День" -> first.minusDays(1)
        "Неделя" -> first.minusWeeks(1)
        "Год" -> first.minusYears(1)
        else -> first.minusMonths(1)
    }
    private fun range(start: java.time.LocalDate, end: ZonedDateTime): PeriodTotals {
        val window = start.atStartOfDay(now.zone).toInstant().toEpochMilli()..end.toInstant().toEpochMilli()
        return PeriodTotals(entries.filter { !it.hidden && it.date in window && it.kind in counted })
    }
    val current = range(first, now)
    val previous = range(priorFirst, priorEnd)
    val previousLabel = priorFirst.format(DateTimeFormatter.ofPattern("dd.MM.yy")) + " — " +
        priorEnd.format(DateTimeFormatter.ofPattern("dd.MM.yy HH:mm"))

    private companion object {
        val counted = setOf("IN", "OUT", "HOLD", "REFUND")
    }
}
