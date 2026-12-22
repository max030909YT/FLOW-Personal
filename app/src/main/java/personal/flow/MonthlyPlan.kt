package personal.flow

import java.time.*

internal data class LimitState(val budget: Budget, val spent: Long) {
    val cap = Math.addExact(budget.limit, budget.carry)
    val threshold = listOf(100,80,50).firstOrNull {
        spent >= cap / 100 * it + (cap % 100 * it + 99) / 100
    } ?: 0
}

internal class MonthlyPlan(data: FlowData, now: ZonedDateTime = ZonedDateTime.now()) {
    val today = now.toLocalDate()
    val month = YearMonth.from(today)
    private val zone = now.zone
    private val current = data.copy(entries=data.entries.filter { !it.hidden && it.date<=now.toInstant().toEpochMilli() })
    private val costs = current.entries.filter { it.kind=="OUT" || it.kind=="HOLD" || it.kind=="REFUND" }
        .groupBy { YearMonth.from(it.day(zone)) }

    private fun spent(b: Budget, m: YearMonth) = costs[m].orEmpty()
        .filter { b.category=="Общий" || it.category==b.category }
        .sumOf { if(it.kind=="REFUND") -it.amount else it.amount }.coerceAtLeast(0)

    val limits = data.budgets.map { b ->
        var carry = b.carry
        if (b.rollFrom.isNotEmpty()) {
            var cursor = YearMonth.parse(b.rollFrom)
            while(cursor < month) {
                carry = (carry + b.limit - spent(b,cursor)).coerceIn(0, Long.MAX_VALUE-b.limit)
                cursor = cursor.plusMonths(1)
            }
        }
        val adjusted = if(b.rollFrom.isEmpty()) b else b.copy(carry=carry,rollFrom=month.toString())
        LimitState(adjusted,spent(b,month))
    }
    val days = month.lengthOfMonth()-today.dayOfMonth+1
    val reserve = reserved(current)
    val due = data.recurring.filter { !it.paused && !it.income &&
        it.next >= today.atStartOfDay(zone).toInstant().toEpochMilli() &&
        it.next < month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }.sumOf { it.amount }
    private val general = limits.firstOrNull { it.budget.category=="Общий" }
    val available = minOf(total(current)-reserve-current.goals.sumOf { it.saved },general?.let { it.cap-it.spent } ?: Long.MAX_VALUE)
    val daily = (available.coerceAtLeast(0)-due).coerceAtLeast(0)/days
}
