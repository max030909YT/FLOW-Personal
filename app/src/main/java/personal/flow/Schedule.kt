package personal.flow

import java.time.*
import java.time.temporal.ChronoUnit

enum class Cadence(val label:String) {
    ONCE("Один раз"), WEEK("Каждую неделю"), FORTNIGHT("Раз в две недели"),
    MONTH("Каждый месяц"), QUARTER("Раз в квартал"), YEAR("Каждый год")
}

internal fun Long.localDay(zone:ZoneId)=Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
internal fun LocalDate.stamp(zone:ZoneId)=atStartOfDay(zone).toInstant().toEpochMilli()

// Calculate each date from the original anchor. Jan 31 -> Feb 28 -> Mar 31.
internal fun Recurring.occurrences(from:LocalDate,through:LocalDate,zone:ZoneId):Sequence<Recurring> = sequence {
    if(paused || through<from) return@sequence
    val anchor=anchorDay?.let(LocalDate::ofEpochDay) ?: next.localDay(zone)
    val end=minOf(through,endDay?.let(LocalDate::ofEpochDay) ?: through)
    if(end<from || anchor>end) return@sequence
    val days=when(cadence) { Cadence.WEEK -> 7L; Cadence.FORTNIGHT -> 14L; else -> 0L }
    val months=when(cadence) { Cadence.MONTH -> 1L; Cadence.QUARTER -> 3L; Cadence.YEAR -> 12L; else -> 0L }
    var index=when {
        days>0 -> ChronoUnit.DAYS.between(anchor,from)/days
        months>0 -> ChronoUnit.MONTHS.between(YearMonth.from(anchor),YearMonth.from(from))/months
        else -> 0L
    }.coerceAtLeast(0L)
    while(true) {
        val date=if(days>0) anchor.plusDays(days*index) else anchor.plusMonths(months*index)
        if(date>end) break
        if(date>=from && date.toEpochDay() !in excluded)
            yield(copy(next=date.stamp(zone)))
        if(cadence==Cadence.ONCE || date==end) break
        index++
    }
}

internal fun Recurring.firstDue(from:LocalDate,zone:ZoneId):Recurring? =
    occurrences(from,LocalDate.MAX,zone).firstOrNull()

internal fun FlowData.calendar(from:LocalDate,through:LocalDate,zone:ZoneId):List<Recurring> =
    recurring.flatMap { it.occurrences(from,through,zone) }.sortedBy { it.next }

internal data class PlanDay(val day:LocalDate,val income:Long,val expense:Long,val free:Long)
internal class Outlook(d:FlowData,now:ZonedDateTime,horizon:Int,val daily:Long=0,
    val purchase:Long=0, purchaseDay:LocalDate=now.toLocalDate(),includeIncome:Boolean=true) {
    val start=now.toLocalDate()
    val end=start.plusDays(horizon.toLong()-1)
    init {
        require(horizon in 1..366 && daily>=0 && purchase>=0)
        require(purchase==0L || purchaseDay in start..end)
    }
    private val current=d.copy(entries=d.entries.filter { it.date<=now.toInstant().toEpochMilli() })
    val earmarked=reserved(current)+d.goals.sumOf { it.saved }
    val opening=total(current)-earmarked
    private val events=d.calendar(start,end,now.zone).groupBy { it.next.localDay(now.zone) }
    val days:List<PlanDay> = buildList {
        var free=opening
        repeat(horizon) { i ->
            val day=start.plusDays(i.toLong())
            val items=events[day].orEmpty()
            val income=if(includeIncome) items.filter { it.income }.sumOf { it.amount } else 0L
            val expense=items.filterNot { it.income }.sumOf { it.amount } + daily + if(day==purchaseDay) purchase else 0L
            free+=income-expense
            add(PlanDay(day,income,expense,free))
        }
    }
    val lowest=days.minBy { it.free }
    val shortage=days.firstOrNull { it.free<0 }
    val closing=days.last().free
    // Every prefix must remain funded, including the days before the first salary.
    val safeDaily=days.mapIndexed { i,p -> daily+Math.floorDiv(p.free,i+1L) }.min().coerceAtLeast(0)
}

internal fun monthlyGoal(g:Goal,today:LocalDate,zone:ZoneId):Long? {
    if(g.due==0L || g.saved>=g.target) return null
    val end=g.due.localDay(zone)
    if(end<today) return null
    val count=ChronoUnit.MONTHS.between(YearMonth.from(today),YearMonth.from(end))+1
    return (g.target-g.saved-1)/count+1
}
