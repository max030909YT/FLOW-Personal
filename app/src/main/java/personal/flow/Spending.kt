package personal.flow

import java.time.*
import kotlin.math.roundToLong

internal fun Entry.day(zone: ZoneId) = Instant.ofEpochMilli(date).atZone(zone).toLocalDate()

internal class Spending(data: FlowData, now: ZonedDateTime) {
    private val today = now.toLocalDate()
    private val zone = now.zone
    private val purchases = data.entries.filter {
        !it.hidden && it.date <= now.toInstant().toEpochMilli() && it.kind in listOf("OUT","HOLD")
    }.sortedBy { it.date }
    val daily = purchases.groupBy { it.day(zone) }
    private val recent = purchases.filter { it.day(zone) >= today.minusDays(29) }
    val days = if (recent.isEmpty()) 0L else
        (today.toEpochDay() - purchases.first().day(zone).toEpochDay() + 1).coerceAtMost(30L)
    private val average = recent.sumOf { it.amount }.toDouble() / days.coerceAtLeast(1)
    fun estimate(horizon: Int) = (average * horizon).roundToLong()

    private val scheduledItems=data.recurring
    fun scheduled(horizon:Int) = scheduledItems.asSequence().filterNot { it.income }
        .flatMap { it.occurrences(today,today.plusDays(horizon.toLong()-1),zone) }.sumOf { it.amount }

    fun unusual(period: List<Entry>): List<Pair<Entry,Long>> {
        val ids = period.mapTo(hashSetOf()) { it.id }
        val history = mutableMapOf<String,ArrayDeque<Long>>()
        val found = mutableListOf<Pair<Entry,Long>>()
        for (e in purchases) {
            if (e.kind != "OUT") continue
            val prior = history.getOrPut(e.category) { ArrayDeque() }
            if (e.id in ids && prior.size >= 5) {
                val sorted = prior.sorted()
                val a = sorted[(sorted.size-1)/2]
                val median = a + (sorted[sorted.size/2]-a)/2
                if (median > 0 && e.amount / 3 >= median) found.add(e to median)
            }
            prior.addLast(e.amount)
            if (prior.size > 20) prior.removeFirst()
        }
        return found.sortedByDescending { it.first.amount }.take(3)
    }
}
