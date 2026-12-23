package personal.flow

import java.time.*
import kotlin.math.ceil

internal data class Subscription(val name:String,val amount:Long,val old:Long,val next:Long)

internal fun subscriptions(d:FlowData, now:ZonedDateTime=ZonedDateTime.now()):List<Subscription> {
    val numbers=Regex("""[\d\s.,:*/₽-]+""")
    fun key(s:String)=s.lowercase().replace(numbers," ").trim()
    return d.entries.filter { !it.hidden && !it.review && it.splitId.isEmpty() && it.kind=="OUT" && it.date<=now.toInstant().toEpochMilli() }
        .groupBy { it.account to key(it.title) }.mapNotNull { (id,items) ->
            if(id.second.length<3 || items.size<3) return@mapNotNull null
            val last=items.sortedBy { it.date }.takeLast(3)
            val dates=last.map { it.day(now.zone) }
            if(!dates.zipWithNext().all { (a,b) -> b.toEpochDay()-a.toEpochDay() in 26L..35L }) return@mapNotNull null
            if(last[0].amount!=last[1].amount && last[1].amount!=last[2].amount) return@mapNotNull null
            val next=dates.last().plusMonths(1)
            if(next<now.toLocalDate()) return@mapNotNull null
            Subscription(id.second,last.last().amount,last[1].amount,next.atStartOfDay(now.zone).toInstant().toEpochMilli())
        }
}

internal fun share(amount:Long,pct:Int)=amount/100*pct+amount%100*pct/100
private fun Entry.eligible(now:Long)=kind=="IN" && !hidden && !review && date<=now

internal fun allocate(before:FlowData, after:FlowData, now:Long=System.currentTimeMillis()):FlowData {
    if(after.goals.isEmpty() || before.entries==after.entries) return after
    val previous=before.entries.associateBy { it.id }
    val income=after.entries.filter { it.eligible(now) }.associateBy { it.id }
    val fresh=income.values.filter { previous[it.id]?.let { old -> !old.eligible(now) || old.amount!=it.amount } ?: true }
    val changed=fresh.mapTo(hashSetOf()) { it.id }
    val goals=after.goals.map { g ->
        val kept=g.credits.filterKeys { it in income && it !in changed }
        g.copy(saved=g.saved-g.credits.values.sum()+kept.values.sum(),credits=kept)
    }.toMutableList()
    val order=goals.indices.sortedByDescending { goals[it].priority }
    var available=(total(after)-reserved(after)-goals.sumOf { it.saved }).coerceAtLeast(0)
    for(e in fresh) {
        var left=e.amount
        for(i in order) {
            val g=goals[i]
            val n=minOf(share(e.amount,g.percent),left,available,g.target-g.saved)
            if(n<=0) continue
            goals[i]=g.copy(saved=g.saved+n,credits=g.credits+(e.id to n))
            left-=n
            available-=n
        }
    }
    return after.copy(goals=goals)
}

internal fun goalForecast(d:FlowData,g:Goal,now:ZonedDateTime=ZonedDateTime.now()):Long? {
    val end=now.toInstant().toEpochMilli()
    val start=now.minusDays(90).toInstant().toEpochMilli()
    val income=d.entries.filter { it.eligible(end) && it.date>=start }
    val expected=income.sumOf { share(it.amount,g.percent) }
    if(expected<=0 || g.saved>=g.target) return null
    val days=ceil((g.target-g.saved)*90.0/expected).toLong()
    if(days>36500) return null
    return now.plusDays(days).toInstant().toEpochMilli()
}
